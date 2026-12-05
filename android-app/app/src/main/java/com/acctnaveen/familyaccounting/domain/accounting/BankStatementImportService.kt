package com.acctnaveen.familyaccounting.domain.accounting

import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import java.security.MessageDigest
import java.util.UUID

data class BankStatementImportResult(
    val batchId: String,
    val importedCount: Int,
    val possibleDuplicateCount: Int
)

class BankStatementImportService {

    suspend fun importPreview(
        database: AppDatabase,
        fileName: String,
        bankLedgerId: String,
        preview: BankStatementPreview
    ): BankStatementImportResult {
        require(fileName.isNotBlank()) { "Statement file name is missing." }
        require(bankLedgerId.isNotBlank()) { "Select a bank ledger before importing." }
        require(preview.rows.isNotEmpty()) { "There are no statement rows to import." }
        require(preview.invalidRows == 0) { "Correct all invalid rows before importing." }

        val rows = preview.rows
        val fingerprints = rows.map { row -> fingerprint(row, bankLedgerId) }
        val batchId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        return database.withTransaction {
            val dao = database.bankStatementTransactionDao()
            val existing = fingerprints.distinct().chunked(500)
                .flatMap { chunk -> dao.getExistingFingerprints(chunk) }
                .toHashSet()
            val seenInThisFile = HashSet<String>()
            val entities = rows.mapIndexed { index, row ->
                val fingerprint = fingerprints[index]
                val duplicate = fingerprint in existing || !seenInThisFile.add(fingerprint)
                BankStatementTransactionEntity(
                    statementRowId = UUID.randomUUID().toString(),
                    importBatchId = batchId,
                    sourceFileName = fileName,
                    bankLedgerId = bankLedgerId,
                    transactionDate = requireNotNull(row.transactionDate),
                    narration = row.narration,
                    direction = requireNotNull(row.direction).name,
                    amountPaise = requireNotNull(row.amountPaise),
                    transactionReference = row.reference,
                    balancePaise = row.balancePaise,
                    sourceRowNumber = row.sourceRowNumber,
                    sourceFingerprint = fingerprint,
                    status = if (duplicate) "POSSIBLE_DUPLICATE" else "IMPORTED",
                    createdAt = now
                )
            }
            dao.insertAll(entities)
            BankStatementImportResult(
                batchId = batchId,
                importedCount = entities.size,
                possibleDuplicateCount = entities.count { it.status == "POSSIBLE_DUPLICATE" }
            )
        }
    }

    private fun fingerprint(row: BankStatementPreviewRow, bankLedgerId: String): String {
        // Identical transactions in two different bank accounts are not duplicates.
        val normalized = listOf(
            bankLedgerId.trim(),
            row.transactionDate.toString(),
            row.narration.trim().lowercase(),
            row.direction?.name.orEmpty(),
            row.amountPaise.toString(),
            row.reference.orEmpty().trim().uppercase()
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
