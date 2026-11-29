
package com.acctnaveen.familyaccounting

import android.app.Application
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider

class FamilyAccountingApplication : Application() {

    val database: AppDatabase by lazy {
        DatabaseProvider.getDatabase(this)
    }
}
