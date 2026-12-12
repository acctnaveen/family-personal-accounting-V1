package com.acctnaveen.familyaccounting.domain.accounting

enum class SelfAuditSeverity { INFO, WARNING, ERROR }

data class SelfAuditFinding(
    val code: String,
    val area: String,
    val severity: SelfAuditSeverity,
    val title: String,
    val explanation: String,
    val recommendedAction: String,
    val affectedIds: Set<String> = emptySet()
)

data class SelfAuditCount(
    val code: String,
    val title: String,
    val count: Long
)

data class StatementAuditEvidence(
    val rowId: String,
    val bankLedgerId: String?,
    val transactionDate: Long,
    val amountPaise: Long,
    val direction: String,
    val status: String,
    val matchedJournalEntryId: String?
)

data class PostedDraftAuditEvidence(
    val draftId: String,
    val status: String,
    val postedVoucherId: String?
)

data class OpeningBalanceAuditEvidence(
    val entryId: String,
    val ledgerId: String,
    val sourceType: String,
    val accountType: String
)

data class SelfAuditInput(
    val databaseCounts: List<SelfAuditCount>,
    val generalLedgerIssues: List<GeneralLedgerIntegrityIssue>,
    val financialEventFindings: List<FinancialAuditFinding>,
    val statementRows: List<StatementAuditEvidence>,
    val postedDrafts: List<PostedDraftAuditEvidence>,
    val existingVoucherIds: Set<String>,
    val existingEntryIds: Set<String>,
    val entryLedgerIds: Map<String, Set<String>>,
    val entryBankMovementPaise: Map<String, Long>,
    val voucherIdsWithEntries: Set<String>,
    val openingBalanceLines: List<OpeningBalanceAuditEvidence>
)

data class SelfAuditResult(
    val findings: List<SelfAuditFinding>,
    val checkedStatementRows: Int,
    val checkedPostedDrafts: Int,
    val checkedOpeningBalanceLines: Int
) {
    val errorCount: Int get() = findings.count { it.severity == SelfAuditSeverity.ERROR }
    val warningCount: Int get() = findings.count { it.severity == SelfAuditSeverity.WARNING }
    val infoCount: Int get() = findings.count { it.severity == SelfAuditSeverity.INFO }
    val isClean: Boolean get() = errorCount == 0 && warningCount == 0
}

/**
 * A deterministic, read-only accounting control engine.
 *
 * It combines existing database/GL/event validation with cross-register checks.
 * It deliberately produces findings and recommended actions only; it never
 * changes a voucher, statement match, opening balance or source record.
 */
