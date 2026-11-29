package com.acctnaveen.familyaccounting.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.acctnaveen.familyaccounting.data.local.dao.JournalEntryDao
import com.acctnaveen.familyaccounting.data.local.dao.JournalLineDao
import com.acctnaveen.familyaccounting.data.local.dao.LedgerDao
import com.acctnaveen.familyaccounting.data.local.dao.VoucherDao
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

@Database(
    entities = [
        LedgerEntity::class,
        VoucherEntity::class,
        JournalEntryEntity::class,
        JournalLineEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun ledgerDao(): LedgerDao

    abstract fun voucherDao(): VoucherDao

    abstract fun journalEntryDao(): JournalEntryDao

    abstract fun journalLineDao(): JournalLineDao
}
