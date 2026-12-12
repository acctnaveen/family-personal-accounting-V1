package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.*
import org.junit.Test

class FinancialEventAuditEngineTest {
    @Test fun reportsMultiplePostedVouchersForOneEventAsError() {
        val event = FinancialEvent(
            eventId = "event-1",
            amountPaise = 10_000L,
            direction = FinancialMoneyDirection.DEBIT,
            occurredAt = 1_800_000_000_000L,
            normalizedReference = "UTR123456",
            evidence = listOf(
                evidence("sms", FinancialEvidenceSource.BANK_SMS, "V1"),
                evidence("statement", FinancialEvidenceSource.BANK_STATEMENT, "V2")
            ),
            postedVoucherIds = setOf("V1", "V2"),
            matchConfidence = 100,
            needsReview = true
        )
        val report = FinancialEventAuditEngine.inspect(
            FinancialEventGraphResult(listOf(event), emptySet(), emptySet())
        )
        assertEquals(1, report.errorCount)
        assertEquals("MULTIPLE_VOUCHERS_FOR_EVENT", report.findings.single().code)
    }

    @Test fun reportsAmbiguousMatchAsWarningNotAutomaticError() {
        val event = FinancialEvent(
            eventId = "event-2",
            amountPaise = 10_000L,
            direction = FinancialMoneyDirection.DEBIT,
            occurredAt = 1_800_000_000_000L,
            normalizedReference = "UTR123456",
            evidence = listOf(evidence("a", FinancialEvidenceSource.BANK_SMS), evidence("b", FinancialEvidenceSource.BANK_STATEMENT)),
            postedVoucherIds = emptySet(),
            matchConfidence = 0,
            needsReview = true
        )
        val report = FinancialEventAuditEngine.inspect(
            FinancialEventGraphResult(listOf(event), setOf("a", "b"), emptySet())
        )
        assertEquals(1, report.warningCount)
        assertEquals(0, report.errorCount)
    }

    @Test fun cleanSingleSourceEvidenceProducesNoFinding() {
        val graph = FinancialEventGraphBuilder().build(
            listOf(evidence("one", FinancialEvidenceSource.BANK_SMS))
        )
        val report = FinancialEventAuditEngine.inspect(graph)
        assertTrue(report.isClean)
        assertEquals(1, report.auditedEvidenceCount)
    }

    private fun evidence(id: String, source: FinancialEvidenceSource, voucher: String? = null) =
        FinancialEventEvidence(
            evidenceId = id,
            source = source,
            fingerprint = "fp-$id",
            transactionReference = "UTR123456",
            amountPaise = 10_000L,
            direction = FinancialMoneyDirection.DEBIT,
            occurredAt = 1_800_000_000_000L,
            postedVoucherId = voucher
        )
}
