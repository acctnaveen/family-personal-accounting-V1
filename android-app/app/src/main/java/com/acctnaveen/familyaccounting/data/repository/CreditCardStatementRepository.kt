package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardStatementEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.domain.accounting.AccountGroup
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import java.time.Instant

data class CreditCardStatementAllocationView(
    val allocationId: String,
    val voucherNumber: String,
    val allocatedAmountPaise: Long,
    val voucherDate: Long,
    val isValid: Boolean
)

data class CreditCardStatementSummary(
    val statement: CreditCardStatementEntity,
    val allocatedPaise: Long,
    val remainingPaise: Long,
    /** Credit-normal posted card liability balance at the statement date. */
    val ledgerBalancePaise: Long,
    /** Positive means books exceed statement; negative means statement exceeds books. */
    val variancePaise: Long,
    val status: String,
    val allocations: List<CreditCardStatementAllocationView>
)

data class AvailableCreditCardPayment(
    val voucherId: String,
    val voucherNumber: String,
    val voucherDate: Long,
    val narration: String,
    val paymentPaise: Long,
    val allocatedPaise: Long,
    val availablePaise: Long
)

/**
 * Tracks statement cycles and allocates only already-posted card-liability
 * payment vouchers. It never creates or edits accounting vouchers.
 */
