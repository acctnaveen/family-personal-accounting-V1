
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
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

    /**
     * Posts all supplied opening balances in one balanced voucher.
     *
     * isDebitBalance:
     * true  = debit opening balance
     * false = credit opening balance
     *
     * The balancing ledger receives the opposite net amount.
     */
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
            return failure("Opening balance amounts must be greater than zero.")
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

            val lines = mutableListOf<JournalLineEntity>()

            balances.forEach { balance ->

                lines.add(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = "OPENING_ENTRY",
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

            val difference = totalDebit - totalCredit

            if (difference > 0L) {

                lines.add(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = "OPENING_ENTRY",
                        ledgerId = openingBalanceEquityLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = difference
                    )
                )

            } else if (difference < 0L) {

                lines.add(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = "OPENING_ENTRY",
                        ledgerId = openingBalanceEquityLedgerId,
                        debitAmountPaise = Math.negateExact(difference),
                        creditAmountPaise = 0L
                    )
                )

            } else {
                return failure(
                    "Opening balances already balance. No offset entry is required."
                )
            }

            val voucherId = UUID.randomUUID().toString()
            val entryId = UUID.randomUUID().toString()

            val finalLines = lines.map {
                it.copy(entryId = entryId)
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
                lines = finalLines
            )

        } catch (_: ArithmeticException) {

            failure(
                "Opening balance total is too large to calculate safely."
            )

        } catch (exception: Exception) {

            failure(
                exception.message ?: "Unable to prepare opening balances."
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
