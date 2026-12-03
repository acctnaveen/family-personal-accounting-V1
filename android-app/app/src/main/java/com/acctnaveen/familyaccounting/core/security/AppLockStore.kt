package com.acctnaveen.familyaccounting.core.security

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Stores only a salted PBKDF2 hash of the local app PIN.
 * This is an app-access gate, not encryption of the accounting database.
 */
object AppLockStore {
    private const val PREFS = "family_accounting_app_lock"
    private const val SALT_KEY = "pin_salt"
    private const val HASH_KEY = "pin_hash"
    private const val FAILURES_KEY = "failed_attempts"
    private const val LOCKOUT_KEY = "lockout_until"
    private const val BIOMETRIC_KEY = "biometric_enabled"
    private const val ITERATIONS = 310_000
    private const val KEY_BITS = 256
    private const val MIN_PIN_LENGTH = 6
    private const val MAX_PIN_LENGTH = 12
    private const val MAX_FAILURES = 5
    private const val LOCKOUT_MS = 30_000L

    fun isEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(SALT_KEY, null) != null && prefs.getString(HASH_KEY, null) != null
    }

    fun isBiometricEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return isEnabled(context) && prefs.getBoolean(BIOMETRIC_KEY, false)
    }

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        require(!enabled || isEnabled(context)) {
            "Set an app PIN before enabling biometric unlock."
        }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(BIOMETRIC_KEY, enabled)
            .apply()
    }

    fun setPin(context: Context, pin: CharArray) {
        try {
            require(pin.size in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all(Char::isDigit)) {
                "App PIN must contain 6 to 12 digits."
            }
            val salt = ByteArray(16).also(SecureRandom()::nextBytes)
            val hash = derive(pin, salt)
            try {
                context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(SALT_KEY, Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString(HASH_KEY, Base64.encodeToString(hash, Base64.NO_WRAP))
                    .putInt(FAILURES_KEY, 0)
                    .putLong(LOCKOUT_KEY, 0L)
                    .apply()
            } finally {
                salt.fill(0)
                hash.fill(0)
            }
        } finally {
            pin.fill('\u0000')
        }
    }

    fun verifyPin(context: Context, pin: CharArray): Boolean {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val saltEncoded = prefs.getString(SALT_KEY, null) ?: return false
            val hashEncoded = prefs.getString(HASH_KEY, null) ?: return false
            val now = System.currentTimeMillis()
            if (now < prefs.getLong(LOCKOUT_KEY, 0L)) return false
            val salt = Base64.decode(saltEncoded, Base64.NO_WRAP)
            val expected = Base64.decode(hashEncoded, Base64.NO_WRAP)
            val actual = derive(pin, salt)
            val matches = try {
                MessageDigest.isEqual(expected, actual)
            } finally {
                salt.fill(0)
                expected.fill(0)
                actual.fill(0)
            }
            if (matches) {
                prefs.edit().putInt(FAILURES_KEY, 0).putLong(LOCKOUT_KEY, 0L).apply()
            } else {
                val failures = prefs.getInt(FAILURES_KEY, 0) + 1
                if (failures >= MAX_FAILURES) {
                    prefs.edit().putInt(FAILURES_KEY, 0).putLong(LOCKOUT_KEY, now + LOCKOUT_MS).apply()
                } else {
                    prefs.edit().putInt(FAILURES_KEY, failures).apply()
                }
            }
            return matches
        } finally {
            pin.fill('\u0000')
        }
    }

    fun disablePin(context: Context, currentPin: CharArray): Boolean {
        if (!verifyPin(context, currentPin)) return false
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().clear().apply()
        return true
    }

    fun lockoutRemainingMillis(context: Context): Long {
        val until = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(LOCKOUT_KEY, 0L)
        return (until - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    private fun derive(pin: CharArray, salt: ByteArray): ByteArray {
        val copy = pin.copyOf()
        val spec = PBEKeySpec(copy, salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            copy.fill('\u0000')
        }
    }
}
