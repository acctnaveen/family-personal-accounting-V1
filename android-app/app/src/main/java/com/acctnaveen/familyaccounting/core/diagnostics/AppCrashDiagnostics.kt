package com.acctnaveen.familyaccounting.core.diagnostics

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Stores only technical crash/export-launch diagnostics in app-private storage.
 * No ledger, voucher, SMS, account or transaction values are recorded.
 */
object AppCrashDiagnostics {
    private const val FILE_NAME = "last_app_diagnostics.txt"
    private val lock = Any()

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            record(appContext, "UNCAUGHT_EXCEPTION on ${thread.name}", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun recordEvent(context: Context, event: String) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        val details = buildString {
            appendLine("Time: $timestamp")
            appendLine("Event: $event")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine()
        }
        synchronized(lock) {
            runCatching {
                val file = File(context.applicationContext.filesDir, FILE_NAME)
                file.appendText(details)
                if (file.length() > 64 * 1024) {
                    file.writeText(file.readText().takeLast(48 * 1024))
                }
            }
        }
    }

    fun record(context: Context, source: String, throwable: Throwable) {
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        val details = buildString {
            appendLine("Time: $timestamp")
            appendLine("Source: $source")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("App version: ${runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "unknown"}")
            appendLine(writer.toString())
            appendLine()
        }
        synchronized(lock) {
            runCatching {
                val file = File(context.applicationContext.filesDir, FILE_NAME)
                file.appendText(details)
                // Keep diagnostics bounded; retain only the most recent 64 KB.
                if (file.length() > 64 * 1024) {
                    val tail = file.readText().takeLast(48 * 1024)
                    file.writeText(tail)
                }
            }
        }
    }

    fun read(context: Context): String? = synchronized(lock) {
        runCatching {
            File(context.applicationContext.filesDir, FILE_NAME)
                .takeIf { it.exists() && it.length() > 0L }
                ?.readText()
        }.getOrNull()
    }

    fun clear(context: Context) {
        synchronized(lock) {
            runCatching { File(context.applicationContext.filesDir, FILE_NAME).delete() }
        }
    }
}
