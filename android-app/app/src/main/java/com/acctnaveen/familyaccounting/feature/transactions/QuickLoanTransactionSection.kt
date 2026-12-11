package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.VoucherPostingService
import com.acctnaveen.familyaccounting.domain.accounting.VoucherType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID

private enum class PersonalLoanAction(val label: String) {
    GIVEN("Loan given"),
    RECEIVED("Loan received"),
    RECOVERY("Loan recovery"),
    REPAYMENT("Loan repayment")
}

/** Simple-mode personal lending entry. Principal never enters income or expense. */
@Composable
fun QuickLoanTransactionSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }
    val postingService = remember { VoucherPostingService() }

    var action by remember { mutableStateOf(PersonalLoanAction.GIVEN) }
    var ledgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var loans by remember { mutableStateOf<List<PersonalLoanAccountEntity>>(emptyList()) }
    var bankId by remember { mutableStateOf("") }
    var loanLedgerId by remember { mutableStateOf("") }
    var selectedLoanId by remember { mutableStateOf("") }
    var partyName by remember { mutableStateOf("") }
    var transactionDate by remember { mutableStateOf(LocalDate.now(IndianDateTime.zone).toString()) }
    var amount by remember { mutableStateOf("") }
    var narration by remember { mutableStateOf("") }
    var voucherBookName by remember { mutableStateOf("Family Personal Accounts") }
    var referenceNumber by remember { mutableStateOf("") }
    var referenceDate by remember { mutableStateOf("") }
    var bankReference by remember { mutableStateOf("") }
    var preparedBy by remember { mutableStateOf("") }
    var approvedBy by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var bankMenu by remember { mutableStateOf(false) }
    var loanLedgerMenu by remember { mutableStateOf(false) }
    var loanMenu by remember { mutableStateOf(false) }

    LaunchedEffect(database) {
        try {
            val loaded = withContext(Dispatchers.IO) {
                val all = database.ledgerDao().getAll().filter { it.isActive }
                val parentIds = all.mapNotNull { it.parentLedgerId }.toSet()
                all.filter { it.ledgerId !in parentIds }
            }
            ledgers = loaded
            loans = database.personalLoanAccountDao().observeAll().first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = e.message ?: "Unable to load loan and bank accounts."
        } finally {
            loading = false
        }
    }

    val bankAccounts = ledgers.filter {
        AccountingRules.groupOf(it) == com.acctnaveen.familyaccounting.domain.accounting.AccountGroup.ASSET &&
            AccountingRules.subTypeOf(it) in setOf(AccountSubType.BANK, AccountSubType.CASH, AccountSubType.WALLET)
    }
    val expectedLoanType = if (action == PersonalLoanAction.GIVEN || action == PersonalLoanAction.RECOVERY) "ASSET" else "LIABILITY"
    val loanLedgers = ledgers.filter {
        it.accountType == expectedLoanType &&
            (it.ledgerName.contains("loan", true) ||
             it.ledgerName.contains("receivable", true) ||
             it.ledgerName.contains("borrowed", true) ||
             it.ledgerName.contains("advance", true))
    }
    val activeLoans = loans.filter {
        it.status == "ACTIVE" && !it.linkedLedgerId.isNullOrBlank() &&
            when (action) {
                PersonalLoanAction.RECOVERY -> it.loanDirection == "GIVEN"
                PersonalLoanAction.REPAYMENT -> it.loanDirection == "TAKEN"
                else -> false
            }
    }
    val selectedLoan = activeLoans.firstOrNull { it.loanId == selectedLoanId }
    val selectedLoanLedger = loanLedgers.firstOrNull { it.ledgerId == loanLedgerId }
    val selectedBank = bankAccounts.firstOrNull { it.ledgerId == bankId }
    val amountPaise = runCatching {
        BigDecimal(amount.trim()).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
    }.getOrNull()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Loans & money lent to people", style = MaterialTheme.typography.titleMedium)
            Text(
                "Record money lent or borrowed, then record its return here. Loan principal is not income or an expense.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PersonalLoanAction.values().take(2).forEach { option ->
                        FilterChip(
                            selected = action == option,
                            onClick = {
                                action = option
                                selectedLoanId = ""
                                loanLedgerId = ""
                                message = ""
                            },
                            label = { Text(option.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PersonalLoanAction.values().drop(2).forEach { option ->
                        FilterChip(
                            selected = action == option,
                            onClick = {
                                action = option
                                selectedLoanId = ""
                                loanLedgerId = ""
                                message = ""
                            },
                            label = { Text(option.label) }
                        )
                    }
                }
            }

            if (action == PersonalLoanAction.GIVEN || action == PersonalLoanAction.RECEIVED) {
                OutlinedTextField(
                    value = partyName,
                    onValueChange = { partyName = it; message = "" },
                    label = { Text(if (action == PersonalLoanAction.GIVEN) "Friend / borrower name" else "Person / lender name") },
                    placeholder = { Text("Enter person's name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { loanLedgerMenu = true },
                    enabled = !loading && loanLedgers.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(selectedLoanLedger?.ledgerName ?: if (expectedLoanType == "ASSET") "Select loan receivable account" else "Select loan payable account")
                }
                DropdownMenu(expanded = loanLedgerMenu, onDismissRequest = { loanLedgerMenu = false }) {
                    loanLedgers.forEach { ledger ->
                        DropdownMenuItem(
                            text = { Text(ledger.ledgerName) },
                            onClick = { loanLedgerId = ledger.ledgerId; loanLedgerMenu = false; message = "" }
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { loanMenu = true },
                    enabled = !loading && activeLoans.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(selectedLoan?.let {
                        it.partyName + " • outstanding ₹" + BigDecimal.valueOf(it.outstandingPaise, 2).toPlainString()
                    } ?: if (activeLoans.isEmpty()) "No active linked loans found" else "Select person / loan")
                }
                DropdownMenu(expanded = loanMenu, onDismissRequest = { loanMenu = false }) {
                    activeLoans.forEach { loan ->
                        DropdownMenuItem(
                            text = {
                                Text(loan.partyName + " • ₹" + BigDecimal.valueOf(loan.outstandingPaise, 2).toPlainString())
                            },
                            onClick = {
                                selectedLoanId = loan.loanId
                                loanLedgerId = loan.linkedLedgerId.orEmpty()
                                loanMenu = false
                                message = ""
                            }
                        )
                    }
                }
                Text(
                    "Choose an existing loan record. The amount cannot exceed its outstanding principal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = { bankMenu = true },
                enabled = !loading && bankAccounts.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedBank?.ledgerName ?: "Select bank / cash account")
            }
            DropdownMenu(expanded = bankMenu, onDismissRequest = { bankMenu = false }) {
                bankAccounts.forEach { ledger ->
                    DropdownMenuItem(
                        text = { Text(ledger.ledgerName) },
                        onClick = { bankId = ledger.ledgerId; bankMenu = false; message = "" }
                    )
                }
            }

            OutlinedTextField(
                value = transactionDate,
                onValueChange = { transactionDate = it; message = "" },
                label = { Text("Transaction date (YYYY-MM-DD)") },
                supportingText = { Text("The selected date determines the voucher number and financial year.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it; message = "" },
                label = { Text("Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = narration,
                onValueChange = { narration = it },
                label = { Text("Description (optional)") },
                placeholder = { Text("Short-term loan / repayment") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            VoucherMetadataFields(
                bookName = voucherBookName, onBookNameChange = { voucherBookName = it },
                referenceNumber = referenceNumber, onReferenceNumberChange = { referenceNumber = it },
                referenceDate = referenceDate, onReferenceDateChange = { referenceDate = it },
                bankReference = bankReference, onBankReferenceChange = { bankReference = it },
                preparedBy = preparedBy, onPreparedByChange = { preparedBy = it },
                approvedBy = approvedBy, onApprovedByChange = { approvedBy = it }
            )

            val debitCredit = when (action) {
                PersonalLoanAction.GIVEN -> "Dr Loan Receivable  •  Cr Bank / Cash"
                PersonalLoanAction.RECEIVED -> "Dr Bank / Cash  •  Cr Loan Payable"
                PersonalLoanAction.RECOVERY -> "Dr Bank / Cash  •  Cr Loan Receivable"
                PersonalLoanAction.REPAYMENT -> "Dr Loan Payable  •  Cr Bank / Cash"
            }
            Text(debitCredit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)

            Button(
                onClick = {
                    val validAmount = amountPaise
                    val party = if (action == PersonalLoanAction.GIVEN || action == PersonalLoanAction.RECEIVED) partyName.trim()
                        else selectedLoan?.partyName.orEmpty()
                    val selectedDate = runCatching { LocalDate.parse(transactionDate.trim()) }.getOrNull()
                    if (validAmount == null || validAmount <= 0L) {
                        message = "Enter a valid amount with up to two decimal places."
                    } else if (selectedDate == null) {
                        message = "Enter a valid transaction date in YYYY-MM-DD format."
                    } else if (selectedBank == null) {
                        message = "Select the bank or cash account."
                    } else if ((action == PersonalLoanAction.GIVEN || action == PersonalLoanAction.RECEIVED) && (party.isBlank() || selectedLoanLedger == null)) {
                        message = "Enter the person's name and select the correct loan ledger."
                    } else if ((action == PersonalLoanAction.RECOVERY || action == PersonalLoanAction.REPAYMENT) && selectedLoan == null) {
                        message = "Select an active loan from the list."
                    } else if (selectedLoan != null && validAmount > selectedLoan.outstandingPaise) {
                        message = "Amount is greater than the outstanding loan principal."
                    } else {
                        saving = true
                        message = ""
                        scope.launch {
                            try {
                                val dateMillis = IndianDateTime.startOfDay(selectedDate)
                                val entryId = UUID.randomUUID().toString()
                                val voucherId = UUID.randomUUID().toString()
                                val loanLedger = selectedLoan?.linkedLedgerId?.let { id -> ledgers.firstOrNull { it.ledgerId == id } }
                                    ?: selectedLoanLedger
                                    ?: error("The selected loan ledger is missing.")
                                val lines = when (action) {
                                    PersonalLoanAction.GIVEN -> listOf(
                                        JournalLineEntity(UUID.randomUUID().toString(), entryId, loanLedger.ledgerId, validAmount, 0L),
                                        JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedBank.ledgerId, 0L, validAmount)
                                    )
                                    PersonalLoanAction.RECEIVED -> listOf(
                                        JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedBank.ledgerId, validAmount, 0L),
                                        JournalLineEntity(UUID.randomUUID().toString(), entryId, loanLedger.ledgerId, 0L, validAmount)
                                    )
                                    PersonalLoanAction.RECOVERY -> listOf(
                                        JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedBank.ledgerId, validAmount, 0L),
                                        JournalLineEntity(UUID.randomUUID().toString(), entryId, loanLedger.ledgerId, 0L, validAmount)
                                    )
                                    PersonalLoanAction.REPAYMENT -> listOf(
                                        JournalLineEntity(UUID.randomUUID().toString(), entryId, loanLedger.ledgerId, validAmount, 0L),
                                        JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedBank.ledgerId, 0L, validAmount)
                                    )
                                }
                                val voucher = VoucherEntity(
                                    voucherId = voucherId,
                                    voucherNumber = "",
                                    voucherType = when (action) {
                                        PersonalLoanAction.GIVEN, PersonalLoanAction.REPAYMENT -> VoucherType.PAYMENT.name
                                        PersonalLoanAction.RECEIVED, PersonalLoanAction.RECOVERY -> VoucherType.RECEIPT.name
                                    },
                                    voucherDate = dateMillis,
                                    narration = narration.trim().ifBlank { action.label + " - " + party },
                                    externalReference = bankReference.trim().ifBlank { null },
                                    referenceNumber = referenceNumber.trim().ifBlank { null },
                                    referenceDate = referenceDate.trim().takeIf { it.isNotBlank() }?.let { IndianDateTime.startOfDay(LocalDate.parse(it)) },
                                    bookName = voucherBookName.trim().ifBlank { null },
                                    preparedBy = preparedBy.trim().ifBlank { null },
                                    approvedBy = approvedBy.trim().ifBlank { null }
                                )
                                val entry = JournalEntryEntity(entryId = entryId, voucherId = voucherId, postingDate = dateMillis)
                                val result = postingService.postVoucher(context, voucher, entry, lines) { txDatabase ->
                                    val loanDao = txDatabase.personalLoanAccountDao()
                                    val now = System.currentTimeMillis()
                                    when (action) {
                                        PersonalLoanAction.GIVEN, PersonalLoanAction.RECEIVED -> {
                                            val direction = if (action == PersonalLoanAction.GIVEN) "GIVEN" else "TAKEN"
                                            val existing = loanDao.findActiveByLedgerIdAndPartyName(loanLedger.ledgerId, party)
                                            if (existing == null) {
                                                loanDao.insert(PersonalLoanAccountEntity(
                                                    loanId = UUID.randomUUID().toString(),
                                                    partyName = party,
                                                    loanDirection = direction,
                                                    principalPaise = validAmount,
                                                    outstandingPaise = validAmount,
                                                    startDate = dateMillis,
                                                    linkedLedgerId = loanLedger.ledgerId,
                                                    notes = narration.trim().ifBlank { null },
                                                    createdAt = now,
                                                    updatedAt = now
                                                ))
                                            } else {
                                                require(existing.loanDirection == direction) { "Existing loan direction does not match." }
                                                loanDao.update(existing.copy(
                                                    principalPaise = Math.addExact(existing.principalPaise, validAmount),
                                                    outstandingPaise = Math.addExact(existing.outstandingPaise, validAmount),
                                                    updatedAt = now
                                                ))
                                            }
                                        }
                                        PersonalLoanAction.RECOVERY, PersonalLoanAction.REPAYMENT -> {
                                            val loan = loanDao.getById(selectedLoan!!.loanId)
                                                ?: error("Selected loan record no longer exists.")
                                            val expectedDirection = if (action == PersonalLoanAction.RECOVERY) "GIVEN" else "TAKEN"
                                            require(loan.loanDirection == expectedDirection && loan.linkedLedgerId == loanLedger.ledgerId) {
                                                "Selected loan no longer matches this transaction."
                                            }
                                            require(validAmount <= loan.outstandingPaise) { "Amount exceeds the current outstanding principal." }
                                            val remaining = Math.subtractExact(loan.outstandingPaise, validAmount)
                                            loanDao.update(loan.copy(
                                                outstandingPaise = remaining,
                                                status = if (remaining == 0L) "SETTLED" else "ACTIVE",
                                                updatedAt = now
                                            ))
                                        }
                                    }
                                }
                                if (!result.success) {
                                    message = result.message
                                } else {
                                    loans = database.personalLoanAccountDao().observeAll().first()
                                    amount = ""
                                    narration = ""
                                    partyName = ""
                                    selectedLoanId = ""
                                    loanLedgerId = ""
                                    message = result.message + " Loan register updated."
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                message = "Loan transaction was not saved: " + (e.message ?: "Please review the selected accounts and try again.")
                            } finally {
                                saving = false
                            }
                        }
                    }
                },
                enabled = !loading && !saving && bankAccounts.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (saving) "Saving..." else "Save " + action.label)
            }
            if (message.isNotBlank()) {
                Text(
                    message,
                    color = if (message.contains("success", true) || message.contains("posted", true) || message.contains("updated", true))
                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            Text(
                "Loan principal is recorded on the Balance Sheet, not in income or expenses. Interest must be entered separately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
