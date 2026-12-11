
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.util.UUID

data class OpeningBalanceInput(
    val ledgerId: String,
    val amountPaise: Long,
    val isDebitBalance: Boolean,
    val billReferenceType: String? = null,
    val billReference: String? = null,
    val costCentre: String? = null
)

class OpeningBalanceService {

    private val postingService = VoucherPostingService()

    suspend fun postOpeningBalances(
        context: Context,
        balances: List<OpeningBalanceInput>,
        openingBalanceEquityLedgerId: String,
        openingDate: Long,
        narration: String = "Opening balances",
        externalReference: String? = null,
        referenceNumber: String? = null,
        referenceDate: Long? = null,
        bookName: String? = null,
        preparedBy: String? = null,
        approvedBy: String? = null,
        voucherNumber: String? = null
    ): VoucherPostingResult {

        if (balances.isEmpty()) {
            return failure("Enter at least one opening balance.")
        }

        if (openingBalanceEquityLedgerId.isBlank()) {
            return failure("Opening Balance Equity ledger is required.")
        }

        if (openingDate < 0L) {
            return failure("Invalid opening date.")
        }

        if (narration.isBlank()) {
            return failure("Narration is required.")
        }

        if (balances.any { it.ledgerId.isBlank() }) {
            return failure("Every balance must have a ledger selected.")
        }

        if (balances.any { it.amountPaise <= 0L }) {
            return failure(
                "Opening balance amounts must be greater than zero."
            )
        }

        if (balances.any {
                it.ledgerId == openingBalanceEquityLedgerId
            }
        ) {
            return failure(
                "Opening Balance Equity cannot also be entered as a normal balance."
            )
        }

        if (
            balances.map { it.ledgerId }.distinct().size != balances.size
        ) {
            return failure("A ledger can appear only once.")
        }

        return try {

            val database = DatabaseProvider.getDatabase(
                context.applicationContext
            )

            val requestedLedgerIds = (balances.map { it.ledgerId } + openingBalanceEquityLedgerId)
                .distinct()
            // Stay below SQLite's bind-parameter limit even for a large opening batch.
            val postableLedgerIds = requestedLedgerIds.chunked(500)
                .flatMap { chunk ->
                    database.ledgerDao().getActivePostableLedgerIds(chunk)
                }
                .toSet()

            val equityLedger = database.ledgerDao()
                .getById(openingBalanceEquityLedgerId)
                ?: return failure("Opening Balance Equity ledger was not found.")

            if (openingBalanceEquityLedgerId !in postableLedgerIds ||
                !equityLedger.isActive ||
                equityLedger.accountType.uppercase() != "EQUITY"
            ) {
                return failure("Select an active, postable Equity ledger for the opening-balance difference.")
            }

            for (balance in balances) {
                val ledger = database.ledgerDao().getById(balance.ledgerId)
                    ?: return failure("One selected ledger no longer exists. Refresh and try again.")
                if (!ledger.isActive) {
                    return failure("Inactive ledgers cannot receive opening balances: ${ledger.ledgerName}.")
                }
                if (balance.ledgerId !in postableLedgerIds) {
                    return failure("Group ledgers cannot receive opening balances: ${ledger.ledgerName}. Select a postable child ledger.")
                }
                if (ledger.accountType.uppercase() !in setOf("ASSET", "LIABILITY", "EQUITY")) {
                    return failure(
                        "Opening balances are only for Balance Sheet accounts. " +
                            "${ledger.ledgerName} is a ${ledger.accountType} account."
                    )
                }
            }

            val voucherId = UUID.randomUUID().toString()
            val entryId = UUID.randomUUID().toString()
            val lines = OpeningBalanceJournalBuilder.build(
                entryId = entryId,
                balances = balances,
                openingBalanceEquityLedgerId = openingBalanceEquityLedgerId
            )

            val voucher = VoucherEntity(
                voucherId = voucherId,
                // Let the canonical posting boundary allocate the next unique
                // OB-YYYY sequence while holding the Room write transaction.
                voucherNumber = voucherNumber?.trim().orEmpty(),
                voucherType = "OPENING_BALANCE",
                voucherDate = openingDate,
                narration = narration.trim(),
                externalReference = externalReference?.trim()?.ifBlank { null },
                referenceNumber = referenceNumber?.trim()?.ifBlank { null },
                referenceDate = referenceDate,
                voucherMode = "ACCOUNTING_DOUBLE",
                bookName = bookName?.trim()?.ifBlank { null },
                preparedBy = preparedBy?.trim()?.ifBlank { null },
                approvedBy = approvedBy?.trim()?.ifBlank { null }
            )

            val entry = JournalEntryEntity(
                entryId = entryId,
                voucherId = voucherId,
                postingDate = openingDate,
                sourceType = "OPENING_BALANCE"
            )

            postingService.postVoucher(
                context = context,
                voucher = voucher,
                entry = entry,
                lines = lines,
                beforePost = { transactionDb ->
                    // Check only the ledgers in this batch. The query joins posted
                    // opening-balance vouchers to their journal lines, avoiding a full
                    // scan of every voucher, entry and line on each opening-balance post.
                    // It remains inside VoucherPostingService.withTransaction so two
                    // concurrent attempts cannot both pass the duplicate guard.
                    val requestedIds = balances.map { it.ledgerId }.distinct()
                    val existingLedgerIds = requestedIds.chunked(500)
                        .flatMap { chunk ->
                            transactionDb.journalLineDao()
                                .getLedgerIdsWithPostedOpeningBalance(chunk)
                        }
                        .toSet()
                    val duplicateIds = requestedIds.filter { it in existingLedgerIds }
                    if (duplicateIds.isNotEmpty()) {
                        val names = transactionDb.ledgerDao().getAll()
                            .filter { it.ledgerId in duplicateIds }
                            .joinToString(", ") { it.ledgerName }
                        throw IllegalArgumentException(
                            "Opening balance is already posted for: $names. Remove these ledgers from this batch; use the correction workflow to change an existing balance."
                        )
                    }
                }
            )

        } catch (_: ArithmeticException) {

            failure(
                "Opening balance total is too large to calculate safely."
            )

        } catch (exception: Exception) {

            failure(
                exception.message
                    ?: "Unable to prepare opening balances."
            )
        }
    }

    private fun failure(
        message: String
    ): VoucherPostingResult {
        return VoucherPostingResult(
            success = false,
            message = message
        )
    }
}
