package com.acctnaveen.familyaccounting.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun MerchantAutomationRulesCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { DatabaseProvider.getDatabase(context.applicationContext) }
    val dao = remember { database.merchantCategoryRuleDao() }
    val rules by dao.getAllRules().collectAsState(initial = emptyList())
    var deleteTarget by remember { mutableStateOf<MerchantCategoryRuleEntity?>(null) }
    var resetRequested by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf("") }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Merchant Automation Rules", style = MaterialTheme.typography.titleLarge)
            Text(
                "Pause a rule temporarily or delete it. Editing a category is done by selecting the corrected ledger in SMS Review and saving the rule again. These controls never edit posted vouchers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (rules.isEmpty()) {
                Text("No saved merchant rules yet.", style = MaterialTheme.typography.bodyMedium)
            } else {
                rules.forEach { rule ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(rule.merchantDisplayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${rule.direction} • ${rule.purpose.ifBlank { "Legacy purpose not specified" }}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Ledger: ${rule.categoryLedgerId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (rule.isEnabled) "Active" else "Paused",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rule.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Switch(
                                checked = rule.isEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        try {
                                            dao.update(rule.copy(isEnabled = enabled, updatedAt = System.currentTimeMillis()))
                                            actionMessage = if (enabled) "Automation rule enabled." else "Automation rule paused."
                                        } catch (exception: CancellationException) {
                                            throw exception
                                        } catch (exception: Exception) {
                                            actionMessage = exception.message ?: "Unable to update rule."
                                        }
                                    }
                                }
                            )
                            TextButton(onClick = { deleteTarget = rule }) { Text("Delete") }
                        }
                    }
                    androidx.compose.material3.HorizontalDivider()
                }
                OutlinedButton(
                    onClick = { resetRequested = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Delete All Automation Rules") }
            }
            if (actionMessage.isNotBlank()) {
                Text(actionMessage, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    deleteTarget?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete automation rule?") },
            text = { Text("This removes the saved suggestion for ${rule.merchantDisplayName}. Existing drafts and vouchers will not be changed.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            dao.deleteById(rule.ruleId)
                            actionMessage = "Automation rule deleted."
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            actionMessage = exception.message ?: "Unable to delete rule."
                        } finally {
                            deleteTarget = null
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }

    if (resetRequested) {
        AlertDialog(
            onDismissRequest = { resetRequested = false },
            title = { Text("Delete all automation rules?") },
            text = { Text("All saved merchant suggestions will be removed. Learning history and accounting transactions remain unchanged.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            dao.deleteAll()
                            actionMessage = "All automation rules deleted. Learning audit history was retained."
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            actionMessage = exception.message ?: "Unable to reset rules."
                        } finally {
                            resetRequested = false
                        }
                    }
                }) { Text("Delete All") }
            },
            dismissButton = { TextButton(onClick = { resetRequested = false }) { Text("Cancel") } }
        )
    }
}
