
package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SmsTransactionParserTest {

    @Test
    fun parsesHdfcDebitSms() {
        val message =
            "Rs. 1,250.50 debited from A/c XX1234 on 15-04-2026 " +
            "to AMAZON. UPI Ref No 123456789012."

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK",
            receivedAtMillis = 1776250000000L
        )

        assertNotNull(result)
        assertEquals(125050L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
        assertEquals("1234", result.accountLast4)
        assertEquals("123456789012", result.transactionReference)
        assertEquals("HDFC Bank", result.bankName)
        assertTrue(result.confidenceScore in 0..100)
        assertEquals(message, result.originalMessage)
    }

    @Test
    fun parsesSbiCreditSms() {
        val message =
            "Your A/c XX9876 is credited with INR 25,000.00 " +
            "on 20-04-2026. Ref No 987654321."

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "SBIBNK"
        )

        assertNotNull(result)
        assertEquals(2500000L, result!!.amountPaise)
        assertEquals("CREDIT", result.direction)
        assertEquals("9876", result.accountLast4)
        assertEquals("State Bank of India", result.bankName)
    }

    @Test
    fun parsesUpiDebitAndParty() {
        val message =
            "INR 500.00 debited from your account " +
            "to RAHUL@OKHDFC UPI Ref No 123456789012."

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK",
            receivedAtMillis = 1776250000000L
        )

        assertNotNull(result)
        assertEquals(50000L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
        assertEquals("123456789012", result.transactionReference)
        assertTrue(
            result.merchantOrParty.orEmpty()
                .contains("RAHUL", ignoreCase = true)
        )
    }

    @Test
    fun parsesIciciCreditSms() {
        val message =
            "INR 10,000 credited to your account on 21-04-2026."

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "ICICIB"
        )

        assertNotNull(result)
        assertEquals(1000000L, result!!.amountPaise)
        assertEquals("CREDIT", result.direction)
        assertEquals("ICICI Bank", result.bankName)
    }

    @Test
    fun parsesAmountWithIndianCommaFormatting() {
        val message =
            "Rs 1,25,000.75 debited from account XX1234."

        val result = SmsTransactionParser.parse(message)

        assertNotNull(result)
        assertEquals(12500075L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
    }

    @Test
    fun parsesDateInTransactionMessage() {
        val message =
            "Rs 100 debited on 05-06-2026 from A/c XX1234."

        val result = SmsTransactionParser.parse(
            message = message,
            receivedAtMillis = 1000L
        )

        assertNotNull(result)

        val expected = LocalDate.of(2026, 6, 5)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        assertEquals(expected, result!!.transactionDate)
    }

    @Test
    fun usesReceivedTimestampWhenMessageHasNoDate() {
        val receivedAt = 1776250000000L

        val result = SmsTransactionParser.parse(
            message = "Rs 500 debited from account XX1234.",
            receivedAtMillis = receivedAt
        )

        assertNotNull(result)
        assertEquals(receivedAt, result!!.transactionDate)
    }

    @Test
    fun rejectsOtpMessages() {
        val messages = listOf(
            "Your OTP is 123456. Do not share it.",
            "Your one time password is 123456.",
            "Your verification code is 123456.",
            "Your login code is 123456."
        )

        messages.forEach { message ->
            assertNull(SmsTransactionParser.parse(message))
        }
    }

    @Test
    fun rejectsMessageWithoutTransactionDirection() {
        val message = "Your account balance is INR 5,000."

        assertNull(SmsTransactionParser.parse(message))
    }

    @Test
    fun rejectsAmbiguousDebitAndCreditMessage() {
        val message =
            "Rs 500 debited and Rs 500 credited."

        assertNull(SmsTransactionParser.parse(message))
    }

    @Test
    fun rejectsMessageWithoutCurrencyAmount() {
        val message = "Rs amount debited from your account."

        assertNull(SmsTransactionParser.parse(message))
    }

    @Test
    fun rejectsZeroAmount() {
        val message = "Rs 0 debited from your account."

        assertNull(SmsTransactionParser.parse(message))
    }

    @Test
    fun rejectsBlankAndOverlongMessages() {
        assertNull(SmsTransactionParser.parse("   "))
        assertNull(SmsTransactionParser.parse("A".repeat(5001)))
    }

    @Test
    fun createsSameFingerprintForSameReferenceAndTransaction() {
        val first = SmsTransactionParser.parse(
            message =
                "Rs 500 debited. UPI Ref No 123456789012.",
            senderAddress = "HDFCBK",
            receivedAtMillis = 1000L
        )

        val second = SmsTransactionParser.parse(
            message =
                "Rs 500 debited. UPI Ref No 123456789012.",
            senderAddress = "HDFCBK",
            receivedAtMillis = 2000L
        )

        assertNotNull(first)
        assertNotNull(second)

        assertEquals(
            first!!.sourceFingerprint,
            second!!.sourceFingerprint
        )
    }

    @Test
    fun fingerprintChangesWhenReferenceChanges() {
        val first = SmsTransactionParser.parse(
            message = "Rs 500 debited. UPI Ref No 123456789012.",
            senderAddress = "HDFCBK"
        )

        val second = SmsTransactionParser.parse(
            message = "Rs 500 debited. UPI Ref No 123456789013.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(first)
        assertNotNull(second)

        assertFalse(
            first!!.sourceFingerprint ==
                second!!.sourceFingerprint
        )
    }

    @Test
    fun confidenceScoreRemainsWithinValidRange() {
        val result = SmsTransactionParser.parse(
            message =
                "Rs 500 debited from A/c XX1234 to AMAZON " +
                "UPI Ref No 123456789012.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertTrue(result!!.confidenceScore in 0..100)
    }

    @Test
    fun preservesOriginalSmsForReview() {
        val message =
            "Rs 250 debited from A/c XX1234 to SHOP."

        val result = SmsTransactionParser.parse(message)

        assertNotNull(result)
        assertEquals(message, result!!.originalMessage)
        assertFalse(result.originalMessage.isBlank())
    }
}
