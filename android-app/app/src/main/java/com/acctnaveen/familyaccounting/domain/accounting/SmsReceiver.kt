
package com.acctnaveen.familyaccounting.domain.accounting

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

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

        val pendingResult = goAsync()

        CoroutineScope(
            SupervisorJob() + Dispatchers.IO
        ).launch {

            try {
                val smsMessages =
                    Telephony.Sms.Intents.getMessagesFromIntent(intent)

                if (smsMessages.isNullOrEmpty()) {
                    return@launch
                }

                // All segments in this SMS broadcast belong to one
                // incoming message. Preserve their original order.
                val firstMessage = smsMessages.first()

                val senderAddress =
                    firstMessage.originatingAddress.orEmpty()

                val receivedAtMillis =
                    firstMessage.timestampMillis

                val messageBody = smsMessages.joinToString(
                    separator = ""
                ) { sms ->
                    sms.messageBody.orEmpty()
                }.trim()

                if (messageBody.isBlank()) {
                    return@launch
                }

                val importService = SmsDraftImportService()

                val result = importService.importSms(
                    context = applicationContext,
                    message = messageBody,
                    senderAddress = senderAddress,
                    receivedAtMillis = receivedAtMillis
                )

                Log.d(
                    "SmsReceiver",
                    "SMS import result: ${result.message}"
                )

            } catch (exception: Exception) {
                Log.e(
                    "SmsReceiver",
                    "Unable to process incoming SMS",
                    exception
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
