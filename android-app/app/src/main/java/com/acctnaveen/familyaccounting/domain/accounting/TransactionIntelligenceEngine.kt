package com.acctnaveen.familyaccounting.domain.accounting
import java.util.Locale
enum class IntelligenceDirection { DEBIT, CREDIT, UNKNOWN }
enum class IntelligenceDecision { BLOCKED, NEEDS_REVIEW, SUGGESTED }
data class ApprovedMerchantRule(val merchantKey:String,val direction:IntelligenceDirection,val ledgerId:String,val approvedPostingCount:Int)
data class TransactionIntelligenceInput(val merchant:String?,val direction:IntelligenceDirection,val amountPaise:Long,val sourceFingerprint:String?,val knownPostedFingerprints:Set<String> = emptySet(),val isReminderOrNonFinancial:Boolean = false,val purposeConfirmed:Boolean = false,val merchantRule:ApprovedMerchantRule? = null,val historicalAmountsPaise:List<Long> = emptyList())
data class TransactionIntelligenceResult(val decision:IntelligenceDecision,val confidencePercent:Int,val suggestedLedgerId:String? = null,val duplicateDetected:Boolean = false,val unusualAmount:Boolean = false,val reasons:List<String>)
/** Deterministic suggestion layer only. It never creates or posts a voucher. */
object TransactionIntelligenceEngine {
 fun normalizeMerchant(value:String?):String=value.orEmpty().trim().lowercase(Locale.ROOT).replace(Regex("\\s+")," ")
 fun evaluate(input:TransactionIntelligenceInput):TransactionIntelligenceResult {
  val fingerprint=input.sourceFingerprint?.trim().orEmpty()
  if(fingerprint.isNotEmpty() && input.knownPostedFingerprints.any{it.trim()==fingerprint})
   return TransactionIntelligenceResult(IntelligenceDecision.BLOCKED,100,duplicateDetected=true,reasons=listOf("The same source fingerprint is already posted. Do not create another voucher."))
  if(input.isReminderOrNonFinancial)
   return TransactionIntelligenceResult(IntelligenceDecision.BLOCKED,100,reasons=listOf("This is a reminder or non-financial message, not a completed transaction."))
  if(input.amountPaise<=0L || input.direction==IntelligenceDirection.UNKNOWN || !input.purposeConfirmed) {
   val reason=when { input.amountPaise<=0L -> "A positive transaction amount is required."; input.direction==IntelligenceDirection.UNKNOWN -> "Confirm debit or credit before selecting a voucher."; else -> "Confirm transaction purpose; direction or counterparty alone is not enough." }
   return TransactionIntelligenceResult(IntelligenceDecision.NEEDS_REVIEW,0,reasons=listOf(reason))
  }
  val rule=input.merchantRule
  val matched=rule!=null && normalizeMerchant(input.merchant).isNotEmpty() && normalizeMerchant(input.merchant)==normalizeMerchant(rule.merchantKey) && input.direction==rule.direction && rule.ledgerId.isNotBlank()
  val confidence=if(!matched) 0 else when { rule!!.approvedPostingCount>=5 -> 95; rule!!.approvedPostingCount>=3 -> 90; rule!!.approvedPostingCount>=2 -> 85; else -> 75 }
  val history=input.historicalAmountsPaise.filter{it>0L}.sorted()
  val med=median(history)
  val unusual=med!=null && input.amountPaise>maxOf(safeMultiply(med,3),safeAdd(med,50_000))
  val reasons=mutableListOf<String>()
  if(matched) reasons += "Exact merchant and direction match an approved rule (" + rule!!.approvedPostingCount + " prior approved postings)." else reasons += "No exact approved merchant-and-direction rule matched; choose the ledger manually."
  if(unusual) reasons += "Amount is unusually high compared with the historical median; verify before posting."
  return TransactionIntelligenceResult(if(matched && !unusual) IntelligenceDecision.SUGGESTED else IntelligenceDecision.NEEDS_REVIEW,confidence,rule?.ledgerId?.takeIf{matched && !unusual},unusualAmount=unusual,reasons=reasons)
 }
 private fun median(v:List<Long>):Long? { if(v.isEmpty()) return null; val i=v.size/2; return if(v.size%2==1) v[i] else v[i-1]/2+v[i]/2+(v[i-1]%2+v[i]%2)/2 }
 private fun safeMultiply(v:Long,f:Long):Long=if(v>Long.MAX_VALUE/f) Long.MAX_VALUE else v*f
 private fun safeAdd(v:Long,n:Long):Long=if(v>Long.MAX_VALUE-n) Long.MAX_VALUE else v+n
}
