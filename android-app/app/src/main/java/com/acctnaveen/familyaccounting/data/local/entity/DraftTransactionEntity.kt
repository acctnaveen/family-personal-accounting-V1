
package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "draft_transactions",
    indices = [
        Index(value = ["sourceFingerprint"]),
        Index(value = ["status"]),
        Index(value = ["transactionDate"])
    ]
)
data class DraftTransactionEntity(

    @PrimaryKey
    val draftId: String,

    // MANUAL, SMS or BANK_STATEMENT
    val sourceType: String,

    // Used to identify repeated transactions
    val sourceFingerprint: String? = null,

    // Preserve the original SMS for review before posting
    val originalMessage: String? = null,

    val senderAddress: String? = null,

    val bankName: String? = null,

    // Never store the full bank account number here
    val accountLast4: String? = null,

    val transactionReference: String? = null,

    // Transaction date in Unix milliseconds
    val transactionDate: Long,

    // Store money in paise, never floating-point values
    val amountPaise: Long,

    val currencyCode: String = "INR",

    // DEBIT, CREDIT, TRANSFER or UNKNOWN
    val direction: String,

    val merchantOrParty: String? = null,

    val narration: String,

    // PENDING_REVIEW, READY, DUPLICATE, POSTED or IGNORED
    val status: String = "PENDING_REVIEW",

    // Classification confidence from 0 to 100
    val confidenceScore: Int = 0,

    // Link to the original transaction if identified as duplicate
    val duplicateOfDraftId: String? = null,

    val createdAt: Long = System.currentTimeMillis(),

    val updatedAt: Long = System.currentTimeMillis(),

    // Filled only after successful voucher posting
    val postedVoucherId: String? = null,

    // Financial-event interpretation. Defaults preserve old database and backup records.
    @ColumnInfo(defaultValue = "'UNKNOWN'") val eventKind: String = "UNKNOWN",
    @ColumnInfo(defaultValue = "'UNKNOWN'") val suggestedPurpose: String = "UNKNOWN",
    @ColumnInfo(defaultValue = "'UNKNOWN'") val counterpartyType: String = "UNKNOWN",
    @ColumnInfo(defaultValue = "0") val requiresPurposeConfirmation: Boolean = false,
    val confirmedPurpose: String? = null,
    val classificationReason: String? = null,

    // Exact subsidiary-register side effect created by automatic loan posting.
    // These fields distinguish real register updates from manual GL mappings.
    @ColumnInfo(defaultValue = "0") val loanRegisterEffectChecked: Boolean = false,
    @ColumnInfo(defaultValue = "0") val loanRegisterEffectApplied: Boolean = false,
    val loanRegisterEffectLoanId: String? = null,
    @ColumnInfo(defaultValue = "0") val loanRegisterEffectAmountPaise: Long = 0L,
    val loanRegisterPreviousStatus: String? = null
)
