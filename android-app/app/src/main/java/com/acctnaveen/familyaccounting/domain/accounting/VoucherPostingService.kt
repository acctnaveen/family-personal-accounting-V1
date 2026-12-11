package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.CancellationException
import java.util.Locale

data class VoucherPostingResult(
    val success: Boolean,
    val message: String
)

class VoucherPostingService {

    private val validator = AccountingValidator()

    fun validateVoucher(lines: List<JournalLineEntity>): Boolean =
        validator.validate(lines)

    suspend fun postVoucher(
        context: Context,
        voucher: VoucherEntity,
        entry: JournalEntryEntity,
        lines: List<JournalLineEntity>,
        afterPost: (suspend (AppDatabase) -> Unit)? = null,
        beforePost: (suspend (AppDatabase) -> Unit)? = null
    ): VoucherPostingResult {
        val database = DatabaseProvider.getDatabase(context.applicationContext)
        return try {
            val number = database.withTransaction {
                postVoucherInTransaction(
                    database = database,
                    voucher = voucher,
                    entry = entry,
                    lines = lines,
                    afterPost = afterPost,
                    beforePost = beforePost
                )
            }
            VoucherPostingResult(
                success = true,
                message = "Voucher $number posted successfully."
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            VoucherPostingResult(
                success = false,
                message = exception.message
                    ?: "Voucher posting failed. No partial entry was saved."
            )
        }
    }

    /**
     * Canonical persistence boundary for a posted voucher.
     *
     * Call only from an existing Room transaction. It validates the journal,
     * allocates the Indian FY and posting sequence, checks the voucher number
     * and active postable ledgers, then writes voucher + entry + lines as one
     * atomic unit. Any failure throws so the caller's complete transaction
     * (including linked draft/loan updates) rolls back.
     */
    internal suspend fun postVoucherInTransaction(
        database: AppDatabase,
        voucher: VoucherEntity,
        entry: JournalEntryEntity,
        lines: List<JournalLineEntity>,
        afterPost: (suspend (AppDatabase) -> Unit)? = null,
        beforePost: (suspend (AppDatabase) -> Unit)? = null
    ): String {
        require(voucher.voucherId.isNotBlank()) { "Voucher ID is required." }
        require(voucher.voucherNumber == voucher.voucherNumber.trim()) {
            "Voucher number cannot have leading or trailing spaces."
        }
        require(voucher.voucherType.isNotBlank()) { "Voucher type is required." }
        require(voucher.narration.isNotBlank()) { "Voucher narration is required." }
        require(entry.entryId.isNotBlank()) { "Journal entry ID is required." }
        require(entry.voucherId == voucher.voucherId) {
            "Journal entry does not belong to this voucher."
        }
        require(entry.postingDate >= 0L && voucher.voucherDate >= 0L) {
            "Invalid voucher or posting date."
        }
        require(entry.postingDate == voucher.voucherDate) {
            "Voucher date and journal posting date must be the same."
        }
        require(lines.all { it.entryId == entry.entryId }) {
            "All journal lines must belong to this journal entry."
        }
        require(validator.validate(lines)) {
            "Invalid accounting entry. Debit and credit must be equal and non-zero."
        }

        val postingMetadata = PostingMetadataAllocator.allocate(
            database = database,
            postingDate = entry.postingDate
        ).single()
        require(
            entry.financialYearId == null ||
                entry.financialYearId == postingMetadata.financialYearId
        ) {
            "Journal entry financial year does not match its posting date."
        }

        val voucherDao = database.voucherDao()
        val normalizedReference = voucher.externalReference
            ?.trim()
            ?.replace(" ", "")
            ?.uppercase(Locale.ROOT)
            ?.takeIf { it.length >= 6 }
        if (normalizedReference != null) {
            val existingReferenceVoucher = voucherDao.getByNormalizedExternalReference(normalizedReference)
            require(existingReferenceVoucher == null) {
                "Transaction reference is already linked to voucher ${existingReferenceVoucher?.voucherNumber.orEmpty()}. Duplicate posting was blocked."
            }
        }
        val normalizedVoucher = voucher.copy(externalReference = normalizedReference)
        val finalVoucher = if (normalizedVoucher.voucherNumber.isBlank()) {
            val numberStem = VoucherNumberGenerator.numberStem(
                voucherType = normalizedVoucher.voucherType,
                voucherDateMillis = normalizedVoucher.voucherDate
            )
            val existingVouchers = voucherDao.getByVoucherNumberPrefix(numberStem)
            normalizedVoucher.copy(
                voucherNumber = VoucherNumberGenerator.nextNumber(
                    voucherType = normalizedVoucher.voucherType,
                    voucherDateMillis = normalizedVoucher.voucherDate,
                    existingVouchers = existingVouchers
                )
            )
        } else {
            normalizedVoucher
        }

        require(voucherDao.getByVoucherNumber(finalVoucher.voucherNumber) == null) {
            "Voucher number already exists. Please use a unique number."
        }

        val ledgerDao = database.ledgerDao()
        val requestedLedgerIds = lines.map { it.ledgerId }.distinct()
        val availableLedgerIds = ledgerDao
            .getActivePostableLedgerIds(requestedLedgerIds)
            .toSet()
        require(requestedLedgerIds.all { it in availableLedgerIds }) {
            "One or more selected accounts do not exist, are inactive or are group accounts."
        }

        val allLedgers = ledgerDao.getAll()
        val ledgersById = allLedgers.associateBy { it.ledgerId }
        requestedLedgerIds.forEach { ledgerId ->
            val ledger = ledgersById[ledgerId]
                ?: error("Selected account $ledgerId no longer exists.")
            val classificationIssues = LedgerClassificationValidator.validate(ledger, allLedgers)
            require(classificationIssues.isEmpty()) {
                classificationIssues.joinToString(separator = " ")
            }
        }

        beforePost?.invoke(database)

        voucherDao.insert(finalVoucher)
        database.journalEntryDao().insert(
            entry.copy(
                financialYearId = postingMetadata.financialYearId,
                postingSequence = postingMetadata.postingSequence
            )
        )
        database.journalLineDao().insertAll(lines)
        BankStatementAutoMatcher.linkForVoucher(
            database = database,
            externalReference = finalVoucher.externalReference,
            postingDate = entry.postingDate,
            journalEntryId = entry.entryId,
            journalLines = lines
        )
        afterPost?.invoke(database)

        return finalVoucher.voucherNumber
    }
}
