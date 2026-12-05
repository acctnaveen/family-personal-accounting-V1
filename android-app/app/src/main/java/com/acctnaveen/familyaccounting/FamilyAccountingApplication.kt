
package com.acctnaveen.familyaccounting

import android.app.Application
import com.acctnaveen.familyaccounting.core.diagnostics.AppCrashDiagnostics
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.util.Log

class FamilyAccountingApplication : Application() {

    val database: AppDatabase by lazy {
        DatabaseProvider.getDatabase(this)
    }

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppCrashDiagnostics.install(this)
        startupScope.launch {
            runCatching {
                ChartOfAccountsSeeder.ensureSeeded(database.ledgerDao())
            }.onFailure { error ->
                Log.e("FamilyAccounting", "Unable to seed default chart of accounts", error)
            }
        }
    }
}
