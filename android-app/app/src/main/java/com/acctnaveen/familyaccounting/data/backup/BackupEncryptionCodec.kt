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
 * Password-based authenticated encryption for portable personal-accounting backups.
 *
 * Format: magic header | 16-byte salt | 12-byte GCM nonce | ciphertext + 128-bit tag.
 * PBKDF2-HMAC-SHA256 derives a 256-bit AES key from the user's passphrase.
 */
object BackupEncryptionCodec {
    private val magic = "FAMILY_ACCOUNTING_BACKUP_ENCRYPTED_V1".toByteArray(Charsets.UTF_8)
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BITS = 256
    private const val ITERATIONS = 210_000
    private const val TAG_BITS = 128
    private const val MIN_PASSWORD_LENGTH = 12

    fun isEncrypted(payload: ByteArray): Boolean =
        payload.size >= magic.size && payload.copyOfRange(0, magic.size).contentEquals(magic)

    fun encrypt(plainText: ByteArray, passphrase: CharArray): ByteArray {
        require(passphrase.size >= MIN_PASSWORD_LENGTH) {
            "Backup password must contain at least 12 characters."
        }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            val encrypted = cipher.doFinal(plainText)
            ByteBuffer.allocate(magic.size + salt.size + nonce.size + encrypted.size)
                .put(magic).put(salt).put(nonce).put(encrypted).array()
        } finally {
            key.fill(0)
            passphrase.fill('\u0000')
        }
    }

    fun decrypt(payload: ByteArray, passphrase: CharArray): ByteArray {
        require(isEncrypted(payload)) { "This is not a supported encrypted backup file." }
        require(passphrase.isNotEmpty()) { "Enter the backup password." }
        val minimumSize = magic.size + SALT_BYTES + NONCE_BYTES + 16
        require(payload.size >= minimumSize) { "Encrypted backup file is incomplete or damaged." }
        val buffer = ByteBuffer.wrap(payload)
        buffer.position(magic.size)
        val salt = ByteArray(SALT_BYTES).also(buffer::get)
        val nonce = ByteArray(NONCE_BYTES).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        val key = deriveKey(passphrase, salt)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.doFinal(encrypted)
        } catch (_: AEADBadTagException) {
            throw IllegalArgumentException("Incorrect backup password or damaged backup file.")
        } finally {
            key.fill(0)
            salt.fill(0)
            nonce.fill(0)
            encrypted.fill(0)
            passphrase.fill('\u0000')
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): ByteArray {
        val passwordCopy = passphrase.copyOf()
        val spec = PBEKeySpec(passwordCopy, salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            passwordCopy.fill('\u0000')
        }
    }
}
