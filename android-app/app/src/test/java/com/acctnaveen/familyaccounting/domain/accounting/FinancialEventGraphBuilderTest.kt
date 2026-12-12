package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.*
import org.junit.Test

class FinancialEventGraphBuilderTest {
    private val builder = FinancialEventGraphBuilder()
    private val day = 1_800_000_000_000L

    private fun evidence(
        id: String,
        source: FinancialEvidenceSource,
        reference: String? = "UTR123456789",
        amount: Long = 125_000L,
        direction: FinancialMoneyDirection = FinancialMoneyDirection.DEBIT,
        date: Long = day,
        account: String? = null,
        voucher: String? = null
    ) = FinancialEventEvidence(id, source, "fp-$id", reference, amount, direction, date, account, voucher)

    @Test fun linksBankSmsUpiSmsAndStatementAsOneEvent() {
        val result = builder.build(listOf(
            evidence("sms-bank", FinancialEvidenceSource.BANK_SMS, voucher = "V1"),
            evidence("sms-upi", FinancialEvidenceSource.UPI_SMS, date = day + 60_000L),
            evidence("statement", FinancialEvidenceSource.BANK_STATEMENT, date = day + 120_000L)
        ))
        assertEquals(1, result.events.size)
        assertEquals(3, result.events.single().evidence.size)
        assertEquals(setOf("V1"), result.events.single().postedVoucherIds)
        assertTrue(result.events.single().hasMultipleSources)
        assertEquals(100, result.events.single().matchConfidence)
        assertTrue(result.ambiguousEvidenceIds.isEmpty())
    }

    @Test fun amountDirectionOrReferenceMismatchNeverJoins() {
        val result = builder.build(listOf(
            evidence("a", FinancialEvidenceSource.BANK_SMS),
            evidence("b", FinancialEvidenceSource.BANK_STATEMENT, amount = 125_001L),
            evidence("c", FinancialEvidenceSource.UPI_SMS, direction = FinancialMoneyDirection.CREDIT),
            evidence("d", FinancialEvidenceSource.CARD_STATEMENT, reference = "OTHER123456")
        ))
        assertEquals(4, result.events.size)
        assertTrue(result.events.all { it.evidence.size == 1 })
    }

    @Test fun ambiguousRepeatedReferenceIsNotAutoMerged() {
        val result = builder.build(listOf(
            evidence("bank1", FinancialEvidenceSource.BANK_SMS),
            evidence("bank2", FinancialEvidenceSource.BANK_SMS, date = day + 1_000L),
            evidence("statement", FinancialEvidenceSource.BANK_STATEMENT, date = day + 2_000L)
        ))
        assertEquals(3, result.events.size)
        assertEquals(setOf("bank1", "bank2", "statement"), result.ambiguousEvidenceIds)
        assertTrue(result.events.all { it.needsReview })
    }

    @Test fun accountMismatchBlocksCrossSourceLink() {
        val result = builder.build(listOf(
            evidence("sms", FinancialEvidenceSource.BANK_SMS, account = "HDFC-1234"),
            evidence("statement", FinancialEvidenceSource.BANK_STATEMENT, account = "HDFC-9876")
        ))
        assertEquals(2, result.events.size)
    }

    @Test fun weakOrMissingReferenceDoesNotAutoJoin() {
        val result = builder.build(listOf(
            evidence("a", FinancialEvidenceSource.BANK_SMS, reference = "123"),
            evidence("b", FinancialEvidenceSource.BANK_STATEMENT, reference = "123")
        ))
        assertEquals(2, result.events.size)
    }

    @Test fun stableIdentityDoesNotDependOnInputOrderOrEvidenceIdWhenReferenceExists() {
        val first = builder.build(listOf(
            evidence("sms", FinancialEvidenceSource.BANK_SMS),
            evidence("statement", FinancialEvidenceSource.BANK_STATEMENT)
        )).events.single().eventId
        val second = builder.build(listOf(
            evidence("statement", FinancialEvidenceSource.BANK_STATEMENT),
            evidence("sms", FinancialEvidenceSource.BANK_SMS)
        )).events.single().eventId
        assertEquals(first, second)
    }

    @Test fun reusedReferenceOnSeparateSameSourceMovementsKeepsUniqueEventIds() {
        val result = builder.build(listOf(
            evidence("first", FinancialEvidenceSource.BANK_SMS),
            evidence("second", FinancialEvidenceSource.BANK_SMS)
        ))
        assertEquals(2, result.events.size)
        assertEquals(2, result.events.map { it.eventId }.distinct().size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateEvidenceIdsAreRejected() {
        builder.build(listOf(
            evidence("same", FinancialEvidenceSource.BANK_SMS),
            evidence("same", FinancialEvidenceSource.BANK_STATEMENT)
        ))
    }
}
