package com.acctnaveen.familyaccounting.core.diagnostics

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppCrashDiagnosticsTest {

    @Test
    fun recordsTechnicalEventsAndStackTracesWithoutTransactionContent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppCrashDiagnostics.clear(context)

        AppCrashDiagnostics.recordEvent(context, "Excel picker launch requested")
        AppCrashDiagnostics.record(
            context,
            "Excel picker launch",
            IllegalStateException("ActivityNotFoundException simulation")
        )

        val diagnostics = AppCrashDiagnostics.read(context)
        assertNotNull(diagnostics)
        assertTrue(diagnostics.orEmpty().contains("Excel picker launch requested"))
        assertTrue(diagnostics.orEmpty().contains("ActivityNotFoundException simulation"))
        assertTrue(diagnostics.orEmpty().contains("Source: Excel picker launch"))
        assertTrue(diagnostics.orEmpty().contains("Android:"))
        assertTrue(diagnostics.orEmpty().contains("Device:"))
        assertFalse(diagnostics.orEmpty().contains("Voucher No."))
        assertFalse(diagnostics.orEmpty().contains("Journal line"))

        AppCrashDiagnostics.clear(context)
        assertTrue(AppCrashDiagnostics.read(context) == null)
    }
}
