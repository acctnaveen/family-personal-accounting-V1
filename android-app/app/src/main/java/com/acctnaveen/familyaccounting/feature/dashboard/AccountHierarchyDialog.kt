package com.acctnaveen.familyaccounting.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.repository.GeneralLedgerRepository
import com.acctnaveen.familyaccounting.domain.accounting.AccountHierarchyBalanceCalculator
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules
import com.acctnaveen.familyaccounting.domain.accounting.NormalBalance
import com.acctnaveen.familyaccounting.feature.reports.ReportDrillDownRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.withContext

/**
 * Request for the Home-tab account drill-down.
 *
 * Navigation follows the chart of accounts:
 *   Head (e.g. ASSETS) -> sub-head (Current and Liquid Assets)
 *   -> account group (Savings Bank Accounts) -> individual account (a bank)
 *   -> vouchers.
 *
 * rootAccountTypes: account types whose top-level group is shown first
 *   (e.g. setOf("ASSET") for Assets, setOf("ASSET", "LIABILITY") for Net worth).
 * startLedgerId: when set, the dialog opens directly on the branch that holds
 *   this account (e.g. tapping a bank card opens the list of bank accounts).
 * fromDateInclusive / toDateInclusive: optional period bounds applied to
 * income/expense activity and the final voucher view.
 */
data class AccountDrillRequest(
    val title: String,
    val rootAccountTypes: Set<String>,
    val startLedgerId: String? = null,
    val fromDateInclusive: Long? = null,
    val toDateInclusive: Long? = null
)

