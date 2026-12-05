
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.util.UUID

data class OpeningBalanceInput(
    val ledgerId: String,
    val amountPaise: Long,
    val isDebitBalance: Boolean
)

class OpeningBalanceService {

    private val postingService = VoucherPostingService()

    suspend fun postOpeningBalances(
        context: Context,
        balances: List<OpeningBalanceInput>,
        openingBalanceEquityLedgerId: String,
        openingDate: Long,
        narration: String = "Opening balances"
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

            val requestedLedgerIds = balances.map { it.ledgerId } + openingBalanceEquityLedgerId
            val postableLedgerIds = database.ledgerDao()
                .getActivePostableLedgerIds(requestedLedgerIds)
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

            var totalDebit = 0L
            var totalCredit = 0L

            balances.forEach { balance ->

                if (balance.isDebitBalance) {
                    totalDebit = Math.addExact(
                        totalDebit,
                        balance.amountPaise
                    )
                } else {
                    totalCredit = Math.addExact(
                        totalCredit,
                        balance.amountPaise
                    )
                }
            }

            val voucherId = UUID.randomUUID().toString()
            val entryId = UUID.randomUUID().toString()

            val lines = mutableListOf<JournalLineEntity>()

            balances.forEach { balance ->

                lines.add(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = balance.ledgerId,
                        debitAmountPaise = if (
                            balance.isDebitBalance
                        ) {
                            balance.amountPaise
                        } else {
                            0L
                        },
                        creditAmountPaise = if (
                            balance.isDebitBalance
                        ) {
                            0L
                        } else {
                            balance.amountPaise
                        }
                    )
                )
            }

            if (totalDebit > totalCredit) {

                val difference = totalDebit - totalCredit

                lines.add(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = openingBalanceEquityLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = difference
                    )
                )

            } else if (totalCredit > totalDebit) {

                val difference = totalCredit - totalDebit

                lines.add(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = openingBalanceEquityLedgerId,
                        debitAmountPaise = difference,
                        creditAmountPaise = 0L
                    )
                )
            }

            val voucher = VoucherEntity(
                voucherId = voucherId,
                voucherNumber = "OB-${System.currentTimeMillis()}",
                voucherType = "OPENING_BALANCE",
                voucherDate = openingDate,
                narration = narration.trim()
            )

            val entry = JournalEntryEntity(
                entryId = entryId,
                voucherId = voucherId,
                postingDate = openingDate
            )

            postingService.postVoucher(
                context = context,
                voucher = voucher,
                entry = entry,
                lines = lines,
                beforePost = { transactionDb ->
                    // Only reject ledgers that already have a posted opening-balance
                    // line. A new bank/account ledger can be added in a later batch.
                    // This check runs inside VoucherPostingService.withTransaction.
                    val openingVouchers = transactionDb.voucherDao().getAll()
                        .filter { it.voucherType.equals("OPENING_BALANCE", ignoreCase = true) }
                    val openingVoucherIds = openingVouchers.map { it.voucherId }
                    val openingEntries = openingVoucherIds.flatMap { voucherId ->
                        transactionDb.journalEntryDao().getByVoucherId(voucherId)
                    }
                    val openingEntryIds = openingEntries.map { it.entryId }
                    val existingLedgerIds = if (openingEntryIds.isEmpty()) emptySet()
                        else transactionDb.journalLineDao().getByEntryIds(openingEntryIds)
                            .map { it.ledgerId }.toSet()
                    val duplicateIds = balances.map { it.ledgerId }.filter { it in existingLedgerIds }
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
