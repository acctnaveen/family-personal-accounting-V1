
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
        private const val PREFS_NAME = "sms_import_settings"
        private const val KEY_OLDEST_SCANNED_DATE = "sms_inbox_oldest_scanned_date"
        private const val KEY_OLDEST_SCANNED_ID = "sms_inbox_oldest_scanned_id"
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
            val preferences = appContext.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val pageDate = preferences.getLong(KEY_OLDEST_SCANNED_DATE, -1L)
            val pageId = preferences.getLong(KEY_OLDEST_SCANNED_ID, -1L)

            val queryArgs = Bundle().apply {
                putString(
                    ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                    "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC"
                )
                putInt(
                    ContentResolver.QUERY_ARG_LIMIT,
                    MAX_MESSAGES_PER_IMPORT + 1
                )
                if (pageDate >= 0L && pageId >= 0L) {
                    putString(
                        ContentResolver.QUERY_ARG_SQL_SELECTION,
                        "(${Telephony.Sms.DATE} < ?) OR " +
                            "(${Telephony.Sms.DATE} = ? AND ${Telephony.Sms._ID} < ?)"
                    )
                    putStringArray(
                        ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                        arrayOf(pageDate.toString(), pageDate.toString(), pageId.toString())
                    )
                }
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

            var lastScannedDate = -1L
            var lastScannedId = -1L

            cursor.use { smsCursor ->
                val idIndex = smsCursor.getColumnIndexOrThrow(Telephony.Sms._ID)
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
                    lastScannedDate = smsCursor.getLong(dateIndex)
                    lastScannedId = smsCursor.getLong(idIndex)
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
                            result.failed -> failed++
                            else -> skipped++
                        }

                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        failed++
                    }
                }
            }

            if (failed > 0) {
                // Do not move the paging cursor past a message that could not
                // be saved. Retrying the same page is safe because successful
                // drafts are fingerprint-deduplicated.
            } else if (hasMoreMessages && lastScannedDate >= 0L && lastScannedId >= 0L) {
                // Commit the cursor only after the full page finishes without
                // storage failures. An interrupted or failed page is retried.
                preferences.edit()
                    .putLong(KEY_OLDEST_SCANNED_DATE, lastScannedDate)
                    .putLong(KEY_OLDEST_SCANNED_ID, lastScannedId)
                    .apply()
            } else {
                // Reached the end. The next manual import starts with the newest SMS again.
                preferences.edit()
                    .remove(KEY_OLDEST_SCANNED_DATE)
                    .remove(KEY_OLDEST_SCANNED_ID)
                    .apply()
            }

            SmsInboxImportSummary(
                scanned = scanned,
                imported = imported,
                duplicates = duplicates,
                skipped = skipped,
                failed = failed,
                message = when {
                    failed > 0 -> "Some messages could not be saved. Import again to retry this page; already imported messages will be detected as duplicates."
                    hasMoreMessages -> "Scanned this page of $MAX_MESSAGES_PER_IMPORT messages. Import again to continue with older messages."
                    else -> "Inbox scan completed."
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