@Composable
fun AccountHierarchyDialog(
    request: AccountDrillRequest,
    onDismiss: () -> Unit,
    onOpenVouchers: (ReportDrillDownRequest) -> Unit
) {
    val context = LocalContext.current
    var ledgers by remember(request) { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var loading by remember(request) { mutableStateOf(true) }
    var loadError by remember(request) { mutableStateOf<String?>(null) }
    var balances by remember(request) { mutableStateOf<Map<String, Long?>>(emptyMap()) }
    // Each entry is an opened node (ledgerId). Empty list = top level of the request.
    var path by remember(request) { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(request) {
        loading = true
        loadError = null
        try {
            val loaded = withContext(Dispatchers.IO) {
                val all = DatabaseProvider.getDatabase(context.applicationContext)
                    .ledgerDao()
                    .getAll()
                    .filter { it.isActive }
                // Income/expense branches show month-to-date movement; assets and
                // liabilities show cumulative closing balances as at today.
                val isPeriodActivity = request.rootAccountTypes.isNotEmpty() &&
                    request.rootAccountTypes.all {
                        it.equals("INCOME", true) || it.equals("EXPENSE", true)
                    }
                val integrity = GeneralLedgerRepository(context.applicationContext)
                    .getValidatedPostedLines(
                        fromDateInclusive = if (isPeriodActivity) request.fromDateInclusive else null,
                        toDateInclusive = request.toDateInclusive ?: System.currentTimeMillis()
                    )
                val lines = integrity.validLines.map { line ->
                    JournalLineEntity(
                        lineId = line.lineId,
                        entryId = line.entryId,
                        ledgerId = line.ledgerId,
                        debitAmountPaise = line.debitAmountPaise,
                        creditAmountPaise = line.creditAmountPaise
                    )
                }
                all to AccountHierarchyBalanceCalculator.calculate(all, lines)
            }
            ledgers = loaded.first
            balances = loaded.second
            path = request.startLedgerId?.let { ancestorPath(it, loaded.first) } ?: emptyList()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            loadError = exception.message ?: "Unable to load account balances."
        } finally {
            loading = false
        }
    }

    val byId = ledgers.associateBy { it.ledgerId }
    val childrenByParent = ledgers
        .filter { it.parentLedgerId != null }
        .groupBy { it.parentLedgerId.orEmpty() }
    val rootIds = ledgers
        .filter { it.parentLedgerId == null && it.accountType.uppercase() in request.rootAccountTypes }
        .map { it.ledgerId }
        .toSet()

    val currentParentId = path.lastOrNull()
    val items: List<LedgerEntity> = (
        if (currentParentId == null) {
            rootIds.flatMap { childrenByParent[it].orEmpty() }
        } else {
            childrenByParent[currentParentId].orEmpty()
        }
        ).sortedBy { it.ledgerCode }

    // Every account under the current level, used by the "All transactions" row.
    val scopeIds: Set<String> = if (currentParentId == null) {
        rootIds.flatMap { descendantIds(it, childrenByParent) }.toSet()
    } else {
        descendantIds(currentParentId, childrenByParent)
    }
    val breadcrumb = path.mapNotNull { byId[it]?.ledgerName }.joinToString("  ›  ")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(request.title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (breadcrumb.isNotBlank()) {
                    Text(
                        breadcrumb,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (path.isNotEmpty()) {
                    TextButton(onClick = { path = path.dropLast(1) }) {
                        Text("← Back")
                    }
                }
                when {
                    loading -> Text("Loading accounts and balances...")
                    loadError != null -> Text(loadError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    items.isEmpty() && scopeIds.isEmpty() -> Text("No accounts found.")
                    else -> {
                        if (scopeIds.isNotEmpty()) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenVouchers(
                                            ReportDrillDownRequest(
                                                title = "All transactions in ${breadcrumbTitle(currentParentId, byId, request.title)}",
                                                ledgerIds = scopeIds,
                                                fromDateInclusive = request.fromDateInclusive,
                                                toDateInclusive = request.toDateInclusive
                                            )
                                        )
                                    }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("All transactions here", style = MaterialTheme.typography.titleSmall)
                                    currentParentId?.let { parentId ->
                                        byId[parentId]?.let { parent ->
                                            Text(
                                                "Group total: ${formatHierarchyBalance(balances[parentId], parent)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Text("View  ›", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            HorizontalDivider()
                        }
                        items.forEach { item ->
                            val hasChildren = childrenByParent.containsKey(item.ledgerId)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (hasChildren) {
                                            path = path + item.ledgerId
                                        } else {
                                            onOpenVouchers(
                                                ReportDrillDownRequest(
                                                    title = "${item.ledgerName} transactions",
                                                    ledgerIds = setOf(item.ledgerId),
                                                    fromDateInclusive = request.fromDateInclusive,
                                                    toDateInclusive = request.toDateInclusive
                                                )
                                            )
                                        }
                                    }
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(item.ledgerName, style = MaterialTheme.typography.titleSmall)
                                    Text(item.ledgerCode, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                    Text(
                                        formatHierarchyBalance(balances[item.ledgerId], item),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        if (hasChildren) "Open  ›" else "View vouchers  ›",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                        if (items.isEmpty()) {
                            Text("Nothing under this account yet.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun breadcrumbTitle(
    parentId: String?,
    byId: Map<String, LedgerEntity>,
    fallback: String
): String = parentId?.let { byId[it]?.ledgerName } ?: fallback

/** Ledger ids from root (exclusive of the requested node) down to its parent. */
private fun ancestorPath(ledgerId: String, all: List<LedgerEntity>): List<String> {
    val byId = all.associateBy { it.ledgerId }
    val chain = ArrayList<String>()
    val seen = HashSet<String>()
    var cursor = byId[ledgerId]?.parentLedgerId
    while (cursor != null && seen.add(cursor)) {
        chain.add(0, cursor)
        cursor = byId[cursor]?.parentLedgerId
    }
    return chain
}

/** The node itself plus every account nested below it. */
private fun descendantIds(
    rootId: String,
    childrenByParent: Map<String, List<LedgerEntity>>
): Set<String> {
    val result = HashSet<String>()
    val stack = ArrayDeque<String>()
    stack.addLast(rootId)
    while (stack.isNotEmpty()) {
        val id = stack.removeLast()
        if (result.add(id)) {
            childrenByParent[id].orEmpty().forEach { stack.addLast(it.ledgerId) }
        }
    }
    return result
}


private fun formatHierarchyBalance(balancePaise: Long?, ledger: LedgerEntity): String {
    if (balancePaise == null) return "Balance unavailable"
    val amount = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        .format(BigDecimal.valueOf(balancePaise).abs().movePointLeft(2))
    if (balancePaise == 0L) return amount
    val normalSide = when (AccountingRules.normalBalanceOf(ledger)) {
        NormalBalance.DEBIT -> "Dr"
        NormalBalance.CREDIT -> "Cr"
        NormalBalance.UNKNOWN -> return "Balance unavailable"
    }
    val side = if (balancePaise > 0L) normalSide else if (normalSide == "Dr") "Cr" else "Dr"
    return "$amount $side"
}
