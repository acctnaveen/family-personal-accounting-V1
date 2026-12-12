package com.acctnaveen.familyaccounting.feature.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class AiAuditPackExporterTest {
    @Test fun exportContainsVersionedPrivacyManifestAndNoRawSensitiveIdentifiers() {
        val bytes = AiAuditPackExporter.create(
            appVersion = "1.0.123",
            databaseVersion = 30,
            summary = "Discussed bank account 123456789012 and user@upi",
            messages = listOf(AiAgentMessage("user", "Call 9876543210 about this payment"))
        )
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        assertTrue(entries.containsKey("manifest.json"))
        assertTrue(entries.containsKey("audit/coverage.md"))
        assertTrue(entries["manifest.json"]!!.contains("\"schemaVersion\": 1"))
        val exportedText = entries.values.joinToString("\n")
        assertFalse(exportedText.contains("123456789012"))
        assertFalse(exportedText.contains("9876543210"))
        assertFalse(exportedText.contains("user@upi"))
        assertTrue(exportedText.contains("[REDACTED_"))
    }
}
