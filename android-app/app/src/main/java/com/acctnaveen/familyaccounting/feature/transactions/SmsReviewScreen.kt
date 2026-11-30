
package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.DraftTransactionPostingService
import com.acctnaveen.familyaccounting.domain.accounting.SmsBankAccountSetupService
import com.acctnaveen.familyaccounting.domain.accounting.MerchantCategoryRuleService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SmsReviewScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val database = remember {
        DatabaseProvider.getDatabase(context.applicationContext)
    }

    val draftDao = remember {
        database.draftTransactionDao()
    }

    val postingService = remember {
        DraftTransactionPostingService()
    }
    val bankAccountSetupService = remember {
        SmsBankAccountSetupService()
    }
    val merchantRuleService = remember {
        MerchantCategoryRuleService()
    }

    val pendingDrafts by draftDao.getPendingForReview().collectAsState(
        initial = emptyList()
    )

    var ledgers by remember {
        mutableStateOf<List<LedgerEntity>>(emptyList())
    }

    var loadingLedgers by remember {
        mutableStateOf(true)
    }

    var loadingError by remember {
        mutableStateOf("")
    }

    val selectedBankLedgers = remember {
        mutableStateMapOf<String, String>()
    }

    val selectedCategoryLedgers = remember {
        mutableStateMapOf<String, String>()
    }

    val actionMessages = remember {
        mutableStateMapOf<String, String>()
    }

    val processingDrafts = remember {
        mutableStateMapOf<String, Boolean>()
    }

    val selectedDraftIds = remember { mutableStateMapOf<String, Boolean>() }
    var bulkExpenseLedgerId by remember { mutableStateOf("") }
    var bulkIncomeLedgerId by remember { mutableStateOf("") }
    var bulkPosting by remember { mutableStateOf(false) }
    var bulkMessage by remember { mutableStateOf("") }

    LaunchedEffect(pendingDrafts, ledgers) {
        if (pendingDrafts.isEmpty() || ledgers.isEmpty()) return@LaunchedEffect

        // Load bank accounts once for the whole review list instead of
        // issuing one database query for every pending SMS draft.
        val bankAccounts = database.bankAccountDao().getAllForLookup()
        val accountsByBank = bankAccounts.groupBy {
            it.bankName.trim().lowercase(Locale.ROOT)
        }

        // Learn a category only from previously posted transactions. If the
        // same merchant has been posted to different categories, don't guess.
        val postedDrafts = database.draftTransactionDao().getPostedForCategoryLearning()
        val postedVoucherIds = postedDrafts.mapNotNull { it.postedVoucherId }.toSet()
        val entriesByVoucher = database.journalEntryDao().getAll()
            .filter { it.voucherId in postedVoucherIds }
            .groupBy { it.voucherId }
        val postedEntryIds = entriesByVoucher.values.flatten().map { it.entryId }
        val postedLines = if (postedEntryIds.isEmpty()) emptyList()
            else database.journalLineDao().getByEntryIds(postedEntryIds)
        val ledgerById = ledgers.associateBy { it.ledgerId }
        val learnedCategories = mutableMapOf<String, MutableSet<String>>()

        postedDrafts.forEach { posted ->
            val merchantKey = posted.merchantOrParty?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val categoryType = when (posted.direction.uppercase(Locale.ROOT)) {
                "DEBIT" -> "EXPENSE"
                "CREDIT" -> "INCOME"
                else -> ""
            }
            if (merchantKey.isBlank() || categoryType.isBlank()) return@forEach
            val entryIds = entriesByVoucher[posted.postedVoucherId].orEmpty().map { it.entryId }.toSet()
            val categoryIds = postedLines.asSequence()
                .filter { it.entryId in entryIds }
                .filter { ledgerById[it.ledgerId]?.accountType.equals(categoryType, ignoreCase = true) }
                .map { it.ledgerId }
                .toSet()
            if (categoryIds.size == 1) {
                val key = "$categoryType|$merchantKey"
                learnedCategories.getOrPut(key) { mutableSetOf() }.add(categoryIds.single())
            }
        }
        val activeAssetLedgerIds = ledgers.asSequence()
            .filter { it.accountType.equals("ASSET", ignoreCase = true) }
            .map { it.ledgerId }
            .toSet()

        pendingDrafts.forEach { draft ->
            if (selectedCategoryLedgers[draft.draftId].isNullOrBlank()) {
                val merchantKey = draft.merchantOrParty?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val categoryType = when (draft.direction.uppercase(Locale.ROOT)) {
                    "DEBIT" -> "EXPENSE"
                    "CREDIT" -> "INCOME"
                    else -> ""
                }
                val savedRuleLedgerId = merchantRuleService.applyEnabledRule(
                    database = database,
                    merchantName = draft.merchantOrParty,
                    direction = draft.direction
                )
                val learned = if (merchantKey.isBlank() || categoryType.isBlank()) null
                    else learnedCategories["$categoryType|$merchantKey"]?.singleOrNull()
                val suggestedLedger = (savedRuleLedgerId ?: learned)?.let { ledgerById[it] }
                if (
                    suggestedLedger != null &&
                    suggestedLedger.isActive &&
                    suggestedLedger.accountType.equals(categoryType, ignoreCase = true)
                ) {
                    selectedCategoryLedgers[draft.draftId] = suggestedLedger.ledgerId
                    actionMessages[draft.draftId] = if (savedRuleLedgerId != null) {
                        "Saved merchant rule applied. Please verify before posting."
                    } else {
                        "Category suggested from your previous posted transactions. Please verify before posting."
                    }
                }
            }

            if (
                selectedBankLedgers[draft.draftId].isNullOrBlank() &&
                !draft.bankName.isNullOrBlank()
            ) {
                val accountsForBank = accountsByBank[draft.bankName.trim().lowercase(Locale.ROOT)].orEmpty()
                val matchedAccount = if (!draft.accountLast4.isNullOrBlank()) {
                    accountsForBank.firstOrNull {
                        it.accountLast4 == draft.accountLast4
                    }
                } else {
                    // If the bank SMS omits account digits, only auto-select
                    // when exactly one account exists for that bank.
                    accountsForBank.singleOrNull()
                }
                val linkedLedgerId = matchedAccount?.ledgerId
                if (
                    !linkedLedgerId.isNullOrBlank() &&
                    linkedLedgerId in activeAssetLedgerIds
                ) {
                    selectedBankLedgers[draft.draftId] = linkedLedgerId
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            ledgers = database.ledgerDao()
                .getAll()
                .filter { it.isActive }
                .sortedBy { it.ledgerName.lowercase() }

            if (ledgers.isEmpty()) {
                loadingError =
                    "No active ledgers found. Create accounts first."
            }
        } catch (exception: Exception) {
            loadingError = exception.message
                ?: "Unable to load accounts."
        } finally {
            loadingLedgers = false
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "SMS Transaction Review",
                style = MaterialTheme.typography.headlineSmall
            )
        }

        item {
            Text(
                text = "Review imported bank SMS transactions before adding them to your accounts.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Pending Review",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = pendingDrafts.size.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (loadingLedgers) {
            item { Text("Loading accounts...") }
        }

        if (loadingError.isNotBlank()) {
            item {
                Text(
                    text = loadingError,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (pendingDrafts.isNotEmpty() && !loadingLedgers) {
            item {
                val expenseLedgers = ledgers.filter { it.accountType.equals("EXPENSE", true) }
                val incomeLedgers = ledgers.filter { it.accountType.equals("INCOME", true) }
                val selectedIds = selectedDraftIds.filterValues { it }.keys
                val selectedDrafts = pendingDrafts.filter { it.draftId in selectedIds }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Bulk SMS posting", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Select multiple SMS entries below. Bank ledgers are matched from each SMS bank account; choose a common expense or income ledger for the selected entries.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Each SMS will use its own saved bank-account mapping. Create/link any missing bank account on its transaction card before bulk posting.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("Common expense category")
                        LedgerDropdown(
                            ledgers = expenseLedgers,
                            selectedLedgerId = bulkExpenseLedgerId,
                            placeholder = "Select expense ledger",
                            onSelected = { bulkExpenseLedgerId = it }
                        )
                        Text("Common income category")
                        LedgerDropdown(
                            ledgers = incomeLedgers,
                            selectedLedgerId = bulkIncomeLedgerId,
                            placeholder = "Select income ledger",
                            onSelected = { bulkIncomeLedgerId = it }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    pendingDrafts.filter {
                                        it.direction.equals("DEBIT", true) ||
                                            it.direction.equals("CREDIT", true)
                                    }.forEach { selectedDraftIds[it.draftId] = true }
                                }
                            ) { Text("Select all eligible") }
                            TextButton(onClick = { selectedDraftIds.clear() }) {
                                Text("Clear selection")
                            }
                        }
                        Text("Selected: ${selectedDrafts.size}")
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !bulkPosting && selectedDrafts.isNotEmpty() &&
                                selectedDrafts.all { draft ->
                                    !selectedBankLedgers[draft.draftId].isNullOrBlank() &&
                                        if (draft.direction.equals("DEBIT", true)) {
                                            bulkExpenseLedgerId.isNotBlank()
                                        } else {
                                            bulkIncomeLedgerId.isNotBlank()
                                        }
                                },
                            onClick = {
                                bulkPosting = true
                                bulkMessage = ""
                                scope.launch {
                                    var posted = 0
                                    val failures = mutableListOf<String>()
                                    try {
                                        selectedDrafts.forEach { draft ->
                                            val bankId = selectedBankLedgers[draft.draftId].orEmpty()
                                            val categoryId = if (draft.direction.equals("DEBIT", true)) {
                                                bulkExpenseLedgerId
                                            } else {
                                                bulkIncomeLedgerId
                                            }
                                            processingDrafts[draft.draftId] = true
                                            val result = postingService.postDraft(
                                                context = context,
                                                draftId = draft.draftId,
                                                bankLedgerId = bankId,
                                                categoryLedgerId = categoryId
                                            )
                                            if (result.success) {
                                                posted++
                                                selectedDraftIds.remove(draft.draftId)
                                            } else {
                                                failures.add("${draft.merchantOrParty ?: draft.narration}: ${result.message}")
                                            }
                                            processingDrafts[draft.draftId] = false
                                        }
                                        bulkMessage = buildString {
                                            append("Posted $posted of ${selectedDrafts.size} selected SMS transactions.")
                                            if (failures.isNotEmpty()) {
                                                append(" ${failures.size} need review: ")
                                                append(failures.take(3).joinToString(" | "))
                                            }
                                        }
                                    } catch (exception: CancellationException) {
                                        throw exception
                                    } catch (exception: Exception) {
                                        bulkMessage = exception.message ?: "Bulk posting stopped. Check each remaining draft."
                                    } finally {
                                        bulkPosting = false
                                        processingDrafts.keys.toList().forEach { processingDrafts[it] = false }
                                    }
                                }
                            }
                        ) {
                            Text(if (bulkPosting) "Posting selected..." else "Post selected SMS transactions")
                        }
                        if (bulkMessage.isNotBlank()) {
                            Text(bulkMessage, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        if (!loadingLedgers && pendingDrafts.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "No pending SMS transactions",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "New imported SMS transactions will appear here for review."
                        )
                    }
                }
            }
        }

        items(
            items = pendingDrafts,
            key = { it.draftId }
        ) { draft ->

            val direction = draft.direction.uppercase()

            val bankLedgers = ledgers.filter {
                it.accountType.equals("ASSET", ignoreCase = true)
            }

            val expectedCategoryType = when (direction) {
                "DEBIT" -> "EXPENSE"
                "CREDIT" -> "INCOME"
                else -> ""
            }

            val categoryLedgers = ledgers.filter {
                it.accountType.equals(
                    expectedCategoryType,
                    ignoreCase = true
                )
            }

            val selectedBank =
                selectedBankLedgers[draft.draftId].orEmpty()

            val selectedCategory =
                selectedCategoryLedgers[draft.draftId].orEmpty()

            val isProcessing =
                processingDrafts[draft.draftId] == true

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(
                        checked = selectedDraftIds[draft.draftId] == true,
                        onCheckedChange = { checked ->
                            if (checked) selectedDraftIds[draft.draftId] = true
                            else selectedDraftIds.remove(draft.draftId)
                        },
                        enabled = draft.direction.equals("DEBIT", true) ||
                            draft.direction.equals("CREDIT", true)
                    )
                    Text("Include in bulk posting", modifier = Modifier.padding(top = 12.dp))
                }
                SmsDraftCard(
                draft = draft,
                bankLedgers = bankLedgers,
                categoryLedgers = categoryLedgers,
                selectedBankLedgerId = selectedBank,
                selectedCategoryLedgerId = selectedCategory,
                isProcessing = isProcessing,
                actionMessage = actionMessages[draft.draftId].orEmpty(),
                onSaveDraft = { amountPaise, party, narration ->
                    if (amountPaise <= 0L || narration.isBlank()) {
                        actionMessages[draft.draftId] = "Enter a valid amount and narration."
                    } else {
                        processingDrafts[draft.draftId] = true
                        scope.launch {
                            try {
                                val current = draftDao.getById(draft.draftId)
                                if (current == null || current.status == "POSTED") {
                                    actionMessages[draft.draftId] = "This draft can no longer be edited."
                                } else {
                                    draftDao.update(
                                        current.copy(
                                            amountPaise = amountPaise,
                                            merchantOrParty = party.trim().ifBlank { null },
                                            narration = narration.trim(),
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                    actionMessages[draft.draftId] = "Draft details saved. Original SMS is unchanged."
                                }
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                actionMessages[draft.draftId] = exception.message ?: "Unable to update draft."
                            } finally {
                                processingDrafts[draft.draftId] = false
                            }
                        }
                    }
                },
                onBankSelected = { ledgerId ->
                    selectedBankLedgers[draft.draftId] = ledgerId
                    actionMessages.remove(draft.draftId)
                },
                onCategorySelected = { ledgerId ->
                    selectedCategoryLedgers[draft.draftId] = ledgerId
                    actionMessages.remove(draft.draftId)
                },
                onSaveCategoryRule = {
                    val merchant = draft.merchantOrParty.orEmpty()
                    val categoryId = selectedCategoryLedgers[draft.draftId].orEmpty()
                    processingDrafts[draft.draftId] = true
                    scope.launch {
                        try {
                            val result = merchantRuleService.saveRule(
                                database = database,
                                merchantName = merchant,
                                direction = draft.direction,
                                categoryLedgerId = categoryId
                            )
                            actionMessages[draft.draftId] = result.message
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            actionMessages[draft.draftId] = exception.message
                                ?: "Unable to save merchant automation rule."
                        } finally {
                            processingDrafts[draft.draftId] = false
                        }
                    }
                },
                onCreateBankAccount = { accountLast4 ->
                    processingDrafts[draft.draftId] = true
                    actionMessages.remove(draft.draftId)
                    scope.launch {
                        try {
                            val bankName = draft.bankName.orEmpty()
                            val result = bankAccountSetupService.createOrLink(
                                database = database,
                                bankName = bankName,
                                accountLast4 = accountLast4
                            )
                            ledgers = database.ledgerDao().getAll()
                                .filter { it.isActive }
                                .sortedBy { it.ledgerName.lowercase() }
                            selectedBankLedgers[draft.draftId] = result.ledger.ledgerId
                            val setupMessage = if (result.createdAccount || result.createdLedger) {
                                "${result.account.bankName} account ending ${result.account.accountLast4} created and linked."
                            } else {
                                "Existing ${result.account.bankName} account found and linked."
                            }
                            val categoryId = selectedCategoryLedgers[draft.draftId].orEmpty()
                            if (categoryId.isNotBlank()) {
                                val posted = postingService.postDraft(
                                    context = context,
                                    draftId = draft.draftId,
                                    bankLedgerId = result.ledger.ledgerId,
                                    categoryLedgerId = categoryId
                                )
                                actionMessages[draft.draftId] = "$setupMessage ${posted.message} Future SMS from this bank account will use the saved ledger."
                            } else {
                                actionMessages[draft.draftId] = "$setupMessage Select an income/expense category and post the voucher. Future SMS from this bank account will select this ledger automatically."
                            }
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            actionMessages[draft.draftId] = exception.message
                                ?: "Unable to create or link the bank account."
                        } finally {
                            processingDrafts[draft.draftId] = false
                        }
                    }
                },
                onPost = {

                    if (selectedBank.isBlank()) {
                        actionMessages[draft.draftId] =
                            "Please select a bank account."
                        return@SmsDraftCard
                    }

                    if (selectedCategory.isBlank()) {
                        actionMessages[draft.draftId] =
                            "Please select an income or expense category."
                        return@SmsDraftCard
                    }

                    processingDrafts[draft.draftId] = true
                    actionMessages.remove(draft.draftId)

                    scope.launch {
                        try {
                            val result = postingService.postDraft(
                                context = context,
                                draftId = draft.draftId,
                                bankLedgerId = selectedBank,
                                categoryLedgerId = selectedCategory
                            )

                            actionMessages[draft.draftId] =
                                result.message

                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            actionMessages[draft.draftId] =
                                exception.message
                                    ?: "Unable to post transaction."
                        } finally {
                            processingDrafts[draft.draftId] = false
                        }
                    }
                },
                onIgnore = {
                    processingDrafts[draft.draftId] = true
                    actionMessages.remove(draft.draftId)

                    scope.launch {
                        try {
                            val result = postingService.ignoreDraft(
                                context = context,
                                draftId = draft.draftId
                            )

                            actionMessages[draft.draftId] =
                                result.message

                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            actionMessages[draft.draftId] =
                                exception.message
                                    ?: "Unable to ignore transaction."
                        } finally {
                            processingDrafts[draft.draftId] = false
                        }
                    }
                }
                )
            }
        }
    }
}

@Composable
private fun SmsDraftCard(
    draft: DraftTransactionEntity,
    bankLedgers: List<LedgerEntity>,
    categoryLedgers: List<LedgerEntity>,
    selectedBankLedgerId: String,
    selectedCategoryLedgerId: String,
    isProcessing: Boolean,
    actionMessage: String,
    onSaveDraft: (Long, String, String) -> Unit,
    onBankSelected: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onSaveCategoryRule: () -> Unit,
    onCreateBankAccount: (String) -> Unit,
    onPost: () -> Unit,
    onIgnore: () -> Unit
) {

    val direction = draft.direction.uppercase()

    val directionLabel = when (direction) {
        "DEBIT" -> "Money Out / Expense"
        "CREDIT" -> "Money In / Income"
        "REFUND" -> "Refund - Manual Review Required"
        "REVERSAL" -> "Reversal - Manual Review Required"
        "TRANSFER" -> "Own Account Transfer - Manual Review Required"
        else -> "Unknown - Manual Review Required"
    }

    val directionColor = when (direction) {
        "DEBIT", "CREDIT" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }

    val canPost = direction == "DEBIT" || direction == "CREDIT"

    var editedAmount by remember(draft.draftId) {
        mutableStateOf(BigDecimal.valueOf(draft.amountPaise, 2).toPlainString())
    }
    var editedParty by remember(draft.draftId) {
        mutableStateOf(draft.merchantOrParty.orEmpty())
    }
    var editedNarration by remember(draft.draftId) {
        mutableStateOf(draft.narration)
    }
    var showCreateBankDialog by remember(draft.draftId) { mutableStateOf(false) }
    var accountLast4Input by remember(draft.draftId) {
        mutableStateOf(draft.accountLast4.orEmpty())
    }

    val editedAmountPaise = runCatching {
        BigDecimal(editedAmount.trim())
            .setScale(2, java.math.RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact()
    }.getOrNull()

    val amount = BigDecimal.valueOf(
        draft.amountPaise,
        2
    ).toPlainString()

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = directionLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = directionColor
                )

                Text(
                    text = "₹$amount",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            DraftDetailRow(
                label = "Date",
                value = formatSmsDate(draft.transactionDate)
            )

            DraftDetailRow(
                label = "Bank",
                value = draft.bankName ?: "Not identified"
            )

            DraftDetailRow(
                label = "Party / Merchant",
                value = draft.merchantOrParty ?: "Not identified"
            )

            DraftDetailRow(
                label = "Reference",
                value = draft.transactionReference ?: "Not available"
            )

            DraftDetailRow(
                label = "Payment Mode",
                value = draft.sourceType
            )

            DraftDetailRow(
                label = "Confidence",
                value = "${draft.confidenceScore}%"
            )

            if (!draft.accountLast4.isNullOrBlank()) {
                DraftDetailRow(
                    label = "Account",
                    value = "XXXX${draft.accountLast4}"
                )
            }

            Text(
                text = "Original SMS",
                style = MaterialTheme.typography.titleSmall
            )

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = draft.originalMessage
                        ?: "Original SMS not available.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text("Correct extracted details before posting", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = editedAmount,
                onValueChange = { editedAmount = it },
                label = { Text("Transaction amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = editedParty,
                onValueChange = { editedParty = it },
                label = { Text("Party / Merchant") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = editedNarration,
                onValueChange = { editedNarration = it },
                label = { Text("Narration") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    editedAmountPaise?.let {
                        onSaveDraft(it, editedParty, editedNarration)
                    }
                },
                enabled = !isProcessing && editedAmountPaise != null &&
                    editedAmountPaise > 0L && editedNarration.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Draft Corrections")
            }

            Text(
                text = "Select Bank Account",
                style = MaterialTheme.typography.titleSmall
            )

            LedgerDropdown(
                ledgers = bankLedgers,
                selectedLedgerId = selectedBankLedgerId,
                placeholder = "Select bank / cash account",
                onSelected = onBankSelected
            )

            if (showCreateBankDialog) {
                AlertDialog(
                    onDismissRequest = { showCreateBankDialog = false },
                    title = { Text("Create bank account?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "${draft.bankName} was identified from this SMS. Confirm to create a Savings Bank Account ledger and save this bank mapping for future transactions."
                            )
                            OutlinedTextField(
                                value = accountLast4Input,
                                onValueChange = { value ->
                                    accountLast4Input = value.filter(Char::isDigit).take(4)
                                },
                                label = { Text("Last 4 digits of account") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "Only the last four digits will be stored. No full account number is required.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showCreateBankDialog = false
                                onCreateBankAccount(accountLast4Input)
                            },
                            enabled = accountLast4Input.length == 4 && !isProcessing
                        ) { Text("Create and link") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showCreateBankDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            if (direction == "DEBIT" || direction == "CREDIT") {
                Text(
                    text = if (direction == "DEBIT") {
                        "Select Expense Category"
                    } else {
                        "Select Income Category"
                    },
                    style = MaterialTheme.typography.titleSmall
                )
            } else {
                Text(
                    text = "Category selection is disabled for this transaction type. Verify it manually before posting.",
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (direction == "DEBIT" || direction == "CREDIT") {
                LedgerDropdown(
                    ledgers = categoryLedgers,
                    selectedLedgerId = selectedCategoryLedgerId,
                    placeholder = "Select category",
                    onSelected = onCategorySelected
                )
                OutlinedButton(
                    onClick = onSaveCategoryRule,
                    enabled = !isProcessing &&
                        selectedCategoryLedgerId.isNotBlank() &&
                        !draft.merchantOrParty.isNullOrBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Remember this category for this merchant")
                }
                Text(
                    "Saved rules will preselect this category for future matching SMS. Posting still requires your approval.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "Posting Preview",
                style = MaterialTheme.typography.titleSmall
            )

            if (direction == "DEBIT") {
                Text("Debit: Selected Expense Ledger  ₹$amount")
                Text("Credit: Selected Bank Ledger  ₹$amount")
            } else if (direction == "CREDIT") {
                Text("Debit: Selected Bank Ledger  ₹$amount")
                Text("Credit: Selected Income Ledger  ₹$amount")
            } else {
                Text(
                    text = "This transaction cannot be posted automatically. Review its classification first.",
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (actionMessage.isNotBlank()) {
                Text(
                    text = actionMessage,
                    color = if (
                        actionMessage.contains(
                            "successfully",
                            ignoreCase = true
                        ) ||
                        actionMessage.contains(
                            "already ignored",
                            ignoreCase = true
                        )
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }

            Button(
                onClick = {
                    if (selectedBankLedgerId.isBlank() && !draft.bankName.isNullOrBlank()) {
                        accountLast4Input = draft.accountLast4.orEmpty()
                        showCreateBankDialog = true
                    } else {
                        onPost()
                    }
                },
                enabled = !isProcessing &&
                    canPost &&
                    bankLedgers.isNotEmpty() &&
                    categoryLedgers.isNotEmpty() &&
                    (selectedBankLedgerId.isNotBlank() || !draft.bankName.isNullOrBlank()) &&
                    selectedCategoryLedgerId.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isProcessing) {
                        "Processing..."
                    } else if (selectedBankLedgerId.isBlank() && !draft.bankName.isNullOrBlank()) {
                        "Create bank account and Post Voucher"
                    } else {
                        "Approve and Post Voucher"
                    }
                )
            }

            TextButton(
                onClick = onIgnore,
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Ignore This SMS")
            }
        }
    }
}

@Composable
private fun LedgerDropdown(
    ledgers: List<LedgerEntity>,
    selectedLedgerId: String,
    placeholder: String,
    onSelected: (String) -> Unit
) {

    var expanded by remember {
        mutableStateOf(false)
    }

    val selectedLedger = ledgers.firstOrNull {
        it.ledgerId == selectedLedgerId
    }

    Column {
        OutlinedButton(
            onClick = {
                expanded = true
            },
            enabled = ledgers.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                selectedLedger?.let {
                    "${it.ledgerName} (${it.accountType})"
                } ?: if (ledgers.isEmpty()) {
                    "No matching accounts available"
                } else {
                    placeholder
                }
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
            }
        ) {
            ledgers.forEach { ledger ->
                DropdownMenuItem(
                    text = {
                        Text(
                            "${ledger.ledgerName} (${ledger.accountType})"
                        )
                    },
                    onClick = {
                        onSelected(ledger.ledgerId)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DraftDetailRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall
        )

        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun formatSmsDate(value: Long): String {
    return try {
        Instant.ofEpochMilli(value)
            .atZone(ZoneId.systemDefault())
            .format(
                DateTimeFormatter.ofPattern("dd-MMM-yyyy, hh:mm a")
            )
    } catch (_: Exception) {
        "Invalid date"
    }
}