object SelfAuditingAccountingEngine {
    fun inspect(input: SelfAuditInput): SelfAuditResult {
        val findings = mutableListOf<SelfAuditFinding>()

        input.databaseCounts.filter { it.count > 0L }.forEach { count ->
            findings += SelfAuditFinding(
                code = count.code,
                area = "DATABASE",
                severity = SelfAuditSeverity.ERROR,
                title = count.title,
                explanation = "${count.count} database integrity finding(s) were detected.",
                recommendedAction = "Inspect the affected records before making any correction."
            )
        }

        input.generalLedgerIssues.forEach { issue ->
            findings += SelfAuditFinding(
                code = issue.code,
                area = "GENERAL_LEDGER",
                severity = SelfAuditSeverity.ERROR,
                title = issue.message,
                explanation = "Journal entry ${issue.entryId} failed posted-ledger validation.",
                recommendedAction = "Open the voucher and inspect all journal lines. Do not delete historical lines.",
                affectedIds = setOf(issue.entryId)
            )
        }

        input.financialEventFindings.forEach { issue ->
            findings += SelfAuditFinding(
                code = issue.code,
                area = "FINANCIAL_EVENT",
                severity = if (issue.severity == FinancialAuditSeverity.ERROR) {
                    SelfAuditSeverity.ERROR
                } else SelfAuditSeverity.WARNING,
                title = issue.code.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
                explanation = issue.explanation,
                recommendedAction = issue.recommendedAction,
                affectedIds = issue.evidenceIds + issue.voucherIds + issue.eventId
            )
        }

        input.statementRows.forEach { row ->
            val status = row.status.trim().uppercase()
            val direction = row.direction.trim().uppercase()
            if (row.amountPaise <= 0L || row.transactionDate < 0L || direction !in setOf("DEBIT", "CREDIT")) {
                findings += SelfAuditFinding(
                    code = "INVALID_STATEMENT_ROW",
                    area = "BANK_RECONCILIATION",
                    severity = SelfAuditSeverity.ERROR,
                    title = "Invalid bank statement row",
                    explanation = "Statement row has a non-positive amount, invalid date or unsupported direction.",
                    recommendedAction = "Review the original imported statement row; do not match or post it until corrected.",
                    affectedIds = setOf(row.rowId)
                )
            }
            if (status == "MATCHED") {
                val entryId = row.matchedJournalEntryId
                when {
                    entryId.isNullOrBlank() || entryId !in input.existingEntryIds ->
                        findings += SelfAuditFinding(
                            code = "BROKEN_STATEMENT_MATCH_LINK",
                            area = "BANK_RECONCILIATION",
                            severity = SelfAuditSeverity.ERROR,
                            title = "Matched statement row has no valid journal entry",
                            explanation = "The row is marked MATCHED but its linked journal entry is missing.",
                            recommendedAction = "Reopen reconciliation and inspect the row/voucher link before matching it again.",
                            affectedIds = setOf(row.rowId) + listOfNotNull(entryId)
                        )
                    row.bankLedgerId.isNullOrBlank() || row.bankLedgerId !in input.entryLedgerIds[entryId].orEmpty() ->
                        findings += SelfAuditFinding(
                            code = "STATEMENT_MATCH_WRONG_BANK_LEDGER",
                            area = "BANK_RECONCILIATION",
                            severity = SelfAuditSeverity.ERROR,
                            title = "Statement match does not touch its selected bank ledger",
                            explanation = "The linked journal entry has no journal line for the statement row's bank ledger.",
                            recommendedAction = "Unmatch the row and match it to the correct bank-ledger voucher.",
                            affectedIds = setOf(row.rowId, entryId)
                        )
                    else -> {
                        val expectedMovement = if (direction == "DEBIT") -row.amountPaise else row.amountPaise
                        val actualMovement = input.entryBankMovementPaise["$entryId|${row.bankLedgerId}"]
                        if (actualMovement != expectedMovement) {
                            findings += SelfAuditFinding(
                                code = "STATEMENT_MATCH_AMOUNT_OR_DIRECTION_MISMATCH",
                                area = "BANK_RECONCILIATION",
                                severity = SelfAuditSeverity.ERROR,
                                title = "Matched statement amount/direction differs from the ledger posting",
                                explanation = "The bank-ledger movement is not equal to the statement row's signed amount.",
                                recommendedAction = "Unmatch the row and verify the voucher's bank-ledger debit/credit amount before rematching.",
                                affectedIds = setOf(row.rowId, entryId)
                            )
                        }
                    }
                }
            } else if (!row.matchedJournalEntryId.isNullOrBlank()) {
                findings += SelfAuditFinding(
                    code = "UNCONFIRMED_ROW_HAS_MATCH_LINK",
                    area = "BANK_RECONCILIATION",
                    severity = SelfAuditSeverity.ERROR,
                    title = "Unconfirmed statement row retains a journal link",
                    explanation = "The row is not MATCHED but still contains a matched journal-entry identifier.",
                    recommendedAction = "Review the row status and clear or confirm the link through reconciliation.",
                    affectedIds = setOf(row.rowId) + listOfNotNull(row.matchedJournalEntryId)
                )
            }
            if (status == "POSSIBLE_DUPLICATE") {
                findings += SelfAuditFinding(
                    code = "STATEMENT_POSSIBLE_DUPLICATE",
                    area = "BANK_RECONCILIATION",
                    severity = SelfAuditSeverity.WARNING,
                    title = "Possible duplicate bank statement row",
                    explanation = "The imported row is waiting for duplicate review.",
                    recommendedAction = "Compare its source fingerprint, reference, date and amount with the original row.",
                    affectedIds = setOf(row.rowId)
                )
            } else if (status == "IMPORTED" && row.bankLedgerId.isNullOrBlank()) {
                findings += SelfAuditFinding(
                    code = "STATEMENT_BANK_ACCOUNT_UNASSIGNED",
                    area = "BANK_RECONCILIATION",
                    severity = SelfAuditSeverity.WARNING,
                    title = "Statement row has no bank ledger",
                    explanation = "The row cannot participate in bank reconciliation until its bank ledger is assigned.",
                    recommendedAction = "Assign the correct bank ledger in the statement import/review screen.",
                    affectedIds = setOf(row.rowId)
                )
            }
        }

        input.statementRows.filter {
            it.status.equals("MATCHED", true) && !it.matchedJournalEntryId.isNullOrBlank()
        }.groupBy { it.bankLedgerId.orEmpty() + "|" + it.matchedJournalEntryId }
            .filterValues { it.size > 1 }
            .forEach { (_, rows) ->
                findings += SelfAuditFinding(
                    code = "MULTIPLE_STATEMENT_ROWS_FOR_ONE_ENTRY",
                    area = "BANK_RECONCILIATION",
                    severity = SelfAuditSeverity.ERROR,
                    title = "Multiple statement rows are matched to one journal entry",
                    explanation = "${rows.size} statement rows point to the same journal entry and bank ledger.",
                    recommendedAction = "Review the statement rows and retain only the valid one-to-one match.",
                    affectedIds = rows.map { it.rowId }.toSet() + rows.first().matchedJournalEntryId.orEmpty()
                )
            }

        input.postedDrafts.forEach { draft ->
            if (draft.status.equals("POSTED", true)) {
                val voucherId = draft.postedVoucherId
                if (voucherId.isNullOrBlank() || voucherId !in input.existingVoucherIds || voucherId !in input.voucherIdsWithEntries) {
                    findings += SelfAuditFinding(
                        code = "POSTED_DRAFT_WITHOUT_VOUCHER",
                        area = "SOURCE_TO_VOUCHER",
                        severity = SelfAuditSeverity.ERROR,
                        title = "Posted source draft has no valid voucher",
                        explanation = "Draft ${draft.draftId} is marked POSTED but its voucher link or posted journal entry is missing.",
                        recommendedAction = "Inspect posting history and voucher correction links before retrying the source.",
                        affectedIds = setOf(draft.draftId) + listOfNotNull(voucherId)
                    )
                }
            } else if (!draft.postedVoucherId.isNullOrBlank()) {
                findings += SelfAuditFinding(
                    code = "UNPOSTED_DRAFT_HAS_VOUCHER",
                    area = "SOURCE_TO_VOUCHER",
                    severity = SelfAuditSeverity.WARNING,
                    title = "Unposted draft contains a voucher link",
                    explanation = "Draft ${draft.draftId} is not marked POSTED but contains a voucher identifier.",
                    recommendedAction = "Check whether a correction/reversal workflow changed the draft status or link.",
                    affectedIds = setOf(draft.draftId) + listOfNotNull(draft.postedVoucherId)
                )
            }
        }

        input.openingBalanceLines.filter {
            it.sourceType.trim().equals("OPENING_BALANCE", true) &&
                it.accountType.trim().uppercase() in setOf("INCOME", "REVENUE", "SALES", "EXPENSE", "EXPENSES", "COST")
        }.forEach { line ->
            findings += SelfAuditFinding(
                code = "OPENING_BALANCE_ON_PROFIT_LOSS_LEDGER",
                area = "OPENING_BALANCE",
                severity = SelfAuditSeverity.ERROR,
                title = "Opening balance is posted to an income/expense ledger",
                explanation = "Ledger ${line.ledgerId} is classified as ${line.accountType}; opening balances should represent balance-sheet positions.",
                recommendedAction = "Review the opening-balance voucher and correct the ledger mapping through the approved correction workflow.",
                affectedIds = setOf(line.entryId, line.ledgerId)
            )
        }

        return SelfAuditResult(
            findings = findings.distinctBy { "${it.code}:${it.affectedIds.sorted()}" }
                .sortedByDescending { it.severity.ordinal },
            checkedStatementRows = input.statementRows.size,
            checkedPostedDrafts = input.postedDrafts.size,
            checkedOpeningBalanceLines = input.openingBalanceLines.size
        )
    }
}
