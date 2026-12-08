
package com.acctnaveen.familyaccounting.platform.android.sms

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(
        context: Context,
        intent: Intent
    ) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            return
        }

        val applicationContext = context.applicationContext

        // Verify Android permission before processing any SMS.
        if (
            applicationContext.checkSelfPermission(
                Manifest.permission.RECEIVE_SMS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(
                "SmsReceiver",
                "SMS permission is not granted. Message ignored."
            )
            return
        }

        // Respect the user's explicit SMS import preference.
        val preferences = applicationContext.getSharedPreferences(
            "sms_import_settings",
            Context.MODE_PRIVATE
        )

        val importEnabled = preferences.getBoolean("sms_import_enabled", false)
        val disclosureAccepted = preferences.getBoolean("sms_import_disclosure_accepted", false)

        if (!importEnabled || !disclosureAccepted) {
            Log.d(
                "SmsReceiver",
                "SMS import is disabled or SMS disclosure consent is missing. Message ignored."
            )
            return
        }

        try {
            val smsMessages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            if (smsMessages.isNullOrEmpty()) return

            // Reassemble all segments from this broadcast before scheduling.
            val firstMessage = smsMessages.first()
            val senderAddress = firstMessage.originatingAddress.orEmpty()
            val receivedAtMillis = firstMessage.timestampMillis
            val messageBody = smsMessages.joinToString(separator = "") {
                it.messageBody.orEmpty()
            }.trim()
            if (messageBody.isBlank() || messageBody.length > 5000) return

            val input = Data.Builder()
                .putString(SmsImportWorker.KEY_MESSAGE, messageBody)
                .putString(SmsImportWorker.KEY_SENDER, senderAddress)
                .putLong(SmsImportWorker.KEY_RECEIVED_AT, receivedAtMillis)
                .build()
            val request = OneTimeWorkRequestBuilder<SmsImportWorker>()
                .setInputData(input)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .build()

            WorkManager.getInstance(applicationContext).enqueue(request)
        } catch (exception: Exception) {
            Log.e("SmsReceiver", "Unable to schedule incoming SMS import", exception)
        }
    }
}
