package com.acctnaveen.familyaccounting.feature.transactions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonVoucherAmountValidationTest {

    @Test
    fun acceptsValidPositiveDebitOrCreditWithAtMostTwoDecimals() {
        assertTrue(hasValidVoucherLineAmounts("1250", ""))
        assertTrue(hasValidVoucherLineAmounts("", "1250.50"))
        assertTrue(hasValidVoucherLineAmounts(".50", ""))
        assertEquals(125050L, parseVoucherAmountPaise("1250.50"))
    }

    @Test
    fun rejectsBothSidesFilledOrBothSidesEmpty() {
        assertFalse(hasValidVoucherLineAmounts("100", "100"))
        assertFalse(hasValidVoucherLineAmounts("", ""))
    }

    @Test
    fun rejectsZeroNegativeMalformedAndExcessPrecision() {
        assertFalse(hasValidVoucherLineAmounts("0", ""))
        assertFalse(hasValidVoucherLineAmounts("-100", ""))
        assertFalse(hasValidVoucherLineAmounts("1.234", ""))
        assertFalse(hasValidVoucherLineAmounts("abc", ""))
        assertFalse(hasValidVoucherLineAmounts("1,000", ""))
    }

    @Test
    fun permitsAnEmptyFieldWhileTypingButNotAsACompleteLine() {
        assertTrue(isValidVoucherAmountInput(""))
        assertTrue(isValidVoucherAmountInput("12."))
        assertFalse(hasValidVoucherLineAmounts("", ""))
    }
}
