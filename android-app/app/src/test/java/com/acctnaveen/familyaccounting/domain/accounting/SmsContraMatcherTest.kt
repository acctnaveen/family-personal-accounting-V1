package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsContraMatcherTest {
    private val matcher = SmsContraMatcher()

    private fun draft(
        id: String,
        bank: String,
        last4: String,
        direction: String,
        amount: Long = 125_000L,
        date: Long = 1_000_000L,
        reference: String? = null,
        status: String = "PENDING_REVIEW"
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = "SMS",
        sourceFingerprint = id,
        bankName = bank,
        accountLast4 = last4,
        transactionReference = reference,
        transactionDate = date,
        amountPaise = amount,
        direction = direction,
        narration = "Transfer",
        status = status
    )

    @Test fun suggestsOppositeDirectionSameAmountAcrossDifferentAccounts() {
        val result = matcher.suggest(
            listOf(
                draft("out", "HDFC", "1234", "DEBIT"),
                draft("in", "SBI", "9876", "CREDIT", date = 1_100_000L)
            )
        )
        assertEquals(1, result.size)
        assertEquals("out", result.single().outgoingDraftId)
        assertEquals("in", result.single().incomingDraftId)
        assertEquals(90, result.single().confidenceScore)
    }

    @Test fun matchingBankReferenceGetsHighestConfidence() {
        val result = matcher.suggest(
            listOf(
                draft("out", "HDFC", "1234", "DEBIT", reference = "UTR-ABC123"),
                draft("in", "SBI", "9876", "CREDIT", reference = "utr abc123")
            )
        )
        assertEquals(100, result.single().confidenceScore)
    }

    @Test fun doesNotMatchSameAccount() {
        val result = matcher.suggest(
            listOf(
                draft("out", "HDFC", "1234", "DEBIT"),
                draft("in", "HDFC", "1234", "CREDIT")
            )
        )
        assertTrue(result.isEmpty())
    }

    @Test fun doesNotMatchDifferentAmountsOrDirections() {
        val result = matcher.suggest(
            listOf(
                draft("out", "HDFC", "1234", "DEBIT"),
                draft("in", "SBI", "9876", "CREDIT", amount = 125_001L),
                draft("other", "ICICI", "5555", "DEBIT")
            )
        )
        assertTrue(result.isEmpty())
    }

    @Test fun rejectsConflictingReferencesAndOutOfWindowDates() {
        val conflicting = matcher.suggest(
            listOf(
                draft("out", "HDFC", "1234", "DEBIT", reference = "UTR111"),
                draft("in", "SBI", "9876", "CREDIT", reference = "UTR222")
            )
        )
        val tooLate = matcher.suggest(
            listOf(
                draft("out", "HDFC", "1234", "DEBIT"),
                draft("in", "SBI", "9876", "CREDIT", date = 1_000_000L + 4L * 86_400_000L)
            )
        )
        assertTrue(conflicting.isEmpty())
        assertTrue(tooLate.isEmpty())
    }

    @Test fun excludesAlreadyPostedAndNonSmsDrafts() {
        val result = matcher.suggest(
            listOf(
                draft("out", "HDFC", "1234", "DEBIT", status = "POSTED"),
                draft("in", "SBI", "9876", "CREDIT")
            )
        )
        assertTrue(result.isEmpty())
    }
}
