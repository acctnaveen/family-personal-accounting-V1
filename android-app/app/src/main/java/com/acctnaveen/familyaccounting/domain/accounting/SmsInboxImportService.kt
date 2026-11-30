
package com.acctnaveen.familyaccounting.domain.accounting

import android.Manifest
import android.content.Context
import android.content.ContentResolver
import android.os.Bundle
import android.content.pm.PackageManager
import android.provider.Telephony
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SmsInboxImportSummary(
    val scanned: Int,
    val imported: Int,
    val duplicates: Int,
    val skipped: Int,
    val failed: Int,
    val message: String
)

class SmsInboxImportService {

    companion object {
        // Keep manual imports responsive on devices with large SMS histories.
        const val MAX_MESSAGES_PER_IMPORT = 500
    }

    suspend fun importInbox(
        context: Context,
        onProgress: (Int) -> Unit = {}
    ): SmsInboxImportSummary = withContext(Dispatchers.IO) {

        val appContext = context.applicationContext

        if (
            appContext.checkSelfPermission(
                Manifest.permission.READ_SMS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext SmsInboxImportSummary(
                scanned = 0,
                imported = 0,
                duplicates = 0,
                skipped = 0,
                failed = 0,
                message = "SMS inbox permission is not granted."
            )
        }

        var scanned = 0
        var imported = 0
        var duplicates = 0
        var skipped = 0
        var failed = 0
        var hasMoreMessages = false

        try {
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )

            // Use the API 26+ query-arguments overload so the provider
            // receives a real row limit instead of parsing LIMIT as sort text.
            // This prevents loading a very large SMS history into a cursor.
            val queryArgs = Bundle().apply {
                putString(
                    ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                    "${Telephony.Sms.DATE} DESC"
                )
                putInt(
                    ContentResolver.QUERY_ARG_LIMIT,
                    MAX_MESSAGES_PER_IMPORT + 1
                )
            }

            val cursor = appContext.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                queryArgs,
                null
            )

            if (cursor == null) {
                return@withContext SmsInboxImportSummary(
                    scanned = 0,
                    imported = 0,
                    duplicates = 0,
                    skipped = 0,
                    failed = 1,
                    message = "Unable to read SMS inbox on this device."
                )
            }

            cursor.use { smsCursor ->
                val addressIndex =
                    smsCursor.getColumnIndexOrThrow(
                        Telephony.Sms.ADDRESS
                    )

                val bodyIndex =
                    smsCursor.getColumnIndexOrThrow(
                        Telephony.Sms.BODY
                    )

                val dateIndex =
                    smsCursor.getColumnIndexOrThrow(
                        Telephony.Sms.DATE
                    )

                val importService = SmsDraftImportService()

                while (smsCursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()

                    // Read one extra row only to determine whether older
                    // messages remain. Never process more than the batch limit.
                    if (scanned >= MAX_MESSAGES_PER_IMPORT) {
                        hasMoreMessages = true
                        break
                    }

                    scanned++
                    if (scanned == 1 || scanned % 20 == 0) {
                        withContext(Dispatchers.Main.immediate) { onProgress(scanned) }
                    }

                    val senderAddress =
                        smsCursor.getString(addressIndex)

                    val message =
                        smsCursor.getString(bodyIndex).orEmpty()

                    val receivedAtMillis =
                        smsCursor.getLong(dateIndex)

                    if (message.isBlank()) {
                        skipped++
                        continue
                    }

                    try {
                        val result = importService.importSms(
                            context = appContext,
                            message = message,
                            senderAddress = senderAddress,
                            receivedAtMillis = receivedAtMillis
                        )

                        when {
                            result.imported -> imported++
                            result.duplicate -> duplicates++
                            else -> skipped++
                        }

                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        failed++
                    }
                }
            }

            SmsInboxImportSummary(
                scanned = scanned,
                imported = imported,
                duplicates = duplicates,
                skipped = skipped,
                failed = failed,
                message = if (hasMoreMessages) {
                    "Latest $MAX_MESSAGES_PER_IMPORT inbox messages scanned. Run import again for older messages."
                } else {
                    "Inbox scan completed."
                }
            )

        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: SecurityException) {
            SmsInboxImportSummary(
                scanned = scanned,
                imported = imported,
                duplicates = duplicates,
                skipped = skipped,
                failed = failed + 1,
                message = "Android denied access to the SMS inbox."
            )
        } catch (exception: Exception) {
            SmsInboxImportSummary(
                scanned = scanned,
                imported = imported,
                duplicates = duplicates,
                skipped = skipped,
                failed = failed + 1,
                message = exception.message
                    ?: "Unable to import existing SMS messages."
            )
        }
    }
}
