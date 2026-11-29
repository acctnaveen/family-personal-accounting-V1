
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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

        val pendingResult = goAsync()
        val applicationContext = context.applicationContext

        CoroutineScope(
            SupervisorJob() + Dispatchers.IO
        ).launch {
            try {
                val smsMessages =
                    Telephony.Sms.Intents.getMessagesFromIntent(intent)

                if (smsMessages.isNullOrEmpty()) {
                    return@launch
                }

                // Preserve the original order of multipart SMS segments.
                val groupedMessages = smsMessages.groupBy {
                    Pair(
                        it.originatingAddress.orEmpty(),
                        it.timestampMillis
                    )
                }

                val importService = SmsDraftImportService()

                groupedMessages.forEach { (key, parts) ->

                    val senderAddress = key.first
                    val receivedAtMillis = key.second

                    val messageBody = parts
                        .joinToString(separator = "") {
                            it.messageBody.orEmpty()
                        }
                        .trim()

                    if (messageBody.isBlank()) {
                        return@forEach
                    }

                    importService.importSms(
                        context = applicationContext,
                        message = messageBody,
                        senderAddress = senderAddress,
                        receivedAtMillis = receivedAtMillis
                    )
                }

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
