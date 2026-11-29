package com.acctnaveen.familyaccounting.domain.accounting

import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedSmsTransaction(
    val amountPaise: Long,
    val direction: String, // "DEBIT" or "CREDIT"
    val transactionDate: Long,
    val transactionReference: String?,
    val accountLast4: String?,
    val merchantOrParty: String?,
    val upiHandle: String?,
    val paymentRail: String, // "UPI", "CARD", "NEFT/RTGS/IMPS", "ATM/CASH", "BANK"
    val bankName: String?,
    val originalMessage: String,
    val senderAddress: String?,
    val narration: String,
    val sourceFingerprint: String,
    val confidenceScore: Int
)

object SmsTransactionParser {

    private val amountRegex = Regex(
        """(?i)(?:INR|Rs\.?|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val debitRegex = Regex(
        """(?i)\b(debited|debit|deducted|spent|withdrawn|withdrawal|paid|purchase|purchased|sent|charged)\b"""
    )

    private val creditRegex = Regex(
        """(?i)\b(credited|credit|received|deposited|deposit|refund|refunded|reversed|cashback)\b"""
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
            """(?i)\bA\s*/?\s*C\s*(?:NO\.?|ENDING)?\s*[:\-]?\s*[*Xx\s-]*(\d{3,4})\b"""
        ),
        Regex(
            """(?i)\b(?:ACCOUNT|AC|CARD)\s*(?:NO\.?|ENDING)?\s*[:\-]?\s*[*Xx\s-]*(\d{3,4})\b"""
        ),
        Regex(
            """(?i)\b[X*]{2,}\s*(\d{3,4})\b"""
        )
    )

    private val upiHandleRegex = Regex(
        """\b([a-zA-Z0-9._-]+@[a-zA-Z][a-zA-Z0-9]{1,20})\b"""
    )

    private val dateRegex = Regex(
        """\b(?:\d{2}[-/]\d{2}[-/]\d{2,4}|\d{4}-\d{2}-\d{2}|\d{2}-[A-Za-z]{3}-\d{2,4})\b"""
    )

    private val datePatterns = listOf(
        DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MM-yy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MMM-yy", Locale.ENGLISH)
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
            """(?is)\b(?:received\s+from|from|by)\s+([A-Za-z0-9&._'@\- ]{2,50}?)(?=\s+(?:on|dt|date|ref|utr|rrn|upi|vpa|avl|bal(?:ance)?|in\s+a/c|towards)|[.,;]|$)"""
        )
    )

    private val bankNames = listOf(
        "HDFC" to "HDFC Bank",
        "STATE BANK" to "State Bank of India",
        "SBI" to "State Bank of India",
        "ICICI" to "ICICI Bank",
        "AXIS" to "Axis Bank",
        "KOTAK" to "Kotak Mahindra Bank",
        "PNB" to "Punjab National Bank",
        "BANK OF BARODA" to "Bank of Baroda",
        "BOB" to "Bank of Baroda",
        "CANARA" to "Canara Bank",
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

    /**
     * Parses a single SMS candidate without mutating ledgers or account balances.
     */
    fun parse(
        message: String,
        senderAddress: String? = null,
        receivedAtMillis: Long = System.currentTimeMillis()
    ): ParsedSmsTransaction? {
        val text = message.trim()
        if (text.isBlank() || text.length > 5000) {
            return null
        }

        if (isNonTransactionMessage(text)) {
            return null
        }

        val direction = detectDirection(text) ?: return null
        val amountPaise = extractAmountPaise(text) ?: return null
        if (amountPaise <= 0L) {
            return null
        }

        val transactionDate = extractDateMillis(text) ?: receivedAtMillis
        val reference = extractReference(text)
        val accountLast4 = extractAccountLast4(text)
        val upiHandle = extractUpiHandle(text)
        val paymentRail = detectPaymentRail(text, upiHandle)
        val merchant = extractMerchantOrParty(text, direction, upiHandle)
        val bankName = detectBankName(text, senderAddress)

        val confidence = calculateConfidence(
            text = text,
            reference = reference,
            merchant = merchant,
            accountLast4 = accountLast4,
            bankName = bankName,
            upiHandle = upiHandle
        )

        val fingerprint = createFingerprint(
            senderAddress = senderAddress,
            reference = reference,
            transactionDate = transactionDate,
            amountPaise = amountPaise,
            direction = direction,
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
            narration = buildNarration(direction, merchant, bankName, paymentRail),
            sourceFingerprint = fingerprint,
            confidenceScore = confidence
        )
    }

    /**
     * Parses separate SMS messages independently so distinct alerts never merge.
     */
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

    private fun detectDirection(message: String): String? {
        val lower = message.lowercase(Locale.ROOT)
        // Explicit reversal/refund messages represent incoming credit to the user.
        if (lower.contains("refund") || lower.contains("reversed") || lower.contains("cashback")) {
            return "CREDIT"
        }

        val hasDebit = debitRegex.containsMatchIn(message)
        val hasCredit = creditRegex.containsMatchIn(message)

        return when {
            hasDebit && !hasCredit -> "DEBIT"
            hasCredit && !hasDebit -> "CREDIT"
            // If both appear (e.g., "debited ... credited to beneficiary"), favor the action on user's account.
            hasDebit && hasCredit -> {
                if (lower.indexOfAny(listOf("debited", "spent", "paid", "withdrawn", "sent")) <
                    lower.indexOfAny(listOf("credited", "received", "deposited"))
                ) {
                    "DEBIT"
                } else {
                    "CREDIT"
                }
            }
            else -> null
        }
    }

    /**
     * Extracts the primary transaction amount in paise (1 INR = 100 paise)
     * and avoids later balance figures when possible.
     */
    private fun extractAmountPaise(message: String): Long? {
        val matches = amountRegex.findAll(message).toList()
        if (matches.isEmpty()) return null

        val primaryMatch = matches.firstOrNull { match ->
            val windowStart = (match.range.first - 24).coerceAtLeast(0)
            val contextBefore = message.substring(windowStart, match.range.first).lowercase(Locale.ROOT)
            !contextBefore.contains("avl bal") &&
                !contextBefore.contains("avail bal") &&
                !contextBefore.contains("available bal") &&
                !contextBefore.contains("total bal") &&
                !contextBefore.contains("outstanding") &&
                !contextBefore.contains("limit")
        } ?: matches.first()

        val rawAmount = primaryMatch.groupValues[1].replace(",", "").trim()
        return try {
            BigDecimal(rawAmount)
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    private fun extractReference(message: String): String? {
        for (regex in referenceRegexes) {
            val value = regex.find(message)?.groupValues?.getOrNull(1)?.trim()
            if (!value.isNullOrBlank()) {
                return value.uppercase(Locale.ROOT)
            }
        }
        return null
    }

    private fun extractAccountLast4(message: String): String? {
        for (regex in accountRegexes) {
            val value = regex.find(message)?.groupValues?.getOrNull(1)?.trim()
            if (!value.isNullOrBlank()) {
                return value
            }
        }
        return null
    }

    private fun extractUpiHandle(message: String): String? {
        return upiHandleRegex.find(message)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
    }

    private fun detectPaymentRail(message: String, upiHandle: String?): String {
        val lower = message.lowercase(Locale.ROOT)
        return when {
            upiHandle != null || lower.contains("upi") -> "UPI"
            lower.contains("card") || lower.contains("pos") -> "CARD"
            lower.contains("neft") || lower.contains("rtgs") || lower.contains("imps") -> "NEFT/RTGS/IMPS"
            lower.contains("atm") || lower.contains("cash withdrawal") -> "ATM/CASH"
            else -> "BANK"
        }
    }

    private fun extractDateMillis(message: String): Long? {
        val rawDate = dateRegex.find(message)?.value ?: return null
        for (formatter in datePatterns) {
            try {
                val date = LocalDate.parse(rawDate, formatter)
                return date.atStartOfDay(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            } catch (_: Exception) {
                // Continue to next supported pattern.
            }
        }
        return null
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
                !candidate.equals("a/c", ignoreCase = true) &&
                !candidate.equals("account", ignoreCase = true)
            ) {
                return candidate.take(80)
            }
        }

        return upiHandle
    }

    private fun detectBankName(text: String, senderAddress: String?): String? {
        val combined = "${senderAddress.orEmpty()} $text".uppercase(Locale.ROOT)
        return bankNames.firstOrNull { (key, _) -> combined.contains(key) }?.second
    }

    private fun buildNarration(
        direction: String,
        merchant: String?,
        bankName: String?,
        paymentRail: String
    ): String {
        val counterparty = merchant ?: "$direction transaction"
        val via = bankName ?: paymentRail
        return "$counterparty ($via)"
    }

    private fun calculateConfidence(
        text: String,
        reference: String?,
        merchant: String?,
        accountLast4: String?,
        bankName: String?,
        upiHandle: String?
    ): Int {
        var score = 45
        if (reference != null) score += 20
        if (merchant != null) score += 10
        if (accountLast4 != null) score += 10
        if (bankName != null) score += 10
        if (upiHandle != null || text.contains("UPI", ignoreCase = true)) score += 5
        return score.coerceIn(0, 100)
    }

    /**
     * Rejects reminders, balance alerts, bill notices, mandates, collect requests, and OTPs.
     */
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
            "minimum amount due",
            "total amount due",
            "bill generated",
            "statement generated",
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
            "declined",
            "failed",
            "unsuccessful"
        )

        if (blockedPhrases.any { lower.contains(it) }) {
            return true
        }

        if (lower.contains("automatically debited") &&
            (lower.contains("will be") || lower.contains("ensure that sufficient funds"))
        ) {
            return true
        }

        if (Regex("""\botp(?:s)?\b""", RegexOption.IGNORE_CASE).containsMatchIn(message)) {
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
        message: String
    ): String {
        val source = if (!reference.isNullOrBlank()) {
            "${senderAddress.orEmpty().trim().uppercase(Locale.ROOT)}|$reference|$amountPaise|$direction"
        } else {
            val normalizedMessage = message
                .lowercase(Locale.ROOT)
                .replace(Regex("""\s+"""), " ")
                .trim()
            "${senderAddress.orEmpty().trim().uppercase(Locale.ROOT)}|$transactionDate|$amountPaise|$direction|$normalizedMessage"
        }

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(Charsets.UTF_8))

        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