class CreditCardStatementRepository(
    private val database: AppDatabase
) {
    constructor(context: Context) : this(
        DatabaseProvider.getDatabase(context.applicationContext)
    )

    private val dao get() = database.creditCardStatementDao()
    private val integrityValidator = GeneralLedgerIntegrityValidator()

    suspend fun getCardLedgers(): List<LedgerEntity> = withContext(Dispatchers.IO) {
        val ledgers = database.ledgerDao().getAll()
        val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
        ledgers.filter { ledger ->
            ledger.accountType.equals("LIABILITY", ignoreCase = true) &&
                ledger.ledgerId !in parentIds &&
                isCreditCardLedger(ledger)
        }.sortedWith(compareBy<LedgerEntity> { !it.isActive }.thenBy { it.ledgerName.lowercase() })
    }

    suspend fun getStatements(cardLedgerId: String): List<CreditCardStatementSummary> =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val statements = dao.getStatementsForLedger(cardLedgerId)
                val allActiveAllocations = dao.getAllAllocations().filter { it.isActive }
                val validLines = validatedPostedLines()
                val validPaymentAmounts = validatedCardPaymentAmounts(cardLedgerId, validLines)
                val allVoucherIds = allActiveAllocations.map { it.voucherId }.distinct()
                val vouchersById = if (allVoucherIds.isEmpty()) emptyMap() else {
                    database.voucherDao().getByIds(allVoucherIds).associateBy { it.voucherId }
                }
                val invalidVoucherIds = findInvalidAllocationVoucherIds(
                    cardLedgerId, allActiveAllocations, validPaymentAmounts
                ) + allVoucherIds.filterNot { it in vouchersById }

                statements.map { statement ->
                    val allocationRows = dao.getAllocationsForStatement(statement.statementId)
                    val candidateRows = allocationRows.filter { it.voucherId !in invalidVoucherIds }
                    val candidateTotal = runCatching {
                        candidateRows.fold(0L) { total, item ->
                            Math.addExact(total, item.allocatedAmountPaise)
                        }
                    }.getOrNull()
                    // Corrupt/restored over-allocation must never show a negative due
                    // or a false PAID state. Keep the links visible so the user can unlink.
                    val acceptedRows = if (
                        candidateTotal == null || candidateTotal > statement.totalDuePaise
                    ) emptyList() else candidateRows
                    val allocated = acceptedRows.fold(0L) { total, item ->
                        Math.addExact(total, item.allocatedAmountPaise)
                    }
                    val remaining = Math.subtractExact(statement.totalDuePaise, allocated)
                    val acceptedIds = acceptedRows.map { it.allocationId }.toSet()
                    val ledgerBalance = validatedCardLedgerBalance(
                        validLines, cardLedgerId, statement.statementDate
                    )
                    CreditCardStatementSummary(
                        statement = statement,
                        allocatedPaise = allocated,
                        remainingPaise = remaining,
                        ledgerBalancePaise = ledgerBalance,
                        variancePaise = Math.subtractExact(ledgerBalance, statement.totalDuePaise),
                        status = when {
                            remaining == 0L -> "PAID"
                            allocated > 0L -> "PARTIALLY_PAID"
                            else -> "UNPAID"
                        },
                        allocations = allocationRows.map { allocation ->
                            val voucher = vouchersById[allocation.voucherId]
                            CreditCardStatementAllocationView(
                                allocationId = allocation.allocationId,
                                voucherNumber = voucher?.voucherNumber ?: "Unavailable payment",
                                allocatedAmountPaise = allocation.allocatedAmountPaise,
                                voucherDate = voucher?.voucherDate ?: 0L,
                                isValid = allocation.allocationId in acceptedIds
                            )
                        }
                    )
                }
            }
        }

    suspend fun createStatement(
        cardLedgerId: String,
        statementDate: Long,
        dueDate: Long,
        totalDuePaise: Long,
        minimumDuePaise: Long?,
        notes: String?
    ): CreditCardStatementEntity = withContext(Dispatchers.IO) {
        database.withTransaction {
            require(statementDate > 0L && dueDate >= statementDate) {
                "Statement date and due date are invalid."
            }
            require(totalDuePaise > 0L) { "Statement total must be greater than zero." }
            require(minimumDuePaise == null || minimumDuePaise in 0L..totalDuePaise) {
                "Minimum due must be between zero and the statement total."
            }
            val ledgers = database.ledgerDao().getAll()
            val ledger = ledgers.firstOrNull { it.ledgerId == cardLedgerId }
                ?: throw IllegalArgumentException("Select an existing credit-card liability ledger.")
            val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
            require(
                ledger.isActive &&
                    ledger.accountType.equals("LIABILITY", ignoreCase = true) &&
                    ledger.ledgerId !in parentIds &&
                    isCreditCardLedger(ledger)
            ) {
                "The selected ledger is not an active credit-card liability ledger."
            }
            require(dao.getStatementForCycle(cardLedgerId, statementDate) == null) {
                "A statement for this card and statement date already exists."
            }
            CreditCardStatementEntity(
                statementId = UUID.randomUUID().toString(),
                cardLedgerId = cardLedgerId,
                statementDate = statementDate,
                dueDate = dueDate,
                totalDuePaise = totalDuePaise,
                minimumDuePaise = minimumDuePaise,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() }
            ).also { dao.insertStatement(it) }
        }
    }

    suspend fun getAvailablePayments(cardLedgerId: String): List<AvailableCreditCardPayment> =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val paymentAmounts = validatedCardPaymentAmounts(cardLedgerId)
                if (paymentAmounts.isEmpty()) return@withTransaction emptyList()
                val vouchers = database.voucherDao().getByIds(paymentAmounts.keys.toList())
                    .associateBy { it.voucherId }
                val activeAllocations = dao.getAllAllocations().filter { it.isActive }
                val invalidVoucherIds = findInvalidAllocationVoucherIds(
                    cardLedgerId, activeAllocations, paymentAmounts
                )
                val validAllocations = activeAllocations
                    .filter { it.voucherId !in invalidVoucherIds }
                    .groupBy { it.voucherId }
                paymentAmounts.filterKeys { it !in invalidVoucherIds }
                    .mapNotNull { (voucherId, paymentPaise) ->
                    val voucher = vouchers[voucherId] ?: return@mapNotNull null
                    val allocated = validAllocations[voucherId].orEmpty().fold(0L) { total, item ->
                        Math.addExact(total, item.allocatedAmountPaise)
                    }
                    val available = Math.subtractExact(paymentPaise, allocated)
                    if (available <= 0L) null else AvailableCreditCardPayment(
                        voucherId = voucherId,
                        voucherNumber = voucher.voucherNumber,
                        voucherDate = voucher.voucherDate,
                        narration = voucher.narration,
                        paymentPaise = paymentPaise,
                        allocatedPaise = allocated,
                        availablePaise = available
                    )
                }.sortedWith(compareByDescending<AvailableCreditCardPayment> { it.voucherDate }.thenBy { it.voucherNumber })
            }
        }

    suspend fun allocatePayment(
        statementId: String,
        voucherId: String,
        amountPaise: Long
    ): CreditCardPaymentAllocationEntity = withContext(Dispatchers.IO) {
        database.withTransaction {
            require(amountPaise > 0L) { "Allocation amount must be greater than zero." }
            val statement = dao.getStatementById(statementId)
                ?: throw IllegalArgumentException("The selected statement no longer exists.")
            val activeAllocations = dao.getAllAllocations().filter { it.isActive }
            val validPaymentAmounts = validatedCardPaymentAmounts(statement.cardLedgerId)
            val invalidVoucherIds = findInvalidAllocationVoucherIds(
                statement.cardLedgerId, activeAllocations, validPaymentAmounts
            )
            require(voucherId !in invalidVoucherIds) {
                "This payment has an invalid or cross-card allocation. Unlink that allocation before reusing the payment."
            }
            val validAllocations = activeAllocations.filter { it.voucherId !in invalidVoucherIds }
            val statementAllocated = validAllocations
                .filter { it.statementId == statementId }
                .fold(0L) { total, item -> Math.addExact(total, item.allocatedAmountPaise) }
            require(statementAllocated <= statement.totalDuePaise) {
                "Existing valid allocations exceed this statement total. Unlink the invalid allocations before adding another payment."
            }
            val statementRemaining = Math.subtractExact(statement.totalDuePaise, statementAllocated)
            require(amountPaise <= statementRemaining) {
                "Allocation cannot exceed the remaining statement due."
            }
            require(dao.getActiveAllocationForStatementAndVoucher(statementId, voucherId) == null) {
                "This payment voucher is already linked to the selected statement. Unlink it before changing the allocation."
            }
            val paymentPaise = validPaymentAmounts[voucherId]
                ?: throw IllegalArgumentException("Select a validated posted payment for this same card ledger.")
            val voucherAllocated = validAllocations
                .filter { it.voucherId == voucherId }
                .fold(0L) { total, item -> Math.addExact(total, item.allocatedAmountPaise) }
            val voucherAvailable = Math.subtractExact(paymentPaise, voucherAllocated)
            require(amountPaise <= voucherAvailable) {
                "This payment voucher has already been allocated or the amount exceeds its available balance."
            }
            CreditCardPaymentAllocationEntity(
                allocationId = UUID.randomUUID().toString(),
                statementId = statementId,
                voucherId = voucherId,
                allocatedAmountPaise = amountPaise
            ).also { dao.insertAllocation(it) }
        }
    }

    suspend fun removeAllocation(allocationId: String): Boolean = withContext(Dispatchers.IO) {
        dao.deactivateAllocation(allocationId) > 0
    }

    private suspend fun findInvalidAllocationVoucherIds(
        cardLedgerId: String,
        activeAllocations: List<CreditCardPaymentAllocationEntity>,
        validPaymentAmounts: Map<String, Long>
    ): Set<String> {
        val statementsById = dao.getAllStatements().associateBy { it.statementId }
        return activeAllocations.groupBy { it.voucherId }.mapNotNull { (voucherId, rows) ->
            val validPayment = validPaymentAmounts[voucherId]
            val allocatedForVoucher = runCatching {
                rows.fold(0L) { total, item ->
                    Math.addExact(total, item.allocatedAmountPaise)
                }
            }.getOrNull()
            if (
                validPayment == null ||
                rows.any { allocation ->
                    allocation.allocatedAmountPaise <= 0L ||
                        statementsById[allocation.statementId]?.cardLedgerId != cardLedgerId
                } ||
                allocatedForVoucher == null ||
                allocatedForVoucher > validPayment
            ) voucherId else null
        }.toSet()
    }

    private suspend fun validatedPostedLines(): List<PostedGlLine> {
        val lines = database.generalLedgerDao().getPostedLines()
        val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines()
        return integrityValidator.validate(lines, entriesWithoutLines).validLines
    }

    private suspend fun validatedCardPaymentAmounts(cardLedgerId: String): Map<String, Long> =
        validatedCardPaymentAmounts(cardLedgerId, validatedPostedLines())

    private suspend fun validatedCardPaymentAmounts(
        cardLedgerId: String,
        validLines: List<PostedGlLine>
    ): Map<String, Long> {
        val reversedVoucherIds = validLines.mapNotNull { it.reversalOfVoucherId }.toSet()
        val ledgersById = database.ledgerDao().getAll().associateBy { it.ledgerId }
        // A bill-payment voucher must debit this card liability and credit only
        // cash/bank asset ledgers. A balanced PAYMENT voucher against an expense,
        // income or unrelated liability is not proof of a card bill payment.
        return validLines.asSequence()
            .filter { line ->
                line.voucherId != null &&
                    line.voucherType.equals("PAYMENT", ignoreCase = true) &&
                    line.reversalOfVoucherId == null &&
                    line.voucherId !in reversedVoucherIds
            }
            .groupBy { it.voucherId!! }
            .mapNotNull { (voucherId, voucherLines) ->
                val cardLines = voucherLines.filter { it.ledgerId == cardLedgerId }
                val counterpartLines = voucherLines.filter { it.ledgerId != cardLedgerId }
                val cardDebit = cardLines.fold(0L) { total, line ->
                    Math.addExact(total, line.debitAmountPaise)
                }
                val cardCredit = cardLines.fold(0L) { total, line ->
                    Math.addExact(total, line.creditAmountPaise)
                }
                val counterpartDebit = counterpartLines.fold(0L) { total, line ->
                    Math.addExact(total, line.debitAmountPaise)
                }
                val counterpartCredit = counterpartLines.fold(0L) { total, line ->
                    Math.addExact(total, line.creditAmountPaise)
                }
                val cashOrBankOnly = counterpartLines.isNotEmpty() &&
                    counterpartLines.all { line ->
                        val ledger = ledgersById[line.ledgerId]
                        line.debitAmountPaise == 0L &&
                            line.creditAmountPaise > 0L &&
                            ledger != null &&
                            AccountingRules.groupOf(ledger) == AccountGroup.ASSET &&
                            AccountingRules.subTypeOf(ledger) in setOf(
                                AccountSubType.CASH,
                                AccountSubType.BANK
                            )
                    }
                if (
                    cardDebit > 0L &&
                    cardCredit == 0L &&
                    counterpartDebit == 0L &&
                    counterpartCredit == cardDebit &&
                    cashOrBankOnly
                ) voucherId to cardDebit else null
            }
            .toMap()
    }

    private fun validatedCardLedgerBalance(
        validLines: List<PostedGlLine>,
        cardLedgerId: String,
        statementDate: Long
    ): Long {
        val statementLocalDate = Instant.ofEpochMilli(statementDate)
            .atZone(IndianDateTime.zone)
            .toLocalDate()
        val cutoff = IndianDateTime.endOfDay(statementLocalDate)
        val cardLines = validLines.asSequence().filter {
            it.ledgerId == cardLedgerId && (it.postingDate ?: Long.MIN_VALUE) <= cutoff
        }
        var debit = 0L
        var credit = 0L
        cardLines.forEach { line ->
            debit = Math.addExact(debit, line.debitAmountPaise)
            credit = Math.addExact(credit, line.creditAmountPaise)
        }
        // Credit-card liability ledgers have a credit-normal balance.
        return Math.subtractExact(credit, debit)
    }

    private fun isCreditCardLedger(ledger: LedgerEntity): Boolean =
        AccountingRules.subTypeOf(ledger) == AccountSubType.CREDIT_CARD ||
            ledger.ledgerName.contains("credit card", ignoreCase = true) ||
            ledger.ledgerCode.startsWith("CC", ignoreCase = true)
}
