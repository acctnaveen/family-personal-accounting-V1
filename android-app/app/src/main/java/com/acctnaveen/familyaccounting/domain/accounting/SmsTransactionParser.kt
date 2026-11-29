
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

    private val debitKeywords = listOf(
        "debited",
        "debit",
        "deducted",
        "spent",
        "withdrawn",
        "withdrawal",
        "paid",
        "purchase",
        "sent"
    )

    private val creditKeywords = listOf(
        "credited",
        "credit",
        "received",
        "deposited",
        "deposit",
        "refund",
        "reversed"
    )

    private val referenceRegex = Regex(
        """(?i)(?:UPI\s*(?:REF(?:ERENCE)?(?:\s*NO)?|ID)|UTR(?:\s*NO)?|REF(?:ERENCE)?(?:\s*NO)?|TXN\s*ID|TRANSACTION\s*ID)\s*[:#\-]?\s*([A-Z0-9]{6,})"""
    )

    private val accountRegex = Regex(
        """(?i)(?:A/C|AC|ACCOUNT|XX|X{2,})\s*(?:NO\.?)?\s*[:\-]?\s*(?:X{2,})?(\d{4})\b"""
    )

    private val datePatterns = listOf(
        DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd-MMM-yy", Locale.ENGLISH)
    )

    private val dateRegex = Regex(
        """\b(?:\d{2}[-/]\d{2}[-/]\d{4}|\d{4}-\d{2}-\d{2}|\d{2}-[A-Za-z]{3}-\d{2,4})\b"""
    )

    private val merchantRegexes = listOf(
        Regex("""(?i)\b(?:to|towards)\s+([A-Za-z0-9@._\- ]{2,45}?)(?:\s+(?:UPI|VPA|REF|UTR|ON|AT|AVAIL|BAL|A/C)|[.,;]|$)"""),
        Regex("""(?i)\b(?:at|merchant)\s+([A-Za-z0-9@._\- ]{2,45}?)(?:\s+(?:ON|REF|UTR|AVAIL|BAL)|[.,;]|$)""")
    )

    private val bankNames = listOf(
        "SBI" to "State Bank of India",
        "HDFC" to "HDFC Bank",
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
     * Parses one SMS into a reviewable transaction candidate.
     *
     * No voucher is created and no accounting balance is changed.
     *
     * receivedAtMillis should be the SMS received timestamp.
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

        if (isLikelyOtpOrNonTransaction(text)) {
            return null
        }

        val direction = detectDirection(text) ?: return null

        val amountPaise = extractAmountPaise(text) ?: return null

        if (amountPaise <= 0L) {
            return null
        }

        val transactionDate = extractDateMillis(text)
            ?: receivedAtMillis

        val reference = referenceRegex.find(text)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        val accountLast4 = accountRegex.find(text)
            ?.groupValues
            ?.getOrNull(1)

        val merchant = extractMerchant(text)

        val bankName = detectBankName(
            text = text,
            senderAddress = senderAddress
        )

        val confidence = calculateConfidence(
            text = text,
            direction = direction,
            reference = reference,
            merchant = merchant,
            accountLast4 = accountLast4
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
            narration = merchant ?: "SMS transaction - $direction",
            sourceFingerprint = fingerprint,
            confidenceScore = confidence
        )
    }

    private fun detectDirection(message: String): String? {
        val lower = message.lowercase(Locale.ROOT)

        val hasDebit = debitKeywords.any { keyword ->
            Regex("""\b${Regex.escape(keyword)}\b""")
                .containsMatchIn(lower)
        }

        val hasCredit = creditKeywords.any { keyword ->
            Regex("""\b${Regex.escape(keyword)}\b""")
                .containsMatchIn(lower)
        }

        if (hasDebit == hasCredit) {
            return null
        }

        return if (hasDebit) "DEBIT" else "CREDIT"
    }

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

    private fun extractDateMillis(message: String): Long? {
        val rawDate = dateRegex.find(message)
            ?.value
            ?: return null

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
        direction: String,
        reference: String?,
        merchant: String?,
        accountLast4: String?
    ): Int {
        var score = 45

        if (direction == "DEBIT" || direction == "CREDIT") {
            score += 15
        }

        if (reference != null) {
            score += 20
        }

        if (merchant != null) {
            score += 10
        }

        if (accountLast4 != null) {
            score += 10
        }

        if (text.contains("UPI", ignoreCase = true)) {
            score += 5
        }

        return score.coerceIn(0, 100)
    }

    private fun isLikelyOtpOrNonTransaction(message: String): Boolean {
        val lower = message.lowercase(Locale.ROOT)

        val blockedKeywords = listOf(
            "otp",
            "one time password",
            "verification code",
            "login code",
            "do not share",
            "never share your otp"
        )

        return blockedKeywords.any { lower.contains(it) }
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
            "${senderAddress.orEmpty()}|$transactionDate|$amountPaise|$direction|${message.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()}"
        }

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(Charsets.UTF_8))

        return digest.joinToString("") { byte ->
            "%02x".format(byte)
        }
    }
}
