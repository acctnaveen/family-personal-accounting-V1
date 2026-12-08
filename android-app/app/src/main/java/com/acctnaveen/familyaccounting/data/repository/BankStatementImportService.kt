package com.acctnaveen.familyaccounting.data.repository

import com.acctnaveen.familyaccounting.domain.accounting.*

import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import java.security.MessageDigest
import java.util.UUID
import java.util.Locale
import kotlin.math.abs

data class BankStatementImportResult(
    val batchId: String,
    val importedCount: Int,
    val possibleDuplicateCount: Int
)

class BankStatementImportService {

    suspend fun importPreview(
        database: AppDatabase,
        fileName: String,
        bankLedgerId: String,
        preview: BankStatementPreview
    ): BankStatementImportResult {
        require(fileName.isNotBlank()) { "Statement file name is missing." }
        require(bankLedgerId.isNotBlank()) { "Select a bank ledger before importing." }
        require(preview.rows.isNotEmpty()) { "There are no statement rows to import." }
        require(preview.invalidRows == 0) { "Correct all invalid rows before importing." }

        val rows = preview.rows
        val fingerprints = rows.map { row -> fingerprint(row, bankLedgerId) }
        val batchId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        return database.withTransaction {
            val dao = database.bankStatementTransactionDao()
            val existing = fingerprints.distinct().chunked(500)
                .flatMap { chunk -> dao.getExistingFingerprints(chunk) }
                .toHashSet()
            val referenceKeys = rows.mapNotNull { normalizeReference(it.reference) }.distinct()
            val smsDrafts = referenceKeys.chunked(400)
                .flatMap { chunk -> database.draftTransactionDao().getByNormalizedTransactionReferences(chunk) }
            val referencedVouchers = referenceKeys.chunked(400)
                .flatMap { chunk -> database.voucherDao().getByNormalizedExternalReferences(chunk) }
            val voucherReferences = referencedVouchers
                .mapNotNull { normalizeReference(it.externalReference) }
                .toSet()
            val crossSourceDuplicateRows = rows.asSequence()
                .filter { row ->
                    val reference = normalizeReference(row.reference)
                    (reference != null && reference in voucherReferences) ||
                        smsDrafts.any { draft -> matchesSmsDraft(row, draft) }
                }
                .map { it.sourceRowNumber }
                .toSet()

            val seenInThisFile = HashSet<String>()
            val entities = rows.mapIndexed { index, row ->
                val fingerprint = fingerprints[index]
                val duplicate = fingerprint in existing ||
                    !seenInThisFile.add(fingerprint) ||
                    row.sourceRowNumber in crossSourceDuplicateRows
                BankStatementTransactionEntity(
                    statementRowId = UUID.randomUUID().toString(),
                    importBatchId = batchId,
                    sourceFileName = fileName,
                    bankLedgerId = bankLedgerId,
                    transactionDate = requireNotNull(row.transactionDate),
                    narration = row.narration,
                    direction = requireNotNull(row.direction).name,
                    amountPaise = requireNotNull(row.amountPaise),
                    transactionReference = row.reference,
                    balancePaise = row.balancePaise,
                    sourceRowNumber = row.sourceRowNumber,
                    sourceFingerprint = fingerprint,
                    status = if (duplicate) "POSSIBLE_DUPLICATE" else "IMPORTED",
                    createdAt = now
                )
            }
            dao.insertAll(entities)
            referencedVouchers.forEach { voucher ->
                database.journalEntryDao().getByVoucherId(voucher.voucherId).forEach { entry ->
                    val lines = database.journalLineDao().getByEntryIds(listOf(entry.entryId))
                    BankStatementAutoMatcher.linkForVoucher(
                        database = database,
                        externalReference = voucher.externalReference,
                        postingDate = entry.postingDate,
                        journalEntryId = entry.entryId,
                        journalLines = lines
                    )
                }
            }
            val savedRows = dao.getByBatch(batchId)
            BankStatementImportResult(
                batchId = batchId,
                importedCount = entities.size,
                possibleDuplicateCount = savedRows.count { it.status == "POSSIBLE_DUPLICATE" }
            )
        }
    }

    private fun normalizeReference(value: String?): String? =
        value?.trim()?.replace(" ", "")?.uppercase(Locale.ROOT)
            ?.takeIf { it.length >= 6 }

    private fun matchesSmsDraft(
        row: BankStatementPreviewRow,
        draft: com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
    ): Boolean {
        val reference = normalizeReference(row.reference) ?: return false
        if (reference != normalizeReference(draft.transactionReference)) return false
        val date = row.transactionDate ?: return false
        val amount = row.amountPaise ?: return false
        val direction = row.direction ?: return false
        return amount == draft.amountPaise &&
            direction.name.equals(draft.direction, ignoreCase = true) &&
            abs(date - draft.transactionDate) <= CROSS_SOURCE_REFERENCE_TOLERANCE_MILLIS
    }

    private companion object {
        const val CROSS_SOURCE_REFERENCE_TOLERANCE_MILLIS = 48L * 60L * 60L * 1000L
    }

    private fun fingerprint(row: BankStatementPreviewRow, bankLedgerId: String): String {
        // Identical transactions in two different bank accounts are not duplicates.
        val normalized = listOf(
            bankLedgerId.trim(),
            row.transactionDate.toString(),
            row.narration.trim().lowercase(),
            row.direction?.name.orEmpty(),
            row.amountPaise.toString(),
            row.reference.orEmpty().trim().uppercase()
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
