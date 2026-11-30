package com.acctnaveen.familyaccounting.data.backup

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based authenticated encryption for portable backup files.
 * Each file gets a fresh random salt and GCM nonce.
 */
object EncryptedBackupCodec {
    private val magic = "FPAE1".toByteArray(Charsets.US_ASCII)
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BITS = 256
    private const val ITERATIONS = 210_000

    fun isEncrypted(payload: ByteArray): Boolean =
        payload.size >= magic.size &&
            payload.copyOfRange(0, magic.size).contentEquals(magic)

    fun encrypt(plainText: String, passphrase: String): ByteArray {
        require(passphrase.length >= 8) { "Backup passphrase must contain at least 8 characters." }
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(128, nonce))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return ByteBuffer.allocate(magic.size + salt.size + nonce.size + encrypted.size)
            .put(magic).put(salt).put(nonce).put(encrypted).array()
    }

    fun decrypt(payload: ByteArray, passphrase: String): String {
        require(passphrase.length >= 8) { "Enter the backup passphrase (at least 8 characters)." }
        require(isEncrypted(payload)) { "This is not an encrypted Family Accounting backup." }
        require(payload.size > magic.size + SALT_BYTES + NONCE_BYTES + 16) {
            "Encrypted backup is incomplete or damaged."
        }
        val buffer = ByteBuffer.wrap(payload)
        val header = ByteArray(magic.size).also(buffer::get)
        require(header.contentEquals(magic)) { "Unsupported encrypted backup format." }
        val salt = ByteArray(SALT_BYTES).also(buffer::get)
        val nonce = ByteArray(NONCE_BYTES).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(passphrase, salt), GCMParameterSpec(128, nonce))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: AEADBadTagException) {
            throw IllegalArgumentException("Incorrect passphrase or backup file integrity check failed.")
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            SecretKeySpec(key, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
