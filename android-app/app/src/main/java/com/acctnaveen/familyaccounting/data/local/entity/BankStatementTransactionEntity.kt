
package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bank_statement_transactions",
    indices = [
        Index(value = ["importBatchId"]),
        Index(value = ["bankLedgerId", "transactionDate"]),
        Index(value = ["transactionReference"]),
        Index(value = ["sourceFingerprint"]),
        Index(value = ["status"])
    ]
)
data class BankStatementTransactionEntity(

    @PrimaryKey
    val statementRowId: String,

    // Groups all rows imported from one CSV file.
    val importBatchId: String,

    // Original selected file name.
    val sourceFileName: String,

    // Selected bank ledger; null until the user assigns one.
    val bankLedgerId: String? = null,

    // Transaction date in Unix milliseconds.
    val transactionDate: Long,

    val narration: String,

    // DEBIT or CREDIT.
    val direction: String,

    // Always store monetary values in paise.
    val amountPaise: Long,

    // Optional bank reference / UTR.
    val transactionReference: String? = null,

    // Optional running balance in paise.
    val balancePaise: Long? = null,

    // Original CSV row number, including header offset.
    val sourceRowNumber: Int,

    // Used to identify possible duplicate imports.
    val sourceFingerprint: String,

    // IMPORTED, MATCHED, POSSIBLE_DUPLICATE or IGNORED.
    val status: String = "IMPORTED",

    // Filled only when matched to an existing accounting entry.
    val matchedJournalEntryId: String? = null,

    val createdAt: Long = System.currentTimeMillis()
)
