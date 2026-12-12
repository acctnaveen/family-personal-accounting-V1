package com.acctnaveen.familyaccounting.domain.accounting
import org.junit.Assert.*
import org.junit.Test
class TransactionIntelligenceEngineTest {
 private val rule=ApprovedMerchantRule("coffee corner",IntelligenceDirection.DEBIT,"ledger-food",5)
 @Test fun exactApprovedRuleSuggestsWithoutPosting() { val r=TransactionIntelligenceEngine.evaluate(TransactionIntelligenceInput(" Coffee   Corner ",IntelligenceDirection.DEBIT,12500,"sms-1",purposeConfirmed=true,merchantRule=rule)); assertEquals(IntelligenceDecision.SUGGESTED,r.decision); assertEquals(95,r.confidencePercent); assertEquals("ledger-food",r.suggestedLedgerId) }
 @Test fun postedFingerprintBlocksDuplicate() { val r=TransactionIntelligenceEngine.evaluate(TransactionIntelligenceInput("Coffee Corner",IntelligenceDirection.DEBIT,12500,"sms-1",knownPostedFingerprints=setOf("sms-1"),purposeConfirmed=true,merchantRule=rule)); assertEquals(IntelligenceDecision.BLOCKED,r.decision); assertTrue(r.duplicateDetected); assertNull(r.suggestedLedgerId) }
 @Test fun remindersAreBlocked() { val r=TransactionIntelligenceEngine.evaluate(TransactionIntelligenceInput("Bank",IntelligenceDirection.DEBIT,50000,"reminder",isReminderOrNonFinancial=true,purposeConfirmed=true)); assertEquals(IntelligenceDecision.BLOCKED,r.decision) }
 @Test fun unknownPurposeRequiresReview() { val r=TransactionIntelligenceEngine.evaluate(TransactionIntelligenceInput("Person",IntelligenceDirection.CREDIT,100000,"upi")); assertEquals(IntelligenceDecision.NEEDS_REVIEW,r.decision); assertEquals(0,r.confidencePercent) }
 @Test fun unusualAmountSuppressesSuggestion() { val r=TransactionIntelligenceEngine.evaluate(TransactionIntelligenceInput("Coffee Corner",IntelligenceDirection.DEBIT,500000,"sms-2",purposeConfirmed=true,merchantRule=rule,historicalAmountsPaise=listOf(10000,12000,15000,18000,20000))); assertEquals(IntelligenceDecision.NEEDS_REVIEW,r.decision); assertTrue(r.unusualAmount); assertNull(r.suggestedLedgerId) }
 @Test fun punctuationAndWhitespaceAreNormalizedAcrossBankNarrations() {
  assertEquals("coffee corner",TransactionIntelligenceEngine.normalizeMerchant(" COFFEE-CORNER / "))
 }
 @Test fun similarMerchantWordingProvidesReviewSuggestionButNeverAutomaticApproval() {
  val r=TransactionIntelligenceEngine.evaluate(TransactionIntelligenceInput("Coffee Corner POS Terminal",IntelligenceDirection.DEBIT,12500,"sms-fuzzy",purposeConfirmed=true,merchantRule=rule))
  assertEquals(IntelligenceDecision.NEEDS_REVIEW,r.decision)
  assertEquals("ledger-food",r.suggestedLedgerId)
  assertTrue(r.confidencePercent in 50..95)
 }
 @Test fun conflictingUserCorrectionsLowerConfidenceAndRequireReview() {
  val conflicted=rule.copy(conflictingCorrectionCount=1)
  val r=TransactionIntelligenceEngine.evaluate(TransactionIntelligenceInput("Coffee Corner",IntelligenceDirection.DEBIT,12500,"sms-conflict",purposeConfirmed=true,merchantRule=conflicted))
  assertEquals(IntelligenceDecision.NEEDS_REVIEW,r.decision)
  assertEquals("ledger-food",r.suggestedLedgerId)
  assertTrue(r.confidencePercent<95)
  assertTrue(r.reasons.any{it.contains("corrections",ignoreCase=true)})
 }
 @Test fun unrelatedOrSingleWordMerchantDoesNotFuzzyMatch() {
  assertEquals(0.0,TransactionIntelligenceEngine.merchantSimilarity("Amazon","Amazin"),0.0)
  assertTrue(TransactionIntelligenceEngine.merchantSimilarity("Metro Cab","Metro Cafe")<0.78)
 }
 @Test fun oppositeDirectionDoesNotReuseRule() { val r=TransactionIntelligenceEngine.evaluate(TransactionIntelligenceInput("Coffee Corner",IntelligenceDirection.CREDIT,12500,"sms-3",purposeConfirmed=true,merchantRule=rule)); assertEquals(IntelligenceDecision.NEEDS_REVIEW,r.decision); assertNull(r.suggestedLedgerId) }
}
