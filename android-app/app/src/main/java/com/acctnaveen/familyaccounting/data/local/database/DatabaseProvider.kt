
package com.acctnaveen.familyaccounting.data.local.database

import android.content.Context
import androidx.room.Room

object DatabaseProvider {

    @Volatile
    private var INSTANCE: AppDatabase? = null

    fun getDatabase(context: Context): AppDatabase {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "family_accounting.db"
            )
                .addMigrations(
                    AppDatabase.MIGRATION_1_2,
                    AppDatabase.MIGRATION_2_3,
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,
                    AppDatabase.MIGRATION_9_10,
                    AppDatabase.MIGRATION_10_11,
                    AppDatabase.MIGRATION_11_12,
                    AppDatabase.MIGRATION_12_13,
                    AppDatabase.MIGRATION_13_14,
                    AppDatabase.MIGRATION_14_15,
                    AppDatabase.MIGRATION_15_16,
                    AppDatabase.MIGRATION_16_17,
                    AppDatabase.MIGRATION_17_18,
                    AppDatabase.MIGRATION_18_19,
                    AppDatabase.MIGRATION_19_20,
                    AppDatabase.MIGRATION_20_21,
                    AppDatabase.MIGRATION_21_22,
                    AppDatabase.MIGRATION_22_23,
                    AppDatabase.MIGRATION_23_24,
                    AppDatabase.MIGRATION_24_25,
                    AppDatabase.MIGRATION_25_26,
                    AppDatabase.MIGRATION_26_27,
                    AppDatabase.MIGRATION_27_28,
                    AppDatabase.MIGRATION_28_29,
                    AppDatabase.MIGRATION_29_30
                )
                .build()
                .also { INSTANCE = it }
        }
    }
}
