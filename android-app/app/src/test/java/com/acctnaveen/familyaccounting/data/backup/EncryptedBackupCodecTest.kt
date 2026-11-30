package com.acctnaveen.familyaccounting.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EncryptedBackupCodecTest {
    @Test fun encryptDecrypt_roundTripsAndUsesRandomSaltAndNonce() {
        val first = EncryptedBackupCodec.encrypt("{\"v\":9,\"records\":[1,2]}", "correct horse battery")
        val second = EncryptedBackupCodec.encrypt("{\"v\":9,\"records\":[1,2]}", "correct horse battery")
        assertTrue(EncryptedBackupCodec.isEncrypted(first))
        assertEquals("{\"v\":9,\"records\":[1,2]}", EncryptedBackupCodec.decrypt(first, "correct horse battery"))
        assertFalse(first.contentEquals(second))
    }

    @Test fun decrypt_rejectsWrongPassphrase() {
        val encrypted = EncryptedBackupCodec.encrypt("private financial data", "correct horse battery")
        val error = assertThrows(IllegalArgumentException::class.java) {
            EncryptedBackupCodec.decrypt(encrypted, "wrong passphrase")
        }
        assertTrue(error.message!!.contains("Incorrect passphrase"))
    }

    @Test fun decrypt_rejectsTampering() {
        val encrypted = EncryptedBackupCodec.encrypt("private financial data", "correct horse battery")
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedBackupCodec.decrypt(encrypted, "correct horse battery")
        }
    }

    @Test fun encrypt_requiresStrongPassphraseLength() {
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedBackupCodec.encrypt("data", "short")
        }
    }
}
