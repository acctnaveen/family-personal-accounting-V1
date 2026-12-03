package com.acctnaveen.familyaccounting.core.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLockStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("family_accounting_app_lock", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun pinIsHashedAndCanBeVerified() {
        AppLockStore.setPin(context, "482916".toCharArray())
        assertTrue(AppLockStore.isEnabled(context))
        assertTrue(AppLockStore.verifyPin(context, "482916".toCharArray()))
        assertFalse(AppLockStore.verifyPin(context, "111111".toCharArray()))
    }

    @Test
    fun pinCanBeDisabledOnlyWithCorrectPin() {
        AppLockStore.setPin(context, "482916".toCharArray())
        assertFalse(AppLockStore.disablePin(context, "000000".toCharArray()))
        assertTrue(AppLockStore.disablePin(context, "482916".toCharArray()))
        assertFalse(AppLockStore.isEnabled(context))
    }

    @Test
    fun biometricUnlockCannotBeEnabledWithoutAppPin() {
        assertThrows(IllegalArgumentException::class.java) {
            AppLockStore.setBiometricEnabled(context, true)
        }
        assertFalse(AppLockStore.isBiometricEnabled(context))
    }

    @Test
    fun disablingAppPinAlsoDisablesBiometricUnlock() {
        AppLockStore.setPin(context, "482916".toCharArray())
        AppLockStore.setBiometricEnabled(context, true)

        assertTrue(AppLockStore.isBiometricEnabled(context))
        assertTrue(AppLockStore.disablePin(context, "482916".toCharArray()))
        assertFalse(AppLockStore.isBiometricEnabled(context))
    }

    @Test
    fun weakPinIsRejected() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            AppLockStore.setPin(context, "123".toCharArray())
        }
    }
}
