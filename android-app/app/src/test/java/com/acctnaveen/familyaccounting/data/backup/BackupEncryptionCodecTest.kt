package com.acctnaveen.familyaccounting.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupEncryptionCodecTest {
    @Test
    fun encryptedBackup_roundTrips() {
        val original = """{"backupFormatVersion":1,"ledgers":[]}""".toByteArray()
        val encrypted = BackupEncryptionCodec.encrypt(original, "a-strong-backup-password".toCharArray())

        assertTrue(BackupEncryptionCodec.isEncrypted(encrypted))
        assertFalse(encrypted.contentEquals(original))
        assertArrayEquals(original, BackupEncryptionCodec.decrypt(encrypted, "a-strong-backup-password".toCharArray()))
    }

    @Test
    fun wrongPassword_isRejected() {
        val encrypted = BackupEncryptionCodec.encrypt("private finance".toByteArray(), "correct-horse-battery".toCharArray())
        assertThrows(IllegalArgumentException::class.java) {
            BackupEncryptionCodec.decrypt(encrypted, "incorrect-password".toCharArray())
        }
    }

    @Test
    fun tamperedCiphertext_isRejected() {
        val encrypted = BackupEncryptionCodec.encrypt("private finance".toByteArray(), "correct-horse-battery".toCharArray())
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 0x01).toByte()
        assertThrows(IllegalArgumentException::class.java) {
            BackupEncryptionCodec.decrypt(encrypted, "correct-horse-battery".toCharArray())
        }
    }

    @Test
    fun weakPassword_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupEncryptionCodec.encrypt("data".toByteArray(), "short".toCharArray())
        }
    }

    @Test
    fun plainLegacyJson_isRecognisedAsUnencrypted() {
        assertFalse(BackupEncryptionCodec.isEncrypted("""{"backupFormatVersion":1}""".toByteArray()))
    }
}
