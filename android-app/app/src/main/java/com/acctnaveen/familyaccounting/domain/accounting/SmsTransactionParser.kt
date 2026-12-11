
package com.acctnaveen.familyaccounting.domain.accounting

import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedBankBalanceAlert(
    val bankName: String,
    val accountLast4: String,
    val balancePaise: Long
)

data class ParsedSmsTransaction(
    val amountPaise: Long,
    val direction: String,
    val transactionDate: Long,
    val transactionReference: String?,
    val accountLast4: String?,
    val merchantOrParty: String?,
    val upiHandle: String?,
    val paymentRail: String,
    val bankName: String?,
    val originalMessage: String,
    val senderAddress: String?,
    val narration: String,
    val sourceFingerprint: String,
    val confidenceScore: Int
)

object SmsTransactionParser {

    private val debitRegex = Regex(
        """(?i)\b(debited|debit|deducted|spent|withdrawn|withdrawal|paid|purchase|purchased|sent|charged)\b"""
    )

    private val creditEventRegex = Regex(
        """(?i)\b(credited|received|deposited|deposit|refund|refunded|reversed|cashback)\b"""
    )
    private val bareCreditRegex = Regex("""(?i)\bcredit\b""")
    private val nonMoneyCreditContextRegex = Regex(
        """(?i)\b(?:available\s+credit|credit\s+limit|credit\s+available|credit\s+balance|credit\s+card)\b"""
    )

    private val referenceRegexes = listOf(
        Regex(
            """(?i)\b(?:UPI\s*(?:REF(?:ERENCE)?(?:\s*NO)?|ID)|UTR(?:\s*NO)?|RRN|IMPS\s*REF|NEFT\s*REF|REF(?:ERENCE)?(?:\s*NO)?|TXN\s*ID|TRANSACTION\s*ID)\s*[:#\-]?\s*([A-Z0-9]{6,24})\b"""
        ),
        Regex(
            """(?i)\bUPI\s*:\s*([A-Z0-9]{8,24})\b"""
        )
    )

    private val accountRegexes = listOf(
        Regex(
            """(?i)\bA\s*/?\s*C\s*(?:NO\.?|ENDING)?\s*[:\-]?\s*[*Xx\s-]*(\d{4})\b"""
        ),
        Regex(
            """(?i)\b(?:ACCOUNT|AC|CARD)\s*(?:NO\.?|ENDING)?\s*[:\-]?\s*[*Xx\s-]*(\d{4})\b"""
        ),
        Regex(
            """(?i)\b[X*]{2,}\s*(\d{4})\b"""
        )
    )

    private val upiHandleRegex = Regex(
        """\b([a-zA-Z0-9._-]+@[a-zA-Z][a-zA-Z0-9]{1,20})\b"""
    )

    private val dateRegex = Regex(
        """\\b(?:\\d{2}[-/]\\d{2}[-/]\\d{2,4}|\\d{4}-\\d{2}-\\d{2}|\\d{2}-[A-Za-z]{3}-\\d{2,4}|\\d{2}[A-Za-z]{3}\\d{2,4})\\b"""
    )

    private val timeRegex = Regex(
        """\b([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?\s*(AM|PM)?\b""",
        RegexOption.IGNORE_CASE
    )

