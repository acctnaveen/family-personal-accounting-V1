
package com.acctnaveen.familyaccounting.data.backup

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

/**
 * Complete backup representation of the local accounting database.
 *
 * All monetary values remain stored in paise as Long values.
 * Original SMS evidence and transaction review information
 * are also preserved through DraftTransactionEntity.
 */
data class BackupFileModel(

    // Backup file format version.
    val backupFormatVersion: Int = 1,

    // Room database version at the time of export.
    val databaseVersion: Int = 2,

    // Backup creation time in Unix milliseconds.
    val exportedAt: Long = System.currentTimeMillis(),

    // Database records.
    val ledgers: List<LedgerEntity> = emptyList(),

    val vouchers: List<VoucherEntity> = emptyList(),

    val journalEntries: List<JournalEntryEntity> = emptyList(),

    val journalLines: List<JournalLineEntity> = emptyList(),

    val draftTransactions: List<DraftTransactionEntity> = emptyList()
)
