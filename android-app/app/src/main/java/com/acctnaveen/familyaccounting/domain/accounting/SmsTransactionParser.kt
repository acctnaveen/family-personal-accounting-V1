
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
    val direction: String,
    val transactionDate: Long,
    val transactionReference: String?,
    val accountLast4: String?,
    val merchantOrParty: String?,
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
        """(?i)\b(debited|debit|deducted|spent|withdrawn|withdrawal|paid|purchase|sent)\b"""
    )

    private val creditRegex = Regex(
        """(?i)\b(credited|credit|received|deposited|deposit|refund|reversed)\b"""
    )

    private val referenceRegexes = listOf(
        Regex(
            """(?i)\b(?:UPI\s*(?:REF(?:ERENCE)?(?:\s*NO)?|ID)|UTR(?:\s*NO)?|REF(?:ERENCE)?(?:\s*NO)?|TXN\s*ID|TRANSACTION\s*ID)\s*[:#\-]?\s*([A-Z0-9]{6,})"""
        ),
        Regex(
            """(?i)\bUPI\s*:\s*([A-Z0-9]{8,})"""
        )
    )

    private val accountRegexes = listOf(
        Regex(
            """(?i)\bA\s*/?\s*C\s*(?:NO\.?)?\s*[:\-]?\s*[*Xx\s-]*(\d{4})\b"""
        ),
        Regex(
            """(?i)\b(?:ACCOUNT|AC)\s*(?:NO\.?)?\s*[:\-]?\s*[*Xx\s-]*(\d{4})\b"""
        ),
        Regex(
            """(?i)\bX{2,}\s*(\d{4})\b"""
        )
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

    private val merchantRegexes = listOf(
        Regex(
            """(?is)\bto\s+(.+?)(?=\s+(?:on|dt|ref|upi|vpa|bal(?:ance)?|not\s+you|call|sent\s+rs)|[.,;]|$)"""
        ),
        Regex(
            """(?is)\b(?:towards|merchant)\s+(.+?)(?=\s+(?:on|dt|ref|upi|vpa|bal(?:ance)?|not\s+you)|[.,;]|$)"""
        )
    )

    private val bankNames = listOf(
        "HDFC" to "HDFC Bank",
        "SBI" to "State Bank of India",
        "ICICI" to "ICICI Bank",
        "AXIS" to "Axis Bank",
        "KOTAK" to "Kotak Mahindra Bank",
        "PNB" to "Punjab National Bank",
        "BOB" to "Bank of Baroda",
        "CANARA" to "Canara Bank",
        "IDFC" to "IDFC FIRST Bank",
        "INDUSIND" to "IndusInd Bank",
        "YES BANK" to "YES Bank",
        "UNION BANK" to "Union Bank of India",
        "FEDERAL BANK" to "Federal Bank",
        "PAYTM" to "Paytm Payments Bank"
    )

    /**
     * Parse one SMS message.
     *
     * This method never creates a voucher or changes an account balance.
     * It only returns a transaction candidate for user review.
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

        val transactionDate = extractDateMillis(text)
            ?: receivedAtMillis

        val reference = extractReference(text)
        val accountLast4 = extractAccountLast4(text)
        val merchant = extractMerchant(text)
        val bankName = detectBankName(text, senderAddress)

        val confidence = calculateConfidence(
            text = text,
            reference = reference,
            merchant = merchant,
            accountLast4 = accountLast4,
            bankName = bankName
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
            bankName = bankName,
            originalMessage = text,
            senderAddress = senderAddress,
            narration = merchant ?: "$direction transaction",
            sourceFingerprint = fingerprint,
            confidenceScore = confidence
        )
    }

    /**
     * Parse a collection of separate SMS messages.
     *
     * Each SMS is processed independently so that multiple transactions
     * are never accidentally combined into one voucher candidate.
     */
    fun parseAll(
        messages: List<String>,
        senderAddress: String? = null,
        receivedAtMillis: Long = System.currentTimeMillis()
    ): List<ParsedSmsTransaction> {
        return messages.mapNotNull { message ->
            parse(
                message = message,
                senderAddress = senderAddress,
                receivedAtMillis = receivedAtMillis
            )
        }
    }

    private fun detectDirection(message: String): String? {
        val hasDebit = debitRegex.containsMatchIn(message)
        val hasCredit = creditRegex.containsMatchIn(message)

        if (hasDebit == hasCredit) {
            return null
        }

        return if (hasDebit) "DEBIT" else "CREDIT"
    }

    /**
     * The first currency amount is treated as the transaction amount.
     * Later amounts such as available balance are not selected.
     */
    private fun extractAmountPaise(message: String): Long? {
        val match = amountRegex.find(message) ?: return null

        val rawAmount = match.groupValues[1]
            .replace(",", "")
            .trim()

        return try {
            BigDecimal(rawAmount)
                .setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    private fun extractReference(message: String): String? {
        for (regex in referenceRegexes) {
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

    private fun extractAccountLast4(message: String): String? {
        for (regex in accountRegexes) {
            val value = regex.find(message)
                ?.groupValues
                ?.getOrNull(1)

            if (!value.isNullOrBlank()) {
                return value
            }
        }

        return null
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
                // Try the next supported date format.
            }
        }

        return null
    }

    private fun extractMerchant(message: String): String? {
        for (regex in merchantRegexes) {
            val candidate = regex.find(message)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
                ?.replace(Regex("""(?i)\s+thru$"""), "")
                ?.trim()
                ?.trim('.', ',', ';', ':', '-')

            if (!candidate.isNullOrBlank()) {
                return candidate.take(80)
            }
        }

        return null
    }

    private fun detectBankName(
        text: String,
        senderAddress: String?
    ): String? {
        val combined = "${senderAddress.orEmpty()} $text"
            .uppercase(Locale.ROOT)

        return bankNames.firstOrNull { (key, _) ->
            combined.contains(key)
        }?.second
    }

    private fun calculateConfidence(
        text: String,
        reference: String?,
        merchant: String?,
        accountLast4: String?,
        bankName: String?
    ): Int {
        var score = 45

        if (reference != null) score += 20
        if (merchant != null) score += 10
        if (accountLast4 != null) score += 10
        if (bankName != null) score += 10
        if (text.contains("UPI", ignoreCase = true)) score += 5
        if (text.contains("A/C", ignoreCase = true) ||
            text.contains("A/c", ignoreCase = true)
        ) {
            score += 5
        }

        return score.coerceIn(0, 100)
    }

    /**
     * Rejects messages that mention money but are not completed transactions.
     *
     * Future EMI reminders and promotional recharge alerts must not
     * become accounting transactions.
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
            "emi of",
            "due by",
            "due on",
            "loan with",
            "late charges",
            "penalty charges",
            "sufficient funds",
            "recharge now",
            "recharge your",
            "incoming service",
            "will stop from tonight",
            "to continue services"
        )

        if (blockedPhrases.any { lower.contains(it) }) {
            return true
        }

        // An EMI scheduled for a future date is not a completed debit.
        if (lower.contains("automatically debited") &&
            (lower.contains("will be") ||
                lower.contains("ensure that sufficient funds"))
        ) {
            return true
        }

        // OTP/security notices are rejected even if they contain a rupee amount.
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
        message: String
    ): String {
        val source = if (!reference.isNullOrBlank()) {
            "${senderAddress.orEmpty()}|$reference|$amountPaise|$direction"
        } else {
            val normalizedMessage = message
                .lowercase(Locale.ROOT)
                .replace(Regex("""\s+"""), " ")
                .trim()

            "${senderAddress.orEmpty()}|$transactionDate|" +
                "$amountPaise|$direction|$normalizedMessage"
        }

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(Charsets.UTF_8))

        return digest.joinToString("") { byte ->
            "%02x".format(byte)
        }
    }
}
