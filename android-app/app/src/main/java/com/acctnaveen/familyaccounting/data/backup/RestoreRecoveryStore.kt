package com.acctnaveen.familyaccounting.data.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-keystore encrypted snapshot written immediately before a user-requested restore.
 * The recovery file stays in the app's private no-backup directory and is not uploaded.
 */
internal object RestoreRecoveryStore {
    private const val KEY_ALIAS = "family_accounting_restore_recovery_v1"
    private const val FILE_NAME = "pre_restore_recovery.backup"
    private const val TEMP_NAME = "pre_restore_recovery.tmp"
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private val magic = "FAMILY_ACCOUNTING_RECOVERY_V1".toByteArray(Charsets.UTF_8)

    fun exists(context: Context): Boolean = recoveryFile(context).isFile

    fun write(context: Context, plainText: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val nonce = cipher.iv
        require(nonce.size == NONCE_BYTES) { "Unexpected recovery encryption nonce size." }
        val encrypted = cipher.doFinal(plainText)
        val target = recoveryFile(context)
        val temp = File(context.noBackupFilesDir, TEMP_NAME)
        try {
            FileOutputStream(temp).use { stream ->
                stream.write(magic)
                stream.write(nonce)
                stream.write(encrypted)
                stream.fd.sync()
            }
            if (target.exists() && !target.delete()) {
                throw IOException("Unable to replace the previous recovery snapshot.")
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                if (!temp.delete()) temp.deleteOnExit()
            }
        } finally {
            nonce.fill(0)
            encrypted.fill(0)
            if (temp.exists()) temp.delete()
        }
    }

    fun read(context: Context): ByteArray {
        val bytes = recoveryFile(context).readBytes()
        try {
            val minimum = magic.size + NONCE_BYTES + 16
            require(bytes.size >= minimum) { "The recovery snapshot is missing or incomplete." }
            require(bytes.copyOfRange(0, magic.size).contentEquals(magic)) {
                "The recovery snapshot format is not supported."
            }
            val nonce = bytes.copyOfRange(magic.size, magic.size + NONCE_BYTES)
            val encrypted = bytes.copyOfRange(magic.size + NONCE_BYTES, bytes.size)
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, nonce))
                return cipher.doFinal(encrypted)
            } finally {
                nonce.fill(0)
                encrypted.fill(0)
            }
        } finally {
            bytes.fill(0)
        }
    }

    private fun recoveryFile(context: Context) = File(context.noBackupFilesDir, FILE_NAME)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
