package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountingValidatorTest {

    private val validator = AccountingValidator()

    @Test
    fun acceptsBalancedTwoLineEntry() {
        assertTrue(validator.validate(listOf(
            line("1", "ENTRY-1", "BANK", debit = 0L, credit = 12500L),
            line("2", "ENTRY-1", "EXPENSE", debit = 12500L, credit = 0L)
        )))
    }

    @Test
    fun acceptsBalancedEntryWithMultipleLines() {
        assertTrue(validator.validate(listOf(
            line("1", "ENTRY-1", "BANK", debit = 0L, credit = 10000L),
            line("2", "ENTRY-1", "FOOD", debit = 6000L, credit = 0L),
            line("3", "ENTRY-1", "TRAVEL", debit = 4000L, credit = 0L)
        )))
    }

    @Test
    fun rejectsUnbalancedEntry() {
        assertFalse(validator.validate(listOf(
            line("1", "ENTRY-1", "BANK", debit = 0L, credit = 10000L),
            line("2", "ENTRY-1", "EXPENSE", debit = 9999L, credit = 0L)
        )))
    }

    @Test
    fun rejectsLineWithBothDebitAndCredit() {
        assertFalse(validator.validate(listOf(
            line("1", "ENTRY-1", "BANK", debit = 100L, credit = 100L),
            line("2", "ENTRY-1", "EXPENSE", debit = 0L, credit = 100L)
        )))
    }

    @Test
    fun rejectsZeroAndNegativeAmounts() {
        assertFalse(validator.validate(listOf(
            line("1", "ENTRY-1", "BANK", debit = 0L, credit = 0L),
            line("2", "ENTRY-1", "EXPENSE", debit = 0L, credit = 0L)
        )))
        assertFalse(validator.validate(listOf(
            line("1", "ENTRY-1", "BANK", debit = -100L, credit = 0L),
            line("2", "ENTRY-1", "EXPENSE", debit = 100L, credit = 0L)
        )))
    }

    @Test
    fun rejectsDuplicateLineIdsAndMixedEntryIds() {
        assertFalse(validator.validate(listOf(
            line("DUP", "ENTRY-1", "BANK", debit = 0L, credit = 100L),
            line("DUP", "ENTRY-1", "EXPENSE", debit = 100L, credit = 0L)
        )))
        assertFalse(validator.validate(listOf(
            line("1", "ENTRY-1", "BANK", debit = 0L, credit = 100L),
            line("2", "ENTRY-2", "EXPENSE", debit = 100L, credit = 0L)
        )))
    }

    @Test
    fun rejectsBlankIdentifiers() {
        assertFalse(validator.validate(listOf(
            line("", "ENTRY-1", "BANK", debit = 0L, credit = 100L),
            line("2", "ENTRY-1", "EXPENSE", debit = 100L, credit = 0L)
        )))
        assertFalse(validator.validate(listOf(
            line("1", "ENTRY-1", " ", debit = 0L, credit = 100L),
            line("2", "ENTRY-1", "EXPENSE", debit = 100L, credit = 0L)
        )))
    }

    @Test
    fun rejectsOverflowWhileSummingAmounts() {
        assertFalse(validator.validate(listOf(
            line("1", "ENTRY-1", "BANK", debit = 0L, credit = Long.MAX_VALUE),
            line("2", "ENTRY-1", "EXPENSE", debit = Long.MAX_VALUE, credit = 0L),
            line("3", "ENTRY-1", "OTHER", debit = 1L, credit = 0L)
        )))
    }

    private fun line(
        id: String,
        entryId: String,
        ledgerId: String,
        debit: Long,
        credit: Long
    ) = JournalLineEntity(
        lineId = id,
        entryId = entryId,
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit
    )
}
