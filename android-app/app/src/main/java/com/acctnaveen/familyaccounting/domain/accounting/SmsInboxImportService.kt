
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
    val message: String,
    val balanceUpdates: Int = 0
)

class SmsInboxImportService {

    suspend fun importInbox(
        context: Context,
        startDateMillis: Long? = null,
        endDateMillis: Long? = null,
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
        var balanceUpdates = 0

        try {
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )

            // Stream the full inbox in newest-first order. The cursor keeps
            // only provider-backed rows; SMS bodies are processed one at a time
            // on Dispatchers.IO, avoiding a large in-memory list or UI-thread work.
            val queryArgs = Bundle().apply {
                putString(
                    ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                    "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC"
                )
                val conditions = mutableListOf<String>()
                val arguments = mutableListOf<String>()
                if (startDateMillis != null) {
                    conditions += "${Telephony.Sms.DATE} >= ?"
                    arguments += startDateMillis.toString()
                }
                if (endDateMillis != null) {
                    conditions += "${Telephony.Sms.DATE} <= ?"
                    arguments += endDateMillis.toString()
                }
                if (conditions.isNotEmpty()) {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, conditions.joinToString(" AND "))
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arguments.toTypedArray())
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

                    scanned++
                    if (scanned == 1 || scanned % 20 == 0) {
                        withContext(Dispatchers.Main.immediate) { onProgress(scanned) }
                    }

                    val sourceInboxMessageId = smsCursor.getLong(idIndex)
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
                            receivedAtMillis = receivedAtMillis,
                            sourceInboxMessageId = sourceInboxMessageId
                        )

                        when {
                            result.imported -> imported++
                            result.duplicate -> duplicates++
                            result.balanceUpdated -> balanceUpdates++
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

            SmsInboxImportSummary(
                scanned = scanned,
                imported = imported,
                duplicates = duplicates,
                skipped = skipped,
                failed = failed,
                message = when {
                    failed > 0 -> "Some messages could not be saved. Run the inbox import again to retry; already imported messages will be detected as duplicates."
                    else -> "Completed: transaction SMS imported for review; non-transaction notifications ignored; $balanceUpdates saved bank balance alert(s) updated. No vouchers were posted."
                },
                balanceUpdates = balanceUpdates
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
