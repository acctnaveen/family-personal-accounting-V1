package com.acctnaveen.familyaccounting.data.repository

import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.domain.accounting.FinancialEventAuditEngine
import com.acctnaveen.familyaccounting.domain.accounting.FinancialEventAuditReport
import com.acctnaveen.familyaccounting.domain.accounting.FinancialEventEvidence
import com.acctnaveen.familyaccounting.domain.accounting.FinancialEventGraphBuilder
import com.acctnaveen.familyaccounting.domain.accounting.FinancialEvidenceSource
import com.acctnaveen.familyaccounting.domain.accounting.FinancialMoneyDirection
import kotlinx.coroutines.flow.first
import java.util.Locale

/**
 * Creates a consistent, read-only event graph from the app's existing durable
 * evidence tables. Posted GL remains authoritative; this repository does not
 * alter source rows, match statuses or accounting entries.
 */
class FinancialEventGraphRepository {
    suspend fun audit(database: AppDatabase): FinancialEventAuditReport =
        database.withTransaction {
            val drafts = database.draftTransactionDao().getAll().first()
            val statementRows = database.bankStatementTransactionDao().getAllSnapshot()
            val vouchers = database.voucherDao().getAll()
            val entries = database.journalEntryDao().getAll()
            val lines = database.journalLineDao().getAll()
            val bankAccounts = database.bankAccountDao().getAllForLookup()
            val bankAccountLedgerByKey = bankAccounts
                .filter { !it.ledgerId.isNullOrBlank() }
                .associate { account ->
                    normalizeAccount(account.bankName) + account.accountLast4.filter(Char::isDigit) to account.ledgerId!!
                }
            val entryById = entries.associateBy { it.entryId }
            val evidence = mutableListOf<FinancialEventEvidence>()

            drafts.forEach { draft ->
                if (!isPotentialMovement(draft)) return@forEach
                val direction = direction(draft.direction) ?: return@forEach
                val accountKey = bankAccountLedgerByKey[
                    normalizeAccount(draft.bankName.orEmpty()) + draft.accountLast4.orEmpty().filter(Char::isDigit)
                ]
                evidence += FinancialEventEvidence(
                    evidenceId = "DRAFT:${draft.draftId}",
                    source = when (draft.sourceType.uppercase(Locale.ROOT)) {
                        "SMS" -> if (isUpiEvidence(draft)) FinancialEvidenceSource.UPI_SMS else FinancialEvidenceSource.BANK_SMS
                        "BANK_STATEMENT" -> FinancialEvidenceSource.BANK_STATEMENT
                        else -> FinancialEvidenceSource.MANUAL_VOUCHER
                    },
                    fingerprint = draft.sourceFingerprint,
                    transactionReference = draft.transactionReference,
                    amountPaise = draft.amountPaise,
                    direction = direction,
                    occurredAt = draft.transactionDate,
                    accountKey = accountKey,
                    postedVoucherId = draft.postedVoucherId?.takeIf { draft.status.equals("POSTED", ignoreCase = true) }
                )
            }

            statementRows.forEach { row ->
                if (row.amountPaise <= 0L) return@forEach
                val direction = direction(row.direction) ?: return@forEach
                val linkedVoucherId = row.matchedJournalEntryId
                    ?.let(entryById::get)?.voucherId
                evidence += FinancialEventEvidence(
                    evidenceId = "STATEMENT:${row.statementRowId}",
                    source = FinancialEvidenceSource.BANK_STATEMENT,
                    fingerprint = row.sourceFingerprint,
                    transactionReference = row.transactionReference,
                    amountPaise = row.amountPaise,
                    direction = direction,
                    occurredAt = row.transactionDate,
                    accountKey = row.bankLedgerId,
                    postedVoucherId = linkedVoucherId
                )
            }

            val bankLedgerIds = bankAccounts.mapNotNull { it.ledgerId }.toSet()
            val linesByEntry = lines.groupBy { it.entryId }
            val entriesByVoucher = entries.groupBy { it.voucherId }
            vouchers.forEach { voucher ->
                val reference = voucher.externalReference?.takeIf { it.isNotBlank() } ?: return@forEach
                val bankMovements = entriesByVoucher[voucher.voucherId].orEmpty()
                    .flatMap { entry -> linesByEntry[entry.entryId].orEmpty() }
                    .filter { it.ledgerId in bankLedgerIds }
                    .map { line -> line.ledgerId to (line.debitAmountPaise - line.creditAmountPaise) }
                    .filter { it.second != 0L }
                // A voucher with multiple bank movements (e.g. a contra) cannot
                // be represented as one directional bank event without choosing
                // an account. Existing draft/statement evidence will still show it.
                if (bankMovements.size != 1) return@forEach
                val (ledgerId, movement) = bankMovements.single()
                evidence += FinancialEventEvidence(
                    evidenceId = "VOUCHER:${voucher.voucherId}",
                    source = FinancialEvidenceSource.POSTED_VOUCHER,
                    fingerprint = null,
                    transactionReference = reference,
                    amountPaise = kotlin.math.abs(movement),
                    direction = if (movement < 0L) FinancialMoneyDirection.DEBIT else FinancialMoneyDirection.CREDIT,
                    occurredAt = voucher.voucherDate,
                    accountKey = ledgerId,
                    postedVoucherId = voucher.voucherId
                )
            }

            val graph = FinancialEventGraphBuilder().build(evidence)
            FinancialEventAuditEngine.inspect(graph)
        }

    private fun isPotentialMovement(draft: DraftTransactionEntity): Boolean {
        val status = draft.status.uppercase(Locale.ROOT)
        if (draft.amountPaise <= 0L || status in setOf("IGNORED", "DUPLICATE")) return false
        if (draft.sourceType.uppercase(Locale.ROOT) !in setOf("SMS", "BANK_STATEMENT", "MANUAL")) return false
        return draft.eventKind.uppercase(Locale.ROOT) !in setOf(
            "UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION",
            "MANDATE_INFORMATION", "NON_FINANCIAL", "INFORMATIONAL"
        )
    }

    private fun direction(value: String): FinancialMoneyDirection? =
        when (value.trim().uppercase(Locale.ROOT)) {
            "DEBIT", "OUTFLOW" -> FinancialMoneyDirection.DEBIT
            "CREDIT", "INFLOW" -> FinancialMoneyDirection.CREDIT
            else -> null
        }

    private fun isUpiEvidence(draft: DraftTransactionEntity): Boolean {
        val sender = draft.senderAddress.orEmpty().uppercase(Locale.ROOT)
            .filter(Char::isLetterOrDigit)
        val knownUpiSender = listOf("PAYTM", "PHONEPE", "GPAY", "GOOGLEPAY", "BHIM", "AMAZONPAY", "CRED")
            .any(sender::contains)
        val message = draft.originalMessage.orEmpty()
        val hasVpa = Regex("""[A-Z0-9._-]+@[A-Z0-9.-]+""", RegexOption.IGNORE_CASE)
            .containsMatchIn(message)
        val mentionsUpi = Regex("""\bupi\b""", RegexOption.IGNORE_CASE).containsMatchIn(message)
        return knownUpiSender || (hasVpa && mentionsUpi)
    }

    private fun normalizeAccount(value: String): String =
        value.uppercase(Locale.ROOT).filter(Char::isLetterOrDigit)
}
