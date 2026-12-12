package com.acctnaveen.familyaccounting.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PrivacyPolicyScreen() {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Privacy Policy", style = MaterialTheme.typography.headlineMedium)
        Text("Family Personal Accounting", style = MaterialTheme.typography.titleLarge)
        Text("Effective date: 12 December 2026", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PolicySection("Who we are", "Family Personal Accounting is an offline-first personal and household accounting app maintained by Naveen Kumar. This policy explains what information the app accesses, how it is used, where it is stored and the choices available to you.")
        PolicySection("Information the app handles", "Depending on the features you choose, the app processes financial records you enter (accounts, balances, income, expenses, transfers, loans, cards, budgets, family allocations, vouchers and notes); bank/payment SMS content, sender information and timestamps when you grant SMS permissions and use import; files you select for bank-statement import or backup restore; and app preferences such as appearance, app-lock and SMS settings. The app does not request permission to send SMS.")
        PolicySection("Purpose", "Information is used only for personal and family accounting: record keeping, categorisation suggestions, transaction review, reconciliation, balances, reports, backup, restore and app security. Imported SMS items remain review drafts. Granting SMS permission does not itself post an accounting voucher. The app is not a bank, payment processor or live bank feed.")
        PolicySection("Storage and sharing", "The app is designed to work offline. Financial records and imported SMS review data are stored in app-private storage on your device. The current Android manifest does not request Internet access, and the app does not operate a developer server or cloud account for uploading your accounting records or SMS. We do not sell personal or financial information, use it for advertising or share it with data brokers. If you explicitly export a backup using Android's file picker, it is written to the destination you choose. A cloud-drive provider you select handles that file under its own terms and privacy policy.")
        PolicySection("Backups and security", "The app offers password-protected encrypted accounting backups. Choose a strong, unique password; the developer cannot recover a forgotten backup password. Backups may contain financial records and imported transaction details. The app uses Android app-private storage and platform security boundaries. Optional app lock adds an access barrier but does not mean every local database file is independently encrypted.")
        PolicySection("Your choices", "SMS access is optional. You can decline it and continue with manual vouchers, reports and supported statement imports. You can enable or revoke SMS permissions in Android Settings > Apps > Family Personal Accounting > Permissions, turn automatic SMS import off in app settings, choose whether to import existing messages and select a date range. Android may restrict permission availability; the app cannot override those restrictions.")
        PolicySection("Retention and deletion", "Records remain in app-private storage until you delete them or remove app data. To erase all local app data, use Android Settings > Apps > Family Personal Accounting > Storage > Clear storage/data, or uninstall the app. This permanently removes local records from that device, so export and verify a backup first if you want to keep them. Exported backup files must be deleted separately from the location where you saved them. The app has no developer-hosted account system or server-side accounting dataset.")
        PolicySection("Children", "The app is a personal and household finance tool and is not designed for children to use independently. A parent or guardian should manage family information entered into the app.")
        PolicySection("Changes", "If app functionality or data handling changes, this policy will be updated before or alongside the relevant release. Effective date: 12 December 2026.")
        PolicySection("Contact and privacy questions", "Naveen Kumar — Family Personal Accounting. Phone: +91 99998 92839. You may also use the Contact Us option inside the app.")
        Card(modifier = Modifier.fillMaxWidth()) {
            Text("This policy describes the current offline-first Android app. Any future online sync, analytics, advertising, crash-reporting or third-party data sharing must be separately reviewed and disclosed before release.", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PolicySection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}
