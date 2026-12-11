package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class FinancialYearCloseResult(
    val success: Boolean,
    val message: String,
    val closedFinancialYearId: String? = null,
    val nextFinancialYearId: String? = null,
    val closingEntryId: String? = null,
    val openingEntryId: String? = null
)

/**
 * Transactional year-end close for the single personal/family accounting book.
 * It closes nominal accounts to the selected equity ledger and carries only
 * balance-sheet balances into the next Indian financial year.
 */
class FinancialYearCloseService(
    private val database: AppDatabase
) {
    constructor(context: Context) : this(
        DatabaseProvider.getDatabase(context.applicationContext)
    )

    private val accountingValidator = AccountingValidator()
    private val integrityValidator = GeneralLedgerIntegrityValidator()
    private val postingService = VoucherPostingService()

    suspend fun closeFinancialYear(
        financialYearId: String,
        retainedEarningsLedgerId: String
    ): FinancialYearCloseResult {
        return try {
            database.withTransaction {
                val year = database.financialYearDao().getById(financialYearId)
                    ?: throw IllegalArgumentException("Financial year was not found.")

                val startYear = year.label
                    .removePrefix("FY ")
                    .substringBefore("-")
                    .toIntOrNull()
                    ?: throw IllegalStateException("Financial year label is invalid.")
                val currentPeriod = FinancialYearCalculator.forStartYear(startYear)
                val nextPeriod = FinancialYearCalculator.forStartYear(currentPeriod.startYear + 1)
                val nextYearId = "FY-${nextPeriod.startYear}"

                if (year.status == "CLOSED") {
                    val nextYear = database.financialYearDao().getById(nextYearId)
                    return@withTransaction FinancialYearCloseResult(
                        success = true,
                        message = "This financial year is already closed. No duplicate entries were created.",
                        closedFinancialYearId = year.financialYearId,
                        nextFinancialYearId = nextYear?.financialYearId,
                        closingEntryId = year.closingEntryId,
                        openingEntryId = nextYear?.openingEntryId
                    )
                }
                require(year.status == "OPEN") {
                    "Only an open financial year can be closed."
                }
                val expectedNextYear = FinancialYearResolver.entityFor(nextPeriod)
                // A manually created opening voucher may exist even when its
                // FY registry row has not yet been created. Detect it before
                // generating a carry-forward voucher to prevent duplicate
                // opening balances and accidental double counting.
                val openingVoucherIds = database.journalEntryDao().getAll()
                    .filter { it.sourceType.equals("OPENING_BALANCE", ignoreCase = true) }
                    .map { it.voucherId }
                    .toSet()
                val allVouchers = database.voucherDao().getAll()
                val preExistingNextYearOpening = allVouchers.firstOrNull { voucher ->
                    voucher.voucherId in openingVoucherIds &&
                        voucher.voucherDate in expectedNextYear.startDate..expectedNextYear.endDate
                }
                require(preExistingNextYearOpening == null) {
                    "An opening-balance voucher already exists in the next financial year. Reconcile it before carrying forward balances."
                }
                // A carry-forward opening entry must be the first posted position
                // in the next FY. If transactions already exist there, inserting an
                // opening snapshot afterwards would distort same-day running balances
                // and make the year-end sequence ambiguous.
                val nextYearPostedEntries = database.journalEntryDao().getByPostingDateRange(
                    fromDateInclusive = expectedNextYear.startDate,
                    toDateInclusive = expectedNextYear.endDate
                )
                require(nextYearPostedEntries.isEmpty()) {
                    "Posted transactions already exist in the next financial year. Reconcile that year before carrying forward opening balances."
                }
                val existingNextYear = database.financialYearDao().getById(nextYearId)
                if (existingNextYear != null) {
                    require(
                        existingNextYear.status == "OPEN" &&
                            existingNextYear.previousFinancialYearId == null &&
                            existingNextYear.openingEntryId == null &&
                            existingNextYear.startDate == expectedNextYear.startDate &&
                            existingNextYear.endDate == expectedNextYear.endDate
                    ) {
                        "The next financial year already has a linked or manually entered opening position. Reconcile it before closing this year."
                    }
                }
                val nextYear = (existingNextYear ?: expectedNextYear).copy(
                    previousFinancialYearId = year.financialYearId
                )

                val ledgers = database.ledgerDao().getAll()
                val ledgerMap = ledgers.associateBy { it.ledgerId }
                val retainedLedger = ledgerMap[retainedEarningsLedgerId]
                    ?: throw IllegalArgumentException("Select an existing retained earnings or capital ledger.")
                require(retainedLedger.isActive) { "The retained earnings ledger is inactive." }
                require(normalType(retainedLedger.accountType) == "EQUITY") {
                    "The retained earnings ledger must be an Equity/Capital account."
                }
                require(ledgers.none { it.parentLedgerId == retainedLedger.ledgerId }) {
                    "Select a posting ledger, not a parent/group ledger, for retained earnings."
                }

                val allEntries = database.journalEntryDao().getAll()
                val voucherMap = allVouchers.associateBy { it.voucherId }
                val projectedLines = database.generalLedgerDao().getPostedLines(
                    fromDateInclusive = null,
                    toDateInclusive = year.endDate
                )
                val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                    fromDateInclusive = null,
                    toDateInclusive = year.endDate
                )
                val integrity = integrityValidator.validate(projectedLines, entriesWithoutLines)
                require(integrity.isComplete) {
                    "Year-end close is blocked because posted history has ${integrity.issues.size} integrity issue(s). Review the General Ledger integrity warnings first."
                }

                val validEntryIds = integrity.validLines.map { it.entryId }.toSet()
                val entriesThroughYearEnd = allEntries.filter {
                    it.entryId in validEntryIds && it.postingDate <= year.endDate
                }
                val yearEntries = entriesThroughYearEnd.filter {
                    it.postingDate in year.startDate..year.endDate
                }
                require(yearEntries.all {
                    it.financialYearId == null || it.financialYearId == year.financialYearId
                }) {
                    "A journal entry inside this date range is assigned to a different financial year."
                }
                require(yearEntries.all { voucherMap.containsKey(it.voucherId) }) {
                    "A posted journal entry is missing its voucher."
                }

                // A previous opening voucher is the latest authoritative
                // balance-sheet snapshot. If no snapshot exists, closing is
                // permitted only when this is the first recorded activity.
                val openingCandidates = entriesThroughYearEnd.filter { entry ->
                    entry.sourceType.equals("OPENING_BALANCE", ignoreCase = true) &&
                        entry.postingDate <= year.startDate
                }
                val latestOpeningDate = openingCandidates.maxOfOrNull { it.postingDate }
                val latestOpeningEntries = if (latestOpeningDate == null) {
                    emptyList()
                } else {
                    openingCandidates.filter { it.postingDate == latestOpeningDate }
                }
                val useLegacyOpeningSnapshot =
                    year.openingEntryId == null &&
                        (year.previousFinancialYearId == null || latestOpeningDate == year.startDate)
                if (useLegacyOpeningSnapshot) {
                    require(latestOpeningEntries.size <= 1) {
                        "More than one opening journal entry exists on the latest snapshot date. Resolve the opening balance ambiguity before closing."
                    }
                }
                val legacyOpeningSnapshot = latestOpeningEntries.singleOrNull()
                val openingSnapshot = if (year.openingEntryId != null) {
                    entriesThroughYearEnd.singleOrNull { it.entryId == year.openingEntryId }
                        ?: throw IllegalStateException("The linked opening entry is missing. Reconcile the year before closing.")
                } else if (useLegacyOpeningSnapshot) {
                    legacyOpeningSnapshot
                } else {
                    null
                }
                if (openingSnapshot == null) {
                    if (year.previousFinancialYearId == null) {
                        require(entriesThroughYearEnd.none { it.postingDate < year.startDate }) {
                            "Earlier accounting activity exists without a verified opening snapshot. Close/reconcile the preceding period first."
                        }
                    } else {
                        val previousYear = database.financialYearDao()
                            .getById(year.previousFinancialYearId)
                        require(previousYear?.status == "CLOSED" && year.openingEntryId == null) {
                            "The preceding financial year must be closed before this year can be closed."
                        }
                    }
                } else {
                    val sameDayEntries = entriesThroughYearEnd.filter {
                        it.entryId != openingSnapshot.entryId &&
                            it.postingDate == openingSnapshot.postingDate
                    }
                    val openingSequence = openingSnapshot.postingSequence
                    require(sameDayEntries.all { entry ->
                        openingSequence != null &&
                            entry.postingSequence != null &&
                            entry.postingSequence > openingSequence
                    }) {
                        "Other vouchers share the opening snapshot date without a verified posting sequence after the opening balance. Reconcile their order before closing."
                    }
                    val snapshotLines = integrity.validLines.filter {
                        it.entryId == openingSnapshot.entryId
                    }
                    require(snapshotLines.all { line ->
                        val type = normalType(line.accountType)
                        type == "ASSET" || type == "LIABILITY" || type == "EQUITY"
                    }) {
                        "The opening snapshot contains income/expense lines. Correct it before closing."
                    }
                    require(entriesThroughYearEnd.none {
                        it.postingDate > openingSnapshot.postingDate &&
                            it.postingDate < year.startDate
                    }) {
                        "Activity exists after the last opening snapshot but before this financial year. Close the preceding financial year first."
                    }
                }

                val yearEntryIds = yearEntries.map { it.entryId }.toSet()
                val yearLines = integrity.validLines.filter { it.entryId in yearEntryIds }
                val linesByLedger = yearLines.groupBy { it.ledgerId }

                var totalIncome = 0L
                var totalExpense = 0L
                val closingLines = mutableListOf<JournalLineEntity>()

                linesByLedger.forEach { (ledgerId, ledgerLines) ->
                    val ledger = ledgerMap[ledgerId]
                        ?: throw IllegalStateException("A year-end posting ledger is missing.")
                    val debit = sumExact(ledgerLines.map { it.debitAmountPaise })
                    val credit = sumExact(ledgerLines.map { it.creditAmountPaise })
                    when (normalType(ledger.accountType)) {
                        "INCOME" -> {
                            val netIncome = Math.subtractExact(credit, debit)
                            totalIncome = Math.addExact(totalIncome, netIncome)
                            when {
                                netIncome > 0L -> closingLines += newLine(ledgerId, debit = netIncome)
                                netIncome < 0L -> closingLines += newLine(ledgerId, credit = Math.negateExact(netIncome))
                            }
                        }
                        "EXPENSE" -> {
                            val netExpense = Math.subtractExact(debit, credit)
                            totalExpense = Math.addExact(totalExpense, netExpense)
                            when {
                                netExpense > 0L -> closingLines += newLine(ledgerId, credit = netExpense)
                                netExpense < 0L -> closingLines += newLine(ledgerId, debit = Math.negateExact(netExpense))
                            }
                        }
                    }
                }

                val netProfit = Math.subtractExact(totalIncome, totalExpense)
                when {
                    netProfit > 0L -> closingLines += newLine(retainedLedger.ledgerId, credit = netProfit)
                    netProfit < 0L -> closingLines += newLine(retainedLedger.ledgerId, debit = Math.negateExact(netProfit))
                }

                var closingEntryId: String? = null
                if (closingLines.isNotEmpty()) {
                    require(accountingValidator.validate(closingLines)) {
                        "The generated P&L closing entry is not balanced."
                    }
                    val voucher = createVoucher(
                        voucherType = VoucherType.YEAR_END_CLOSE.name,
                        voucherDate = year.endDate,
                        narration = "Year-end P&L closing for ${year.label}"
                    )
                    val entry = JournalEntryEntity(
                        entryId = UUID.randomUUID().toString(),
                        voucherId = voucher.voucherId,
                        postingDate = year.endDate,
                        sourceType = "YEAR_END_CLOSE"
                    )
                    val persistedLines = closingLines.map { it.copy(entryId = entry.entryId) }
                    postingService.postVoucherInTransaction(
                        database, voucher, entry, persistedLines
                    )
                    closingEntryId = entry.entryId
                }

                val baseEntryIds = if (openingSnapshot == null && year.previousFinancialYearId != null) {
                    yearEntries.map { it.entryId }.toSet()
                } else if (openingSnapshot == null) {
                    entriesThroughYearEnd.map { it.entryId }.toSet()
                } else {
                    entriesThroughYearEnd.filter {
                        it.entryId == openingSnapshot.entryId ||
                            it.postingDate > openingSnapshot.postingDate ||
                            (
                                it.postingDate == openingSnapshot.postingDate &&
                                    openingSnapshot.postingSequence != null &&
                                    it.postingSequence != null &&
                                    it.postingSequence > openingSnapshot.postingSequence
                                )
                    }.map { it.entryId }.toSet()
                }
                val baseLines = integrity.validLines
                    .filter { it.entryId in baseEntryIds }
                    .map {
                        JournalLineEntity(
                            lineId = it.lineId,
                            entryId = it.entryId,
                            ledgerId = it.ledgerId,
                            debitAmountPaise = it.debitAmountPaise,
                            creditAmountPaise = it.creditAmountPaise
                        )
                    } + closingLines.map { it.copy(entryId = closingEntryId ?: it.entryId) }

                val balanceSheetLines = baseLines.filter { line ->
                    val type = normalType(ledgerMap[line.ledgerId]?.accountType)
                    type == "ASSET" || type == "LIABILITY" || type == "EQUITY"
                }
                val balancesByLedger = balanceSheetLines.groupBy { it.ledgerId }
                val openingLines = balancesByLedger.mapNotNull { (ledgerId, ledgerLines) ->
                    val net = Math.subtractExact(
                        sumExact(ledgerLines.map { it.debitAmountPaise }),
                        sumExact(ledgerLines.map { it.creditAmountPaise })
                    )
                    when {
                        net > 0L -> newLine(ledgerId, debit = net)
                        net < 0L -> newLine(ledgerId, credit = Math.negateExact(net))
                        else -> null
                    }
                }

                var openingEntryId: String? = null
                if (openingLines.isNotEmpty()) {
                    require(accountingValidator.validate(openingLines)) {
                        "The next-year balance-sheet opening entry does not balance. Review the Trial Balance."
                    }
                    if (existingNextYear == null) {
                        database.financialYearDao().insert(nextYear)
                    } else {
                        check(
                            database.financialYearDao().linkNextYear(
                                nextYear.financialYearId,
                                year.financialYearId
                            ) == 1
                        ) { "Unable to link the existing next financial year." }
                    }

                    val voucher = createVoucher(
                        voucherType = "OPENING_BALANCE",
                        voucherDate = nextYear.startDate,
                        narration = "Opening balances carried forward from ${year.label}"
                    )
                    val entry = JournalEntryEntity(
                        entryId = UUID.randomUUID().toString(),
                        voucherId = voucher.voucherId,
                        postingDate = nextYear.startDate,
                        sourceType = "OPENING_BALANCE"
                    )
                    val persistedLines = openingLines.map { it.copy(entryId = entry.entryId) }
                    postingService.postVoucherInTransaction(
                        database, voucher, entry, persistedLines
                    )
                    openingEntryId = entry.entryId

                    // Store the opening entry link without replacing the FY row.
                    check(
                        database.financialYearDao().setOpeningEntryId(
                            nextYear.financialYearId,
                            openingEntryId
                        ) == 1
                    ) { "Unable to link the next-year opening entry." }
                } else {
                    if (existingNextYear == null) {
                        database.financialYearDao().insert(nextYear)
                    } else {
                        check(
                            database.financialYearDao().linkNextYear(
                                nextYear.financialYearId,
                                year.financialYearId
                            ) == 1
                        ) { "Unable to link the existing next financial year." }
                    }
                }

                val markedClosed = database.financialYearDao().markClosed(
                    id = year.financialYearId,
                    closingEntryId = closingEntryId,
                    closedAt = System.currentTimeMillis()
                )
                check(markedClosed == 1) {
                    "Financial year status changed while closing. No close was committed."
                }

                FinancialYearCloseResult(
                    success = true,
                    message = "Financial year ${year.label} closed. The next year's opening balances were created automatically.",
                    closedFinancialYearId = year.financialYearId,
                    nextFinancialYearId = nextYearId,
                    closingEntryId = closingEntryId,
                    openingEntryId = openingEntryId
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            FinancialYearCloseResult(
                success = false,
                message = exception.message ?: "Financial year close failed. No partial close was saved."
            )
        }
    }

    private suspend fun createVoucher(
        voucherType: String,
        voucherDate: Long,
        narration: String
    ): VoucherEntity {
        val stem = VoucherNumberGenerator.numberStem(voucherType, voucherDate)
        val existing = database.voucherDao().getByVoucherNumberPrefix(stem)
        val number = VoucherNumberGenerator.nextNumber(voucherType, voucherDate, existing)
        require(database.voucherDao().getByVoucherNumber(number) == null) {
            "A generated year-end voucher number already exists. Retry the close."
        }
        return VoucherEntity(
            voucherId = UUID.randomUUID().toString(),
            voucherNumber = number,
            voucherType = voucherType,
            voucherDate = voucherDate,
            narration = narration
        )
    }

    private fun newLine(
        ledgerId: String,
        debit: Long = 0L,
        credit: Long = 0L
    ) = JournalLineEntity(
        lineId = UUID.randomUUID().toString(),
        entryId = "SYSTEM-CLOSE",
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit
    )

    private fun sumExact(values: List<Long>): Long =
        values.fold(0L) { total, value -> Math.addExact(total, value) }

    private fun normalType(value: String?): String =
        when (value?.trim()?.uppercase()) {
            "ASSET", "ASSETS" -> "ASSET"
            "LIABILITY", "LIABILITIES" -> "LIABILITY"
            "EQUITY", "CAPITAL", "OWNER'S EQUITY" -> "EQUITY"
            "INCOME", "REVENUE", "SALES" -> "INCOME"
            "EXPENSE", "EXPENSES", "COST" -> "EXPENSE"
            else -> "UNKNOWN"
        }
}
