
package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class SmsTransactionParserTest {

    @Test
    fun retainsFutureScheduledDebitNotificationAsReminder() {
        val result = SmsTransactionParser.parse(
            "Your account will be debited Rs. 499 on 01-12-2026 for scheduled payment.",
            "HDFCBK"
        )
        assertNotNull(result)
        assertEquals("REMINDER", result!!.direction)
        assertEquals(SmsEventKind.UPCOMING_REMINDER, SmsFinancialEventClassifier.classify(result.originalMessage).eventKind)
    }

    @Test
    fun ignoresPromotionalCashbackMessage() {
        val result = SmsTransactionParser.parse(
            "Special offer: Get cashback up to Rs. 500 when you shop today.",
            "HDFCBK"
        )
        assertNull(result)
    }

    @Test
    fun parsesBalanceOnlySmsWithoutTreatingItAsVoucherTransaction() {
        val message = "Your A/c XX2708 available balance is INR 1,234.56."

        val transaction = SmsTransactionParser.parse(
            message = message,
            senderAddress = "VM-PNBSMS-S"
        )
        val balance = SmsTransactionParser.parseBalanceAlert(
            message = message,
            senderAddress = "VM-PNBSMS-S"
        )

        assertNull(transaction)
        assertNotNull(balance)
        assertEquals("Punjab National Bank", balance!!.bankName)
        assertEquals("2708", balance.accountLast4)
        assertEquals(123456L, balance.balancePaise)
    }

    @Test
    fun doesNotTreatOtpOrPromotionalMessageAsBalanceAlert() {
        assertNull(
            SmsTransactionParser.parseBalanceAlert(
                "Your OTP is 123456. Do not share it.",
                "HDFCBK"
            )
        )
        assertNull(
            SmsTransactionParser.parseBalanceAlert(
                "Special offer: Rs 500 cashback when you shop today.",
                "HDFCBK"
            )
        )
    }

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
    fun detectsPnbFromPrefixedSmsSenderWhenBankNameIsNotInMessage() {
        val result = SmsTransactionParser.parse(
            message = "Rs 15.00 debited from A/c XX1234 to BISENDRE SINGH on 30-11-2026.",
            senderAddress = "VM-PNBSMS-S"
        )

        assertNotNull(result)
        assertEquals("Punjab National Bank", result!!.bankName)
        assertEquals("1234", result.accountLast4)
        assertEquals("DEBIT", result.direction)
        assertEquals(1500L, result.amountPaise)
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
    fun classifiesRefundSeparatelyFromOrdinaryIncome() {
        val result = SmsTransactionParser.parse(
            message = "INR 500.00 refunded to your account on 29-11-2026.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertEquals("REFUND", result!!.direction)
        assertEquals(50000L, result.amountPaise)
    }

    @Test
    fun classifiesReversalSeparatelyFromOrdinaryIncomeOrExpense() {
        val result = SmsTransactionParser.parse(
            message = "Rs 750 debited transaction reversed on 29-11-2026.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertEquals("REVERSAL", result!!.direction)
        assertEquals(75000L, result.amountPaise)
    }

    @Test
    fun classifiesExplicitOwnAccountTransferSeparately() {
        val result = SmsTransactionParser.parse(
            message = "INR 2,000 transferred between your own accounts on 29-11-2026.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertEquals("TRANSFER", result!!.direction)
        assertEquals(200000L, result.amountPaise)
    }

    @Test
    fun keepsActualDebitDirectionForOwnAccountTransferSms() {
        val result = SmsTransactionParser.parse(
            message = "INR 2,000 debited from A/c XX1111 for transfer between your own accounts on 29-11-2026.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertEquals("DEBIT", result!!.direction)
    }

    @Test
    fun keepsActualCreditDirectionForOwnAccountTransferSms() {
        val result = SmsTransactionParser.parse(
            message = "INR 2,000 credited to A/c XX2222 from transfer between your own accounts on 29-11-2026.",
            senderAddress = "PNBSMS"
        )

        assertNotNull(result)
        assertEquals("CREDIT", result!!.direction)
    }

    @Test
    fun availableCreditAndCreditLimitDoNotMakeDebitSmsAmbiguous() {
        val result = SmsTransactionParser.parse(
            message = "Your available credit limit is Rs. 10,000. Rs. 500 debited from A/c XX1234 on 15-04-2026.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertEquals("DEBIT", result!!.direction)
        assertEquals(50_000L, result.amountPaise)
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

        val expected = expectedDateTime(
            2026, 6, 5, 0, 0, 0
        )

        assertEquals(expected, result!!.transactionDate)
    }

    @Test
    fun parsesCompletedUpiMandateDebitAndPreservesPmTransactionTime() {
        val message =
            "UPI mandate for SONAM has been debited Rs 1,250.00 from A/c XX1234 on 05-12-2026 at 09:45 PM."

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertEquals("DEBIT", result!!.direction)
        assertEquals(125000L, result.amountPaise)
        assertEquals(
            expectedDateTime(2026, 12, 5, 21, 45, 0),
            result.transactionDate
        )
        assertEquals(SmsEventKind.ACTUAL_DEBIT, SmsFinancialEventClassifier.classify(message).eventKind)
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

    // Actual HDFC SMS samples supplied for testing.

    @Test
    fun parsesActualHdfcSmsForAmarjit() {
        val message = """
            Sent Rs.400.00
            From HDFC Bank A/C *0468
            To AMARJIT  AMARJIT
            On 29/11/26
            Ref 785773668795
            Not You?
            Call 18002586161/SMS BLOCK UPI to 7308080808
        """.trimIndent()

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertEquals(40000L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
        assertEquals("0468", result.accountLast4)
        assertEquals("785773668795", result.transactionReference)
        assertEquals("HDFC Bank", result.bankName)
        assertEquals("AMARJIT  AMARJIT", result.merchantOrParty)
        assertEquals(
            expectedDateTime(2026, 11, 29, 0, 0, 0),
            result.transactionDate
        )
        assertEquals(message, result.originalMessage)
    }

    @Test
    fun parsesActualHdfcSmsForShivKumarGupta() {
        val message = """
            Sent Rs.70.00
            From HDFC Bank A/C *0468
            To SHIV KUMAR GUPTA
            On 29/11/26
            Ref 716212097911
            Not You?
            Call 18002586161/SMS BLOCK UPI to 7308080808
        """.trimIndent()

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK"
        )

        assertNotNull(result)
        assertEquals(7000L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
        assertEquals("0468", result.accountLast4)
        assertEquals("716212097911", result.transactionReference)
        assertEquals("HDFC Bank", result.bankName)
        assertEquals("SHIV KUMAR GUPTA", result.merchantOrParty)
    }

    // Actual PNB SMS samples supplied for testing.

    @Test
    fun parsesActualPnbDebitSmsForLalitaSharma() {
        val message =
            "A/c X2708 debited INR 14.00 Dt 29-11-26 16:14:41 " +
                "to Lalita Sharma thru UPI:320262592957." +
                "Bal INR 64.94 Not u?Fwd this SMS to 9264092640 to block UPI.-PNB"

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "PNB"
        )

        assertNotNull(result)
        assertEquals(1400L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
        assertEquals("2708", result.accountLast4)
        assertEquals("320262592957", result.transactionReference)
        assertEquals("Lalita Sharma", result.merchantOrParty)
        assertEquals("UPI", result.paymentRail)
        assertEquals("Punjab National Bank", result.bankName)
        assertEquals(
            expectedDateTime(2026, 11, 29, 16, 14, 41),
            result.transactionDate
        )
    }

    @Test
    fun parsesActualPnbDebitSmsForVijayPal() {
        val message =
            "A/c X2708 debited INR 15.00 Dt 29-11-26 14:09:26 " +
                "to Vijay pal pan s thru UPI:320253884777." +
                "Bal INR 78.94 Not u?Fwd this SMS to 9264092640 to block UPI.-PNB"

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "PNB"
        )

        assertNotNull(result)
        assertEquals(1500L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
        assertEquals("2708", result.accountLast4)
        assertEquals("320253884777", result.transactionReference)
        assertEquals("Vijay pal pan s", result.merchantOrParty)
        assertEquals("UPI", result.paymentRail)
        assertEquals(
            expectedDateTime(2026, 11, 29, 14, 9, 26),
            result.transactionDate
        )
    }

    @Test
    fun parsesActualPnbDebitSmsForRadhaRaman() {
        val message =
            "A/c X2708 debited INR 15.00 Dt 25-11-26 06:52:07 " +
                "to RADHA RAMAN SO thru UPI:319934425227." +
                "Bal INR 438.94 Not u?Fwd this SMS to 9264092640 to block UPI.-PNB"

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "PNB"
        )

        assertNotNull(result)
        assertEquals(1500L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
        assertEquals("2708", result.accountLast4)
        assertEquals("319934425227", result.transactionReference)
        assertEquals("RADHA RAMAN SO", result.merchantOrParty)
        assertEquals("UPI", result.paymentRail)
        assertEquals(
            expectedDateTime(2026, 11, 25, 6, 52, 7),
            result.transactionDate
        )
    }

    @Test
    fun pnbBalanceIsNotMistakenForTransactionAmount() {
        val message =
            "A/c X2708 debited INR 14.00 Dt 29-11-26 16:14:41 " +
                "to Lalita Sharma thru UPI:320262592957.Bal INR 64.94"

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "PNB"
        )

        assertNotNull(result)
        assertEquals(1400L, result!!.amountPaise)
        assertFalse(result.amountPaise == 6494L)
    }

    @Test
    fun parsesPnbStandaloneBalLabelAsBankBalance() {
        val result = SmsTransactionParser.parseBalanceAlert(
            "A/c X2708 debited INR 14.00 Dt 29-11-26 to Lalita Sharma. Bal INR 64.94",
            "PNB"
        )
        assertNotNull(result)
        assertEquals("Punjab National Bank", result!!.bankName)
        assertEquals("2708", result.accountLast4)
        assertEquals(6494L, result.balancePaise)
    }

    @Test
    fun doesNotTreatCreditCardAvailableCreditAsBankDepositBalance() {
        assertNull(
            SmsTransactionParser.parseBalanceAlert(
                "HDFC credit card ending 1234 available balance INR 20,000.00",
                "HDFCBK"
            )
        )
    }

    @Test
    fun mapsDifferentHdfcSenderFormatsToSameCanonicalBankName() {
        val first = SmsTransactionParser.parseBalanceAlert(
            "HDFC Bank A/c XX1234 Avl Bal INR 10,000.00",
            "HDFCBK"
        )
        val second = SmsTransactionParser.parseBalanceAlert(
            "A/c XX1234 Available Balance: Rs. 9,500.00",
            "VM-HDFCBK"
        )
        assertEquals(first?.bankName, second?.bankName)
        assertEquals("HDFC Bank", first?.bankName)
    }

    // Non-transaction SMS messages must never become candidates.

    @Test
    fun retainsKreditBeePaymentDueReminderAsNonPostableEvidence() {
        val message =
            "Dear customer, payment of Rs. 8223 is due by 2026-12-02 " +
                "for your loan with KBNBFC. Pay on time to improve your " +
                "credit score and avoid penalty charges mentioned here " +
                "https://kreditbee.in?p=Q3UIKYVG&p1=4 Pay via KreditBee app, " +
                "ignore if paid. https://krdt.be/KRZBEE/app"

        val result = SmsTransactionParser.parse(message)
        assertNotNull(result)
        assertEquals("REMINDER", result!!.direction)
        assertEquals(SmsEventKind.UPCOMING_REMINDER, SmsFinancialEventClassifier.classify(message).eventKind)
    }

    @Test
    fun retainsKreditBeeEmiReminderAsNonPostableEvidence() {
        val message =
            "Dear customer, this is a friendly reminder of your " +
                "KreditBee EMI of Rs. 8223 due on 2026-12-02. " +
                "Your EMI will be automatically debited from your " +
                "registered bank account. Please ensure sufficient funds."

        val result = SmsTransactionParser.parse(message)
        assertNotNull(result)
        assertEquals("REMINDER", result!!.direction)
        assertEquals(SmsEventKind.UPCOMING_REMINDER, SmsFinancialEventClassifier.classify(message).eventKind)
    }

    @Test
    fun completedAutomaticEmiDebitIsRetainedForReviewAndPrincipalInterestSplit() {
        val message =
            "Your account has been automatically debited with Rs. 8,223 for your EMI payment on 05-12-2026."

        val result = SmsTransactionParser.parse(message, senderAddress = "KBNBFC")

        assertNotNull(result)
        assertEquals("DEBIT", result!!.direction)
        val classification = SmsFinancialEventClassifier.classify(message)
        assertEquals(SmsEventKind.ACTUAL_DEBIT, classification.eventKind)
        assertEquals(SmsFinancialPurpose.EMI_PAYMENT, classification.suggestedPurpose)
        assertTrue(classification.requiresPurposeConfirmation)
        assertFalse(classification.mayCreateVoucher)
    }

    @Test
    fun rejectsAirtelPromotionalAlert() {
        val message =
            "ALERT: Incoming service including OTPs will stop from " +
                "tonight on your Airtel number. To continue services, " +
                "please recharge NOW. https://u.airtel.in/FDP1"

        assertNull(SmsTransactionParser.parse(message))
    }

    @Test
    fun retainsUpcomingCreditCardBillAsNonPostableReminder() {
        val message = "Your HDFC credit card bill of Rs. 18,450 is due on 05-Dec-2026. Please pay the total amount due before the due date."

        val result = SmsTransactionParser.parse(message, senderAddress = "HDFCBK")
        assertNotNull(result)
        assertEquals("REMINDER", result!!.direction)
        assertEquals(SmsEventKind.UPCOMING_REMINDER, SmsFinancialEventClassifier.classify(message).eventKind)
    }

    @Test
    fun retainsUpcomingEmiDueReminderWithDebitWording() {
        val message = "Reminder: Your loan EMI of Rs. 8,223 will be due on 05-Dec-2026 and will be automatically debited from your account."

        val result = SmsTransactionParser.parse(message, senderAddress = "KBNBFC")
        assertNotNull(result)
        assertEquals("REMINDER", result!!.direction)
        assertEquals(SmsEventKind.UPCOMING_REMINDER, SmsFinancialEventClassifier.classify(message).eventKind)
    }

    @Test
    fun rejectsCreditCardStatementMinimumDueAlert() {
        val message = "Your credit card statement is generated. Minimum amount due Rs. 2,500 and total amount due Rs. 12,500."

        assertNull(SmsTransactionParser.parse(message, senderAddress = "HDFCBK"))
    }

    @Test
    fun stillParsesCompletedCreditCardPaymentTransaction() {
        val message = "Payment of Rs. 2,500.00 received for your credit card ending 1234 on 29-11-2026. Ref No 123456789012."

        val result = SmsTransactionParser.parse(message, senderAddress = "HDFCBK")

        assertNotNull(result)
        assertEquals("CREDIT", result!!.direction)
        assertEquals(250000L, result.amountPaise)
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
    fun amountBearingUpcomingEmiIsRetainedAsReminderNotDebit() {
        val result = SmsTransactionParser.parse(
            "Your EMI of Rs 12,000 is due on 05-12-2026 and will be debited."
        )
        assertNotNull(result)
        assertEquals("REMINDER", result!!.direction)
        assertEquals(1_200_000L, result.amountPaise)
        assertEquals(
            SmsEventKind.UPCOMING_REMINDER,
            SmsFinancialEventClassifier.classify(result.originalMessage).eventKind
        )
    }

    @Test
    fun failedPaymentSmsIsRetainedAsNonPostableEvidence() {
        val result = SmsTransactionParser.parse(
            "Your UPI payment of Rs 500 to SHOP@OKHDFC has failed."
        )
        assertNotNull(result)
        assertEquals("FAILED", result!!.direction)
        assertEquals(
            SmsEventKind.FAILED_TRANSACTION,
            SmsFinancialEventClassifier.classify(result.originalMessage).eventKind
        )
    }

    @Test
    fun creditCardBillDebitIsRetainedForLiabilitySettlement() {
        val result = SmsTransactionParser.parse(
            "Rs 5,000 debited from A/c XX1234 towards credit card bill payment."
        )
        assertNotNull(result)
        assertEquals("DEBIT", result!!.direction)
        assertEquals(
            SmsFinancialPurpose.CARD_BILL_SETTLEMENT,
            SmsFinancialEventClassifier.classify(result.originalMessage).suggestedPurpose
        )
    }

    @Test
    fun rejectsMessageWithoutTransactionDirection() {
        val message = "Your account balance is INR 5,000."

        assertNull(SmsTransactionParser.parse(message))
    }

    @Test
    fun rejectsAmbiguousDebitAndCreditMessage() {
        val message = "Rs 500 debited and Rs 500 credited."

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
            message = "Rs 500 debited. UPI Ref No 123456789012.",
            senderAddress = "HDFCBK",
            receivedAtMillis = 1000L
        )

        val second = SmsTransactionParser.parse(
            message = "Rs 500 debited. UPI Ref No 123456789012.",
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
    fun fingerprintIgnoresChangingBalanceAndSecurityFooterWithoutReference() {
        val first = SmsTransactionParser.parse(
            message = "Rs 140 debited on 29-11-2026 to SHOP. Bal INR 500.00 Not You? Call bank.",
            senderAddress = "HDFCBK"
        )

        val repeated = SmsTransactionParser.parse(
            message = "Rs 140 debited on 29-11-2026 to SHOP. Bal INR 360.00 Not You? Call 1800.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(first)
        assertNotNull(repeated)
        assertEquals(first!!.sourceFingerprint, repeated!!.sourceFingerprint)
        assertFalse(first.originalMessage == repeated.originalMessage)
    }

    @Test
    fun fingerprintIgnoresDifferentDeliveryTimesOnSameReceivedDayWithoutReference() {
        val message = "Rs 500 debited from account XX1234 to SHOP."
        val first = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK",
            receivedAtMillis = 1776250000000L
        )
        val redelivered = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK",
            receivedAtMillis = 1776250000000L + 3_600_000L
        )

        assertNotNull(first)
        assertNotNull(redelivered)
        assertEquals(first!!.sourceFingerprint, redelivered!!.sourceFingerprint)
    }

    @Test
    fun fingerprintChangesForIdenticalNoReferenceSmsReceivedOnDifferentDays() {
        val message = "Rs 500 debited from account XX1234 to SHOP."
        val first = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK",
            receivedAtMillis = 1776250000000L
        )
        val nextDay = SmsTransactionParser.parse(
            message = message,
            senderAddress = "HDFCBK",
            receivedAtMillis = 1776250000000L + 86_400_000L
        )

        assertNotNull(first)
        assertNotNull(nextDay)
        assertFalse(first!!.sourceFingerprint == nextDay!!.sourceFingerprint)
    }

    @Test
    fun fingerprintStillChangesWhenMerchantChanges() {
        val first = SmsTransactionParser.parse(
            message = "Rs 140 debited on 29-11-2026 to SHOP A.",
            senderAddress = "HDFCBK"
        )

        val second = SmsTransactionParser.parse(
            message = "Rs 140 debited on 29-11-2026 to SHOP B.",
            senderAddress = "HDFCBK"
        )

        assertNotNull(first)
        assertNotNull(second)
        assertFalse(first!!.sourceFingerprint == second!!.sourceFingerprint)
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
        val message = "Rs 250 debited from A/c XX1234 to SHOP."

        val result = SmsTransactionParser.parse(message)

        assertNotNull(result)
        assertEquals(message, result!!.originalMessage)
        assertFalse(result.originalMessage.isBlank())
    }

    @Test
    fun parsesSbiUpiSmsWithCurrencylessAmountAndCompactDate() {
        val message = "Dear UPI user A/C X4014 debited by 1.00 on date 11Dec26 trf to Bisander Singh Refno 222634377855 If not u? call-1800111109 for other services-18001234-SBI"

        val result = SmsTransactionParser.parse(
            message = message,
            senderAddress = "SBIBNK"
        )

        assertNotNull(result)
        assertEquals(100L, result!!.amountPaise)
        assertEquals("DEBIT", result.direction)
        assertEquals("4014", result.accountLast4)
        assertEquals("222634377855", result.transactionReference)
        assertEquals("Bisander Singh", result.merchantOrParty)
        assertEquals("UPI", result.paymentRail)
        assertEquals("State Bank of India", result.bankName)
        assertEquals(expectedDateTime(2026, 12, 11, 0, 0, 0), result.transactionDate)
        assertEquals(message, result.originalMessage)
    }

    @Test
    fun supportsCurrencylessAmountOnlyWhenTiedToMovementVerb() {
        assertEquals(
            100L,
            SmsAmountExtractor.extractPaise("A/c X4014 debited by 1.00 on 11Dec26")
        )
        assertEquals(
            25_000L,
            SmsAmountExtractor.extractPaise("Your account was credited with 250.00 today")
        )
        assertNull(SmsAmountExtractor.extractPaise("Reference 222634377855 on 11Dec26"))
        assertNull(SmsAmountExtractor.extractPaise("Call 1800111109 for service 18001234"))
    }

    private fun expectedDateTime(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int
    ): Long {
        return LocalDate.of(year, month, day)
            .atTime(LocalTime.of(hour, minute, second))
             .atZone(ZoneId.of("Asia/Kolkata"))
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun extractsTransactionAmountWhenBalanceFooterContainsAnotherRupeeAmount() {
        val result = SmsTransactionParser.parse(
            "A/c X2708 debited INR 14.00 Dt 29-11-26 to Lalita thru UPI. Bal INR 64.94",
            "PNB"
        )
        assertNotNull(result)
        assertEquals(1_400L, result!!.amountPaise)
    }

    @Test
    fun rejectsSmsWithTwoEquallyPlausibleFinancialAmounts() {
        assertNull(
            SmsAmountExtractor.extractPaise(
                "Amounts Rs 500 and Rs 700."
            )
        )
    }

    @Test
    fun ignoresStatementMinimumDueAndTotalDueAmounts() {
        assertNull(
            SmsAmountExtractor.extractPaise(
                "Minimum amount due Rs. 2,500 and total amount due Rs. 12,500."
            )
        )
    }

    @Test
    fun selectsAmountExplicitlyAssociatedWithDebitAmongOtherAmounts() {
        assertEquals(
            25_000L,
            SmsAmountExtractor.extractPaise(
                "Your card limit is Rs 50,000. Amount debited Rs 250.00. Available balance Rs 8,000."
            )
        )
    }

}
