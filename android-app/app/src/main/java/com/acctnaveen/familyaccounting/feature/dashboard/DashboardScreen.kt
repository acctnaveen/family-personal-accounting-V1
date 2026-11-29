
package com.acctnaveen.familyaccounting.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.FamilyAccountingApplication
import com.acctnaveen.familyaccounting.core.ui.theme.CreditColor
import com.acctnaveen.familyaccounting.core.ui.theme.DebitColor
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private data class DashboardData(
    val activeLedgers: Int = 0,
    val totalVouchers: Int = 0,
    val journalEntries: Int = 0,
    val totalDebitPaise: Long = 0L,
    val totalCreditPaise: Long = 0L
)

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as FamilyAccountingApplication

    var dashboardData by remember {
        mutableStateOf<DashboardData?>(null)
    }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            val result = withContext(Dispatchers.IO) {
                val database = application.database

                ChartOfAccountsSeeder.ensureSeeded(database.ledgerDao())
                val ledgers = database.ledgerDao().getAll()
                val vouchers = database.voucherDao().getAll()
                val entries = database.journalEntryDao().getAll()
                val lines = database.journalLineDao().getAll()

                DashboardData(
                    activeLedgers = ledgers.count { it.isActive },
                    totalVouchers = vouchers.size,
                    journalEntries = entries.size,
                    totalDebitPaise = lines.sumOf { it.debitAmountPaise },
                    totalCreditPaise = lines.sumOf { it.creditAmountPaise }
                )
            }

            dashboardData = result
        } catch (exception: Exception) {
            errorMessage = exception.localizedMessage
                ?: "Unable to load accounting information."
        } finally {
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Dashboard",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Your family and personal accounting overview",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isLoading) {
            CircularProgressIndicator()
            Text("Loading accounting information...")
        } else if (errorMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Text(
                    text = errorMessage ?: "Something went wrong.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        } else {
            val data = dashboardData ?: DashboardData()

            Text(
                text = "Account overview",
                style = MaterialTheme.typography.titleLarge
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryCard(
                    title = "Active ledgers",
                    value = data.activeLedgers.toString(),
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    title = "Recorded vouchers",
                    value = data.totalVouchers.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            SummaryCard(
                title = "Journal entries",
                value = data.journalEntries.toString(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Recorded debit and credit totals",
                style = MaterialTheme.typography.titleLarge
            )

            SummaryCard(
                title = "Total Debit (Dr)",
                value = formatRupees(data.totalDebitPaise),
                modifier = Modifier.fillMaxWidth(),
                accentColor = DebitColor
            )

            SummaryCard(
                title = "Total Credit (Cr)",
                value = formatRupees(data.totalCreditPaise),
                modifier = Modifier.fillMaxWidth(),
                accentColor = CreditColor
            )

            val difference = data.totalDebitPaise - data.totalCreditPaise

            SummaryCard(
                title = "Debit / Credit difference",
                value = formatRupees(kotlin.math.abs(difference)),
                modifier = Modifier.fillMaxWidth(),
                accentColor = if (difference == 0L) {
                    CreditColor
                } else {
                    DebitColor
                }
            )

            Text(
                text = if (data.journalEntries == 0) {
                    "No journal entries recorded yet. Your accounting totals will appear here when entries are created."
                } else {
                    "These figures are calculated from journal lines currently stored on this device. They are recorded totals, not final verified account balances."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 2.dp
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accentColor
            )
        }
    }
}

private fun formatRupees(amountPaise: Long): String {
    val amount = BigDecimal.valueOf(amountPaise, 2)
    return NumberFormat
        .getCurrencyInstance(Locale("en", "IN"))
        .format(amount)
}
