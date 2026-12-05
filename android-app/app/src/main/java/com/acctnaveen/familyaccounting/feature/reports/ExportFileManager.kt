package com.acctnaveen.familyaccounting.feature.reports

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/**
 * Publishes report exports to the user's Downloads/Family Accounting folder.
 * Android 10+ uses the Downloads MediaStore collection; older devices use an
 * app-owned Downloads directory exposed safely through FileProvider.
 */
internal object ExportFileManager {
    const val FOLDER_LABEL = "Downloads/Family Accounting"

    fun createDestination(context: Context, fileName: String, mimeType: String): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/Family Accounting"
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            return context.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                values
            ) ?: throw IllegalStateException("Android could not create the export file in Downloads.")
        }

        val directory = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "Family Accounting"
        )
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Android could not create the export folder.")
        }
        val file = File(directory, fileName)
        if (file.exists() && !file.delete()) {
            throw IllegalStateException("Android could not replace the previous export file.")
        }
        if (!file.createNewFile()) {
            throw IllegalStateException("Android could not create the export file.")
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun publish(context: Context, uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            uri.authority == MediaStore.AUTHORITY
        ) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            context.contentResolver.update(uri, values, null, null)
        }
    }

    fun delete(context: Context, uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    fun open(context: Context, uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun share(context: Context, uri: Uri, mimeType: String, fileName: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            clipData = android.content.ClipData.newUri(
                context.contentResolver,
                fileName,
                uri
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(sendIntent, "Share export file")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
