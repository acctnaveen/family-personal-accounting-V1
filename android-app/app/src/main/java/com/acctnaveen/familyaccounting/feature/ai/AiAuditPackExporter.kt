package com.acctnaveen.familyaccounting.feature.ai

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Creates a privacy-first, versioned handover archive. Raw SMS, bank statements,
 * ledger exports and database files are deliberately excluded by default.
 */
object AiAuditPackExporter {
    fun create(
        appVersion: String,
        databaseVersion: Int,
        summary: String,
        messages: List<AiAgentMessage>,
        knownFindings: List<String> = emptyList(),
        technicalDiagnostics: String = ""
    ): ByteArray {
        val generatedAt = Instant.now().toString()
        val safeMessages = messages.takeLast(24).joinToString("\n\n") { message ->
            "### ${message.role}\n${redact(message.content)}"
        }.ifBlank { "No conversation messages included." }
        val safeSummary = redact(summary).ifBlank { "No handover summary available." }
        val findings = knownFindings.map(::redact).joinToString("\n") { "- $it" }
            .ifBlank { "- No automated accounting findings were attached to this export." }
        val manifest = JSONObject()
            .put("format", "family-accounting-ai-audit-pack")
            .put("schemaVersion", 1)
            .put("generatedAt", generatedAt)
            .put("appVersion", appVersion)
            .put("databaseVersion", databaseVersion)
            .put("containsRawSms", false)
            .put("containsDatabase", false)
            .put("sensitiveIdentifiersRedacted", true)
            .put("redactionMode", "best-effort-patterns")
        val output = ByteArrayOutputStream()
        ZipOutputStream(output, StandardCharsets.UTF_8).use { zip ->
            zip.writeEntry("manifest.json", manifest.toString(2))
            zip.writeEntry(
                "README.md",
                """
                # Family Accounting AI Audit Pack

                Generated: $generatedAt

                This is a privacy-first support handover. It contains app/schema metadata,
                a redacted assistant conversation and any explicitly supplied findings.
                It does not contain the Room database, raw SMS, bank statements, full ledgers,
                API credentials, OTPs or passwords. Review the archive before sharing it.
                """.trimIndent()
            )
            zip.writeEntry("conversation/handover-summary.txt", safeSummary)
            zip.writeEntry("conversation/recent-transcript.md", safeMessages)
            zip.writeEntry("audit/known-findings.md", findings)
            zip.writeEntry(
                "diagnostics/technical-crash-log.txt",
                redact(technicalDiagnostics).ifBlank { "No technical crash log was available." }
            )
            zip.writeEntry(
                "audit/coverage.md",
                """
                ## Export coverage

                - App and database version: included
                - Conversation handover: included, with basic identifier redaction
                - Raw SMS / bank statements / full database: excluded
                - Automated database integrity results: attached when the on-device self-audit completed successfully\n                - Financial report parity results: not yet attached
                - CI run logs and physical-device test evidence: not yet attached
                """.trimIndent()
            )
        }
        return output.toByteArray()
    }

    internal fun redact(value: String): String {
        var safe = value
        safe = safe.replace(Regex("""(?i)\b[\w.+-]+@[\w.-]+\b"""), "[REDACTED_UPI_OR_EMAIL]")
        safe = safe.replace(Regex("""(?<!\d)(?:\+91[ -]?)?[6-9]\d{9}(?!\d)"""), "[REDACTED_PHONE]")
        safe = safe.replace(Regex("""(?<!\d)\d{9,18}(?!\d)"""), "[REDACTED_ACCOUNT_OR_REFERENCE]")
        safe = safe.replace(Regex("""(?i)\b(?:otp|pin|password)\s*[:=-]?\s*\d{4,8}\b"""), "[REDACTED_SECRET]")
        return safe
    }

    private fun ZipOutputStream.writeEntry(path: String, content: String) {
        putNextEntry(ZipEntry(path))
        write(content.toByteArray(StandardCharsets.UTF_8))
        closeEntry()
    }
}
