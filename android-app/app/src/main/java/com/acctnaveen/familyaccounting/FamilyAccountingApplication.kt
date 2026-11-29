
package com.acctnaveen.familyaccounting

import android.app.Application
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FamilyAccountingApplication : Application() {

    val database: AppDatabase by lazy {
        DatabaseProvider.getDatabase(this)
    }

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        startupScope.launch {
            ChartOfAccountsSeeder.ensureSeeded(database.ledgerDao())
        }
    }
}
