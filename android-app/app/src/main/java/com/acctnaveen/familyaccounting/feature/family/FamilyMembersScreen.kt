package com.acctnaveen.familyaccounting.feature.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.FamilyExpenseAllocationValidator
import com.acctnaveen.familyaccounting.domain.accounting.FamilyExpenseShare
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

private data class FamilyExpenseOption(val voucher: VoucherEntity, val amountPaise: Long)

@Composable
fun FamilyMembersScreen() {
    val context = LocalContext.current
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var members by remember { mutableStateOf<List<FamilyMemberEntity>>(emptyList()) }
    var allocations by remember { mutableStateOf<List<ExpenseAllocationEntity>>(emptyList()) }
    var expenseOptions by remember { mutableStateOf<List<FamilyExpenseOption>>(emptyList()) }
    var refreshKey by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }

    var name by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("") }
    var sharedHousehold by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var selectedVoucherId by remember { mutableStateOf("") }
    var splitInputs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    LaunchedEffect(refreshKey) {
        loading = true
        try {
            members = database.familyMemberDao().getAll()
            val vouchers = database.voucherDao().getAll()
            val reversedVoucherIds = vouchers.asSequence()
                .filter { it.voucherType == "REVERSAL" }
                .mapNotNull { reversal ->
                    vouchers.firstOrNull { original ->
                        reversal.narration.startsWith("Reversal of ${original.voucherNumber} |")
                    }?.voucherId
                }.toSet()
            allocations = database.expenseAllocationDao().getAll()
                .filterNot { it.voucherId in reversedVoucherIds }
            val activeExpenseVouchers = vouchers.filterNot { it.voucherId in reversedVoucherIds }
            val entriesByVoucher = database.journalEntryDao().getAll().groupBy { it.voucherId }
            val lines = database.journalLineDao().getAll()
            val ledgers = database.ledgerDao().getAll().associateBy { it.ledgerId }
            expenseOptions = activeExpenseVouchers.mapNotNull { voucher ->
                val entryIds = entriesByVoucher[voucher.voucherId].orEmpty().map { it.entryId }.toSet()
                val amount = lines.asSequence()
                    .filter { it.entryId in entryIds }
                    .filter { ledgers[it.ledgerId]?.accountType == "EXPENSE" }
                    .fold(0L) { total, line ->
                        Math.addExact(
                            total,
                            Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                        )
                    }
                if (amount > 0L) FamilyExpenseOption(voucher, amount) else null
            }.sortedByDescending { it.voucher.voucherDate }
            if (expenseOptions.none { it.voucher.voucherId == selectedVoucherId }) {
                selectedVoucherId = expenseOptions.firstOrNull()?.voucher?.voucherId.orEmpty()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = e.message ?: "Unable to load family records."
            error = true
        } finally {
            loading = false
        }
    }

    val activeMembers = members.filter { it.isActive }
    val selectedExpense = expenseOptions.firstOrNull { it.voucher.voucherId == selectedVoucherId }
    val existingSplits = allocations.filter { it.voucherId == selectedVoucherId }

    LaunchedEffect(selectedVoucherId, allocations, activeMembers) {
        splitInputs = activeMembers.associate { member ->
            val amount = existingSplits.firstOrNull { it.memberId == member.memberId }?.allocatedAmountPaise
            member.memberId to (amount?.let { familyAmount(it) } ?: "")
        }
    }

    fun clearMemberForm() {
        name = ""
        relationship = ""
        sharedHousehold = false
        editingId = null
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Family finances", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(activeMembers.size.toString() + " active members • " + allocations.size + " allocations", color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Record family members and split posted household expenses without duplicating accounting entries.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        Text(if (editingId == null) "Add family member" else "Edit family member", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = name, onValueChange = { name = it; message = "" },
            modifier = Modifier.fillMaxWidth(), label = { Text("Member name") }, singleLine = true
        )
        OutlinedTextField(
            value = relationship, onValueChange = { relationship = it; message = "" },
            modifier = Modifier.fillMaxWidth(), label = { Text("Relationship (Self, Spouse, Child...)") }, singleLine = true
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = sharedHousehold, onCheckedChange = { sharedHousehold = it })
            Text("Shared household / common expenses")
        }
        Button(
            onClick = {
                if (saving) return@Button
                saving = true
                scope.launch {
                    try {
                        val cleanName = name.trim()
                        require(cleanName.isNotBlank()) { "Enter the member name." }
                        require(relationship.trim().isNotBlank()) { "Enter the relationship." }
                        require(members.none { it.memberId != editingId && it.displayName.equals(cleanName, true) }) {
                            "A member with this name already exists."
                        }
                        val previous = editingId?.let { database.familyMemberDao().getById(it) }
                        val now = System.currentTimeMillis()
                        val record = FamilyMemberEntity(
                            memberId = editingId ?: UUID.randomUUID().toString(),
                            displayName = cleanName,
                            relationship = relationship.trim(),
                            isHousehold = sharedHousehold,
                            isActive = previous?.isActive ?: true,
                            createdAt = previous?.createdAt ?: now,
                            updatedAt = now
                        )
                        if (previous == null) database.familyMemberDao().insert(record)
                        else database.familyMemberDao().update(record)
                        clearMemberForm()
                        message = if (previous == null) "Family member added." else "Family member updated."
                        error = false
                        refreshKey++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = e.message ?: "Unable to save member."
                        error = true
                    } finally {
                        saving = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(), enabled = !saving
        ) { Text(if (saving) "Saving..." else if (editingId == null) "Add Member" else "Update Member") }

        if (editingId != null) TextButton(onClick = { clearMemberForm(); message = "" }) { Text("Cancel edit") }

        Text("Family members", style = MaterialTheme.typography.titleMedium)
        if (members.isEmpty() && !loading) {
            Text("No family members added yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        members.forEach { member ->
            val memberTotal = allocations.filter { it.memberId == member.memberId }.sumOf { it.allocatedAmountPaise }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(member.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(member.relationship + if (member.isHousehold) " • Shared household" else " • Individual")
                    Text("Allocated expenses: " + familyCurrency(memberTotal))
                    Text(if (member.isActive) "Active" else "Archived", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            name = member.displayName
                            relationship = member.relationship
                            sharedHousehold = member.isHousehold
                            editingId = member.memberId
                            message = ""
                        }) { Text("Edit") }
                        TextButton(onClick = {
                            scope.launch {
                                try {
                                    database.familyMemberDao().update(member.copy(isActive = !member.isActive, updatedAt = System.currentTimeMillis()))
                                    refreshKey++
                                } catch (e: Exception) {
                                    message = e.message ?: "Unable to change member status."
                                    error = true
                                }
                            }
                        }) { Text(if (member.isActive) "Archive" else "Restore") }
                    }
                }
            }
        }

        Text("Allocate a posted expense", style = MaterialTheme.typography.titleMedium)
        Text(
            "Select a payment voucher containing an expense. Allocate its complete expense amount. This is a family reporting split only; it does not post another journal entry.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = { menuExpanded = true }, modifier = Modifier.fillMaxWidth(), enabled = expenseOptions.isNotEmpty()) {
            Text(selectedExpense?.voucher?.voucherNumber ?: "Select expense voucher")
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            expenseOptions.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.voucher.voucherNumber + " • " + familyCurrency(option.amountPaise)) },
                    onClick = { selectedVoucherId = option.voucher.voucherId; menuExpanded = false }
                )
            }
        }

        if (selectedExpense != null) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(selectedExpense.voucher.narration, style = MaterialTheme.typography.titleSmall)
                    Text("Expense amount: " + familyCurrency(selectedExpense.amountPaise), style = MaterialTheme.typography.titleMedium)
                    if (activeMembers.isEmpty()) {
                        Text("Add an active family member before allocating expenses.")
                    } else {
                        activeMembers.forEach { member ->
                            OutlinedTextField(
                                value = splitInputs[member.memberId].orEmpty(),
                                onValueChange = { input -> splitInputs = splitInputs.toMutableMap().apply { put(member.memberId, input) } },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(member.displayName + " share (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true
                            )
                        }
                        val totalEntered = runCatching {
                            splitInputs.values.filter { it.isNotBlank() }.fold(0L) { total, value -> Math.addExact(total, parseFamilyAmount(value)) }
                        }.getOrNull()
                        Text(
                            "Allocated: " + (totalEntered?.let { familyCurrency(it) } ?: "Check amounts") + " / " + familyCurrency(selectedExpense.amountPaise),
                            color = if (totalEntered == selectedExpense.amountPaise) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                if (saving) return@Button
                                saving = true
                                scope.launch {
                                    try {
                                        val parts = activeMembers.mapNotNull { member ->
                                            val raw = splitInputs[member.memberId].orEmpty().trim()
                                            if (raw.isBlank()) null else {
                                                val amount = parseFamilyAmount(raw)
                                                require(amount >= 0L) { "Allocation cannot be negative." }
                                                if (amount == 0L) null else Pair(member, amount)
                                            }
                                        }
                                        FamilyExpenseAllocationValidator.validate(
                                            expenseAmountPaise = selectedExpense.amountPaise,
                                            shares = parts.map { part ->
                                                FamilyExpenseShare(
                                                    memberId = part.first.memberId,
                                                    amountPaise = part.second
                                                )
                                            }
                                        )
                                        val now = System.currentTimeMillis()
                                        val records = parts.map { part ->
                                            ExpenseAllocationEntity(
                                                allocationId = UUID.randomUUID().toString(),
                                                voucherId = selectedExpense.voucher.voucherId,
                                                memberId = part.first.memberId,
                                                allocatedAmountPaise = part.second,
                                                allocationType = if (part.first.isHousehold) "SHARED" else "INDIVIDUAL",
                                                createdAt = now
                                            )
                                        }
                                        database.withTransaction {
                                            database.expenseAllocationDao().deleteByVoucher(selectedExpense.voucher.voucherId)
                                            database.expenseAllocationDao().insertAll(records)
                                        }
                                        message = "Expense allocation saved. Accounting balances were not changed."
                                        error = false
                                        refreshKey++
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        message = e.message ?: "Unable to allocate expense."
                                        error = true
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(), enabled = !saving
                        ) { Text(if (saving) "Saving..." else "Save allocation") }
                    }
                }
            }
        } else {
            Text(
                if (expenseOptions.isEmpty()) "No posted expense vouchers available yet." else "Choose a voucher to split its expense across members.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (loading) Text("Loading family records...")
        if (message.isNotBlank()) Text(message, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    }
}

private fun parseFamilyAmount(value: String): Long =
    BigDecimal(value.trim()).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()

private fun familyAmount(value: Long): String = BigDecimal.valueOf(value, 2).toPlainString()

private fun familyCurrency(value: Long): String = "₹" + familyAmount(value)
