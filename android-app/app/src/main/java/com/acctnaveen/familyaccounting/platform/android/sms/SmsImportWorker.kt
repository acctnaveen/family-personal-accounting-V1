package com.acctnaveen.familyaccounting.platform.android.sms

import com.acctnaveen.familyaccounting.domain.accounting.SmsDraftImportService

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Durable worker for imported SMS evidence. A retry is safe because draft
 * creation is fingerprint-deduplicated in the Room transaction.
 */
class SmsImportWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val message = inputData.getString(KEY_MESSAGE)
            ?: return Result.failure()
        if (message.isBlank() || message.length > 5000) return Result.success()

        val senderAddress = inputData.getString(KEY_SENDER)
        val receivedAtMillis = inputData.getLong(KEY_RECEIVED_AT, System.currentTimeMillis())

        return try {
            val result = SmsDraftImportService().importSms(
                context = applicationContext,
                message = message,
                senderAddress = senderAddress,
                receivedAtMillis = receivedAtMillis
            )
            if (result.failed) Result.retry() else Result.success()
        } catch (exception: kotlinx.coroutines.CancellationException) {
            throw exception
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_MESSAGE = "sms_message"
        const val KEY_SENDER = "sms_sender"
        const val KEY_RECEIVED_AT = "sms_received_at"
    }
}