    private val datePatterns = listOf(
        DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MM-yy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MMM-yy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("ddMMMyyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("ddMMMyy", Locale.ENGLISH)
    )

    private val debitMerchantRegexes = listOf(
        Regex(
            """(?is)\b(?:paid\s+to|sent\s+to|to|at|towards|merchant)\s+([A-Za-z0-9&._'@\- ]{2,50}?)(?=\s+(?:on|dt|date|ref|utr|rrn|upi|vpa|avl|bal(?:ance)?|not\s+you|call|for\s+rs)|[.,;]|$)"""
        ),
        Regex(
            """(?i)\bupi/(?:p2m|p2a|dr|cr|\d+)/[^/]+/([A-Za-z0-9 ._-]{2,40})"""
        )
    )

    private val creditPartyRegexes = listOf(
        Regex(
            """(?is)\b(?:received\s+from|credited\s+from)\s+([A-Za-z0-9&._'@\- ]{2,50}?)(?=\s+(?:on|dt|date|ref|utr|rrn|upi|vpa|avl|bal(?:ance)?|in\s+a/c|towards)|[.,;]|$)"""
        )
    )

    private val bankNames = listOf(
        "STATE BANK OF INDIA" to "State Bank of India",
        "STATE BANK" to "State Bank of India",
        "HDFC BANK" to "HDFC Bank",
        "ICICI BANK" to "ICICI Bank",
        "AXIS BANK" to "Axis Bank",
        "KOTAK" to "Kotak Mahindra Bank",
        "PUNJAB NATIONAL BANK" to "Punjab National Bank",
        "PNB" to "Punjab National Bank",
        "BANK OF BARODA" to "Bank of Baroda",
        "CANARA BANK" to "Canara Bank",
        "UNION BANK" to "Union Bank of India",
        "IDFC" to "IDFC FIRST Bank",
        "INDUSIND" to "IndusInd Bank",
        "YES BANK" to "YES Bank",
        "FEDERAL BANK" to "Federal Bank",
        "IDBI" to "IDBI Bank",
        "BANDHAN" to "Bandhan Bank",
        "AU BANK" to "AU Small Finance Bank",
        "PAYTM" to "Paytm Payments Bank",
        "AIRTEL PAYMENTS" to "Airtel Payments Bank"
    )

    private val senderBankPrefixes = listOf(
        "HDFC" to "HDFC Bank",
        "SBI" to "State Bank of India",
        "SBIN" to "State Bank of India",
        "ICICI" to "ICICI Bank",
        "AXIS" to "Axis Bank",
        "KOTAK" to "Kotak Mahindra Bank",
        "PNB" to "Punjab National Bank",
        "BOB" to "Bank of Baroda",
        "CANARA" to "Canara Bank",
        "IDFC" to "IDFC FIRST Bank",
        "INDUS" to "IndusInd Bank",
        "PAYTM" to "Paytm Payments Bank"
    )

    /**
     * Recognises a bank balance-only alert. It is not a voucher transaction:
     * it can update the latest bank-reported balance for an already known
     * exact bank/account mapping, but must never create a transaction draft.
     */
    fun parseBalanceAlert(
        message: String,
        senderAddress: String? = null
    ): ParsedBankBalanceAlert? {
        if (message.isBlank() || message.length > 5000) return null
        // bank_accounts represents deposit accounts; card available-credit
        // alerts must never overwrite a savings/current account balance.
        if (Regex("""(?i)\bcredit\s*card\b|\bcard\s*(?:no\.?|number|ending)\b""").containsMatchIn(message)) return null
        val balance = BankSmsBalanceParser.extractBalancePaise(message) ?: return null
        val bank = detectBankName(message, senderAddress) ?: return null
        val last4 = extractAccountLast4(message) ?: return null
        return ParsedBankBalanceAlert(
            bankName = bank,
            accountLast4 = last4,
            balancePaise = balance
        )
    }

    fun parse(
        message: String,
        senderAddress: String? = null,
        receivedAtMillis: Long = System.currentTimeMillis()
    ): ParsedSmsTransaction? {

        val text = message.trim()

        if (text.isBlank() || text.length > 5000) {
            return null
        }

        val eventClassification = SmsFinancialEventClassifier.classify(text)
        val isAllowedFinancialEvidence =
            eventClassification.eventKind == SmsEventKind.UPCOMING_REMINDER ||
                eventClassification.eventKind == SmsEventKind.FAILED_TRANSACTION ||
                eventClassification.eventKind == SmsEventKind.REFUND ||
                eventClassification.eventKind == SmsEventKind.REVERSAL ||
                (eventClassification.eventKind == SmsEventKind.ACTUAL_DEBIT &&
                    eventClassification.suggestedPurpose == SmsFinancialPurpose.CARD_BILL_SETTLEMENT)

        val completedMandateMovement =
            eventClassification.eventKind in setOf(SmsEventKind.ACTUAL_DEBIT, SmsEventKind.ACTUAL_CREDIT) &&
                eventClassification.direction in setOf(SmsMoneyDirection.DEBIT, SmsMoneyDirection.CREDIT)
        if (isNonTransactionMessage(text) && !isAllowedFinancialEvidence && !completedMandateMovement) {
            return null
        }

        val direction = when (eventClassification.eventKind) {
            SmsEventKind.UPCOMING_REMINDER -> "REMINDER"
            SmsEventKind.FAILED_TRANSACTION -> "FAILED"
            else -> detectDirection(text) ?: return null
        }
        val amountPaise = extractAmountPaise(text) ?: return null

        if (amountPaise <= 0L) {
            return null
        }

        val transactionDate = extractDateMillis(text)
            ?: receivedAtMillis

        val reference = extractReference(text)
        val accountLast4 = extractAccountLast4(text)
        val upiHandle = extractUpiHandle(text)
        val paymentRail = detectPaymentRail(text, upiHandle)
        val merchant = extractMerchantOrParty(text, direction, upiHandle)
        val bankName = detectBankName(text, senderAddress)

        val confidence = calculateConfidence(
            reference = reference,
            merchant = merchant,
            accountLast4 = accountLast4,
            bankName = bankName,
            upiHandle = upiHandle,
            paymentRail = paymentRail
        )

        val fingerprint = createFingerprint(
            senderAddress = senderAddress,
            reference = reference,
            transactionDate = transactionDate,
            amountPaise = amountPaise,
            direction = direction,
            accountLast4 = accountLast4,
            message = text
        )

        return ParsedSmsTransaction(
            amountPaise = amountPaise,
            direction = direction,
            transactionDate = transactionDate,
            transactionReference = reference,
            accountLast4 = accountLast4,
            merchantOrParty = merchant,
            upiHandle = upiHandle,
            paymentRail = paymentRail,
            bankName = bankName,
            originalMessage = text,
            senderAddress = senderAddress,
            narration = buildNarration(
                direction,
                merchant,
                bankName,
                paymentRail
            ),
            sourceFingerprint = fingerprint,
            confidenceScore = confidence
        )
    }

    fun parseAll(
        messages: List<String>,
        senderAddress: String? = null,
        receivedAtMillis: Long = System.currentTimeMillis()
    ): List<ParsedSmsTransaction> {
        return messages.mapNotNull { msg ->
            parse(
                message = msg,
                senderAddress = senderAddress,
                receivedAtMillis = receivedAtMillis
            )
        }
    }

    /**
     * Reject ambiguous messages. Never guess the transaction direction.
     */
    private fun detectDirection(message: String): String? {
        val lower = message.lowercase(Locale.ROOT)

        // Special transaction types must not be posted as ordinary income/expense.
        // These conservative phrases deliberately require explicit wording.
        val isReversal = Regex(
            """\b(?:reversed|reversal|transaction\s+reversed|txn\s+reversed)\b"""
        ).containsMatchIn(lower)

        if (isReversal) return "REVERSAL"

        val isRefund = Regex(
            """\b(?:refund|refunded|refund\s+credited|cashback)\b"""
        ).containsMatchIn(lower)

        if (isRefund) return "REFUND"

        val isOwnAccountTransfer = listOf(
            "self transfer",
            "self-transfer",
            "between your accounts",
            "between own accounts",
            "between your own accounts",
            "own account transfer",
            "transfer to your own account",
            "transferred to your own account",
            "transfer from your own account"
        ).any { lower.contains(it) }

        // Preserve the actual bank-side movement direction when it is present.
        // Contra matching needs one DEBIT draft and one CREDIT draft; returning
        // TRANSFER before checking these words caused valid two-bank SMS pairs
        // to be invisible to the matcher.
        val hasDebit = debitRegex.containsMatchIn(message)
        val hasBareCredit = bareCreditRegex.containsMatchIn(message) &&
            !nonMoneyCreditContextRegex.containsMatchIn(message)
        val hasCredit = creditEventRegex.containsMatchIn(message) || hasBareCredit

        if (hasDebit && hasCredit) return null
        if (hasDebit) return "DEBIT"
        if (hasCredit) return "CREDIT"
        if (isOwnAccountTransfer) return "TRANSFER"

        return null
    }

    private fun extractAmountPaise(message: String): Long? =
        SmsAmountExtractor.extractPaise(message)

    private fun extractReference(message: String): String? {
        for (regex in referenceRegexes) {
            val value = regex.find(message)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()

            if (!value.isNullOrBlank()) {
                return value.uppercase(Locale.ROOT)
            }
        }
        return null
    }

    private fun extractAccountLast4(message: String): String? {
        for (regex in accountRegexes) {
            val value = regex.find(message)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()

            if (!value.isNullOrBlank()) {
                return value
            }
        }
        return null
    }

    private fun extractUpiHandle(message: String): String? {
        return upiHandleRegex.find(message)
            ?.groupValues
            ?.getOrNull(1)
            ?.lowercase(Locale.ROOT)
    }

    private fun detectPaymentRail(
        message: String,
        upiHandle: String?
    ): String {
        val lower = message.lowercase(Locale.ROOT)

        return when {
            upiHandle != null || Regex("""\bupi\b""")
                .containsMatchIn(lower) -> "UPI"

            Regex("""\b(?:card|pos|ecom|e-commerce)\b""")
                .containsMatchIn(lower) -> "CARD"

            Regex("""\b(?:neft|rtgs|imps)\b""")
                .containsMatchIn(lower) -> "NEFT/RTGS/IMPS"

            Regex("""\b(?:atm|cash withdrawal)\b""")
                .containsMatchIn(lower) -> "ATM/CASH"

            else -> "BANK"
        }
    }

    private fun extractDateMillis(message: String): Long? {
        val rawDate = dateRegex.find(message)?.value ?: return null

        val date = datePatterns.firstNotNullOfOrNull { formatter ->
            try {
                LocalDate.parse(rawDate, formatter)
            } catch (_: Exception) {
                null
            }
        } ?: return null

        val timeMatch = timeRegex.find(message)

        val time = if (timeMatch != null) {
            try {
                LocalTime.of(
                    run {
                        val rawHour = timeMatch.groupValues[1].toInt()
                        val meridiem = timeMatch.groupValues.getOrNull(4).orEmpty().uppercase(Locale.ROOT)
                        when (meridiem) {
                            "AM" -> rawHour % 12
                            "PM" -> (rawHour % 12) + 12
                            else -> rawHour
                        }
                    },
                    timeMatch.groupValues[2].toInt(),
                    timeMatch.groupValues[3].ifBlank { "0" }.toInt()
                )
            } catch (_: Exception) {
                LocalTime.MIDNIGHT
            }
        } else {
            LocalTime.MIDNIGHT
        }

        return date.atTime(time)
            .atZone(ZoneId.of("Asia/Kolkata"))
            .toInstant()
            .toEpochMilli()
    }

    private fun extractMerchantOrParty(
        message: String,
        direction: String,
        upiHandle: String?
    ): String? {
        val regexList = if (direction == "CREDIT") {
            creditPartyRegexes + debitMerchantRegexes
        } else {
            debitMerchantRegexes + creditPartyRegexes
        }

        for (regex in regexList) {
            val candidate = regex.find(message)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
                ?.replace(Regex("""(?i)\s+thru$"""), "")
                ?.trim()
                ?.trim('.', ',', ';', ':', '-', '/')

            if (!candidate.isNullOrBlank() &&
                !candidate.equals("your", ignoreCase = true) &&
                !candidate.equals("account", ignoreCase = true) &&
                !candidate.equals("a/c", ignoreCase = true)
            ) {
                return candidate.take(80)
            }
        }

        return upiHandle
    }

    private fun detectBankName(
        text: String,
        senderAddress: String?
    ): String? {
        val upperText = text.uppercase(Locale.ROOT)

        val textMatch = bankNames.firstOrNull { (key, _) ->
            Regex(
                """(?<![A-Z0-9])${Regex.escape(key)}(?![A-Z0-9])"""
            ).containsMatchIn(upperText)
        }?.second

        if (textMatch != null) return textMatch

        val sender = senderAddress.orEmpty()
            .uppercase(Locale.ROOT)
            .replace(Regex("""[^A-Z0-9]"""), "")

        return senderBankPrefixes.firstOrNull { (prefix, _) ->
            sender.contains(prefix)
        }?.second
    }

    private fun buildNarration(
        direction: String,
        merchant: String?,
        bankName: String?,
        paymentRail: String
    ): String {
        val party = merchant ?: "$direction transaction"
        val source = bankName ?: paymentRail
        return "$party ($source)"
    }

    private fun calculateConfidence(
        reference: String?,
        merchant: String?,
        accountLast4: String?,
        bankName: String?,
        upiHandle: String?,
        paymentRail: String
    ): Int {
        var score = 40

        if (reference != null) score += 20
        if (merchant != null) score += 10
        if (accountLast4 != null) score += 10
        if (bankName != null) score += 10
        if (upiHandle != null) score += 5
        if (paymentRail != "BANK") score += 5

        return score.coerceIn(0, 100)
    }

    private fun isNonTransactionMessage(message: String): Boolean {
        val lower = message.lowercase(Locale.ROOT)

        val blockedPhrases = listOf(
            "one time password",
            "verification code",
            "login code",
            "do not share",
            "never share your otp",
            "friendly reminder",
            "payment is due",
            "payment due",
            "emi is due",
            "emi reminder",
            "due by",
            "due on",
            "upcoming emi",
            "upcoming payment",
            "upcoming bill",
            "upcoming due",
            "credit card bill",
            "card bill",
            "bill payment due",
            "bill due",
            "due date",
            "due amount",
            "minimum due",
            "minimum amount due",
            "total amount due",
            "total due",
            "statement balance",
            "statement generated",
            "bill generated",
            "payment reminder",
            "scheduled emi",
            "emi instalment",
            "emi installment",
            "late charges",
            "penalty charges",
            "sufficient funds",
            "insufficient balance",
            "low balance",
            "recharge now",
            "recharge your",
            "pack expires",
            "plan expires",
            "validity expires",
            "incoming service",
            "will stop from tonight",
            "to continue services",
            "collect request",
            "requested money",
            "has requested",
            "mandate registered",
            "autopay set",
            "payment failed",
            "transaction failed",
            "transaction declined",
            "payment declined",
            "unsuccessful",
            "will be debited",
            "will be credited",
            "to be debited",
            "to be credited",
            "transaction initiated",
            "payment initiated",
            "transaction pending",
            "payment pending",
            "standing instruction",
            "mandate for",
            "limited time offer",
            "special offer",
            "promo code",
            "discount up to",
            "shop now"
        )

        if (blockedPhrases.any { lower.contains(it) }) {
            return true
        }

        // Reminder/bill notices often contain words such as "paid" or
        // "debited" in explanatory text. Reject the whole message when
        // the subject is an upcoming bill/EMI rather than a completed txn.
        val reminderPatterns = listOf(
            Regex("""(?is)\b(?:credit\s*card|card)\b.{0,80}\b(?:bill|due|statement)\b"""),
            Regex("""(?is)\b(?:credit\s*card|card)\s+payment\b.{0,50}\b(?:due|upcoming|reminder|payable)\b"""),
            Regex("""(?is)\b(?:emi|install?ment|loan\s+repayment)\b.{0,80}\b(?:due|upcoming|reminder|scheduled|payable)\b"""),
            Regex("""(?is)\b(?:upcoming|reminder|due\s+date|pay\s+by)\b.{0,60}\b(?:emi|install?ment|bill|payment|credit\s*card)\b"""),
            Regex("""(?is)\b(?:minimum|total|statement)\s+(?:amount\s+)?due\b"""),
            Regex("""(?is)\b(?:get|earn|win|upto|up\s+to)\b.{0,60}\bcashback\b"""),
            Regex("""(?is)\bcashback\b.{0,60}\b(?:offer|shop|purchase|spend|promo)\b""")
        )
        if (reminderPatterns.any { it.containsMatchIn(message) }) {
            return true
        }

        if (Regex("""\botp(?:s)?\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(message)
        ) {
            return true
        }

        return false
    }

    private fun createFingerprint(
        senderAddress: String?,
        reference: String?,
        transactionDate: Long,
        amountPaise: Long,
        direction: String,
        accountLast4: String?,
        message: String
    ): String {
        val normalizedSender = senderAddress.orEmpty()
            .trim()
            .uppercase(Locale.ROOT)

        val source = if (!reference.isNullOrBlank()) {
            "$normalizedSender|${accountLast4.orEmpty()}|" +
                "$reference|$amountPaise|$direction"
        } else {
            /*
             * Bank balance and security/help footers can change when the
             * same transaction SMS is repeated. They are not transaction
             * identity, so remove them only from the fingerprint input.
             * The original SMS remains untouched for the review screen.
             */
            val normalizedMessage = message
                .lowercase(Locale.ROOT)
                .replace(
                    Regex(
                        """(?is)\b(?:bal(?:ance)?|avl\.?\s*bal(?:ance)?)\s*(?:inr|rs\.?|₹)?\s*[\d,]+(?:\.\d{1,2})?.*$"""
                    ),
                    ""
                )
                .replace(
                    Regex("""(?is)\bnot\s+you\??.*$"""),
                    ""
                )
                .replace(Regex("""\s+"""), " ")
                .trim()

            // Inbox delivery timestamps can differ when the same bank SMS is
            // re-delivered. Keep the received calendar day (not exact milliseconds)
            // so retries deduplicate without merging transactions from different days.
            val receivedDay = LocalDate.ofInstant(
                java.time.Instant.ofEpochMilli(transactionDate),
                ZoneId.of("Asia/Kolkata")
            ).toEpochDay()

            "$normalizedSender|${accountLast4.orEmpty()}|" +
                "$receivedDay|$amountPaise|$direction|$normalizedMessage"
        }

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(Charsets.UTF_8))

        return digest.joinToString("") { byte ->
            "%02x".format(byte)
        }
    }
}
