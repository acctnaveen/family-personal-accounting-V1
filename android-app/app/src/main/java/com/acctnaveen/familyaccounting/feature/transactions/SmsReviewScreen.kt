
package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.acctnaveen.familyaccounting.feature.accounts.LedgerPickerWithCreate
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
    val selectedPostingPurposes = remember {
        mutableStateMapOf<String, String>()
    }

    val actionMessages = remember {
        mutableStateMapOf<String, String>()
    }

    val processingDrafts = remember {
        mutableStateMapOf<String, Boolean>()
    }

    var showSimilarTransactionsDialog by remember { mutableStateOf(false) }
    var similarDraftIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var similarPrimaryDraftId by remember { mutableStateOf("") }
    val selectedSimilarDraftIds = remember { mutableStateMapOf<String, Boolean>() }
    var similarPosting by remember { mutableStateOf(false) }
    var similarPostingMessage by remember { mutableStateOf("") }

    val contraCandidates = remember(pendingDrafts) {
        com.acctnaveen.familyaccounting.domain.accounting.SmsContraMatcher().suggest(pendingDrafts)
    }
    var selectedContraCandidate by remember {
        mutableStateOf<com.acctnaveen.familyaccounting.domain.accounting.SmsContraCandidate?>(null)
    }
    var contraPosting by remember { mutableStateOf(false) }
    var contraPostingMessage by remember { mutableStateOf("") }
    var contraBankSetupDraftId by remember { mutableStateOf<String?>(null) }
    var contraBankLast4 by remember { mutableStateOf("") }
    var contraBankSetupSaving by remember { mutableStateOf(false) }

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
        // Count only previously posted, unambiguous category outcomes.
        // A learned suggestion is shown only with at least two examples and
        // an 80%+ winning category; ties and weak patterns are left for review.
        val learnedCategories = mutableMapOf<String, MutableMap<String, Int>>()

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
                val counts = learnedCategories.getOrPut(key) { mutableMapOf() }
                val ledgerId = categoryIds.single()
                counts[ledgerId] = (counts[ledgerId] ?: 0) + 1
            }
        }
        val activeAssetLedgerIds = ledgers.asSequence()
            .filter { it.accountType.equals("ASSET", ignoreCase = true) }
            .map { it.ledgerId }
            .toSet()

        pendingDrafts.forEach { draft ->
            if (selectedPostingPurposes[draft.draftId].isNullOrBlank()) {
                selectedPostingPurposes[draft.draftId] =
                    if (draft.direction.equals("DEBIT", true)) "EXPENSE" else "INCOME"
            }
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
                val learnedCounts = if (merchantKey.isBlank() || categoryType.isBlank()) emptyMap()
                    else learnedCategories["$categoryType|$merchantKey"].orEmpty()
                val learnedTotal = learnedCounts.values.sum()
                val learnedWinner = learnedCounts.maxByOrNull { it.value }
                val learnedConfidence = if (learnedTotal == 0) 0
                    else (learnedWinner!!.value * 100 / learnedTotal)
                val learned = learnedWinner?.key?.takeIf {
                    learnedTotal >= 2 && learnedConfidence >= 80 &&
                        learnedCounts.values.count { count -> count == learnedWinner.value } == 1
                }
                val suggestedLedger = (savedRuleLedgerId ?: learned)?.let { ledgerById[it] }
                if (
                    suggestedLedger != null &&
                    suggestedLedger.isActive &&
                    suggestedLedger.accountType.equals(categoryType, ignoreCase = true)
                ) {
                    selectedCategoryLedgers[draft.draftId] = suggestedLedger.ledgerId
                    actionMessages[draft.draftId] = if (savedRuleLedgerId != null) {
                        "Exact saved merchant rule applied (high confidence). Verify before posting."
                    } else {
                        "Learned from $learnedTotal previous postings ($learnedConfidence% category agreement). Verify before posting."
                    }
                } else if (learnedTotal > 0) {
                    actionMessages[draft.draftId] = "Previous merchant postings use multiple categories. Select the correct category manually."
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
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            loadingError = exception.message
                ?: "Unable to load accounts."
        } finally {
            loadingLedgers = false
        }
    }

    val parentLedgerIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
    val postableLedgers = ledgers.filter { it.ledgerId !in parentLedgerIds }

    if (selectedContraCandidate != null) {
        val candidate = selectedContraCandidate!!
        val outgoingDraft = pendingDrafts.firstOrNull { it.draftId == candidate.outgoingDraftId }
        val incomingDraft = pendingDrafts.firstOrNull { it.draftId == candidate.incomingDraftId }
        val outgoingLedgerId = selectedBankLedgers[candidate.outgoingDraftId].orEmpty()
        val incomingLedgerId = selectedBankLedgers[candidate.incomingDraftId].orEmpty()
        val outgoingLedgerName = ledgers.firstOrNull { it.ledgerId == outgoingLedgerId }?.ledgerName ?: "Bank ledger not mapped"
        val incomingLedgerName = ledgers.firstOrNull { it.ledgerId == incomingLedgerId }?.ledgerName ?: "Bank ledger not mapped"
        AlertDialog(
            onDismissRequest = { if (!contraPosting) selectedContraCandidate = null },
            title = { Text("Confirm own-account transfer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This will create ONE Contra voucher and link both SMS records to it. No income or expense will be recorded.")
                    Text("Money out: ${outgoingDraft?.bankName ?: "Unknown"} XXXX${outgoingDraft?.accountLast4 ?: "----"}")
                    Text("Original outgoing SMS", style = MaterialTheme.typography.labelMedium)
                    Text(outgoingDraft?.originalMessage ?: "Original outgoing SMS is unavailable.", style = MaterialTheme.typography.bodySmall)
                    Text("Credit (Cr): $outgoingLedgerName")
                    Text("Money in: ${incomingDraft?.bankName ?: "Unknown"} XXXX${incomingDraft?.accountLast4 ?: "----"}")
                    Text("Original incoming SMS", style = MaterialTheme.typography.labelMedium)
                    Text(incomingDraft?.originalMessage ?: "Original incoming SMS is unavailable.", style = MaterialTheme.typography.bodySmall)
                    Text("Debit (Dr): $incomingLedgerName")
                    Text("Amount: ₹" + BigDecimal.valueOf(candidate.amountPaise, 2).toPlainString())
                    Text("Match confidence: ${candidate.confidenceScore}%")
                    Text(candidate.matchReason, style = MaterialTheme.typography.bodySmall)
                    Text("Please verify both accounts and the original bank SMS messages before confirming.")
                    if (outgoingLedgerId.isBlank() || incomingLedgerId.isBlank()) {
                        Text("Create or link the missing bank ledger here. The transfer can be posted only after both different bank accounts are selected.", color = MaterialTheme.colorScheme.error)
                    }
                    if (outgoingLedgerId.isBlank() && outgoingDraft != null && !outgoingDraft.bankName.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                contraBankSetupDraftId = outgoingDraft.draftId
                                contraBankLast4 = outgoingDraft.accountLast4.orEmpty()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Create / link source bank account") }
                    }
                    if (incomingLedgerId.isBlank() && incomingDraft != null && !incomingDraft.bankName.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                contraBankSetupDraftId = incomingDraft.draftId
                                contraBankLast4 = incomingDraft.accountLast4.orEmpty()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Create / link receiving bank account") }
                    }
                    if (contraPostingMessage.isNotBlank()) {
                        Text(contraPostingMessage, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !contraPosting && outgoingDraft != null && incomingDraft != null &&
                        outgoingLedgerId.isNotBlank() && incomingLedgerId.isNotBlank(),
                    onClick = {
                        contraPosting = true
                        contraPostingMessage = ""
                        scope.launch {
                            try {
                                val result = postingService.postConfirmedContraPair(
                                    context = context,
                                    outgoingDraftId = candidate.outgoingDraftId,
                                    incomingDraftId = candidate.incomingDraftId,
                                    outgoingBankLedgerId = outgoingLedgerId,
                                    incomingBankLedgerId = incomingLedgerId,
                                    userConfirmed = true
                                )
                                contraPostingMessage = result.message
                                if (result.success) selectedContraCandidate = null
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                contraPostingMessage = exception.message ?: "Unable to post Contra voucher."
                            } finally {
                                contraPosting = false
                            }
                        }
                    }
                ) { Text(if (contraPosting) "Posting..." else "Confirm and post one Contra") }
            },
            dismissButton = {
                TextButton(enabled = !contraPosting, onClick = { selectedContraCandidate = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (contraBankSetupDraftId != null) {
        val targetDraft = pendingDrafts.firstOrNull { it.draftId == contraBankSetupDraftId }
        AlertDialog(
            onDismissRequest = { if (!contraBankSetupSaving) contraBankSetupDraftId = null },
            title = { Text("Create / link bank account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bank identified from SMS: ${targetDraft?.bankName ?: "Unknown"}")
                    OutlinedTextField(
                        value = contraBankLast4,
                        onValueChange = { contraBankLast4 = it.filter(Char::isDigit).take(4) },
                        label = { Text("Last 4 digits of bank account") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("The app stores only the last four digits and links the created bank ledger to this SMS bank account.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    enabled = !contraBankSetupSaving && contraBankLast4.length == 4 &&
                        !targetDraft?.bankName.isNullOrBlank(),
                    onClick = {
                        val draftToLink = targetDraft ?: return@Button
                        contraBankSetupSaving = true
                        scope.launch {
                            try {
                                val result = bankAccountSetupService.createOrLink(
                                    database = database,
                                    bankName = draftToLink.bankName.orEmpty(),
                                    accountLast4 = contraBankLast4
                                )
                                ledgers = database.ledgerDao().getAll()
                                    .filter { it.isActive }
                                    .sortedBy { it.ledgerName.lowercase() }
                                selectedBankLedgers[draftToLink.draftId] = result.ledger.ledgerId
                                contraPostingMessage = if (result.createdLedger || result.createdAccount) {
                                    "Bank account created and linked. Review both sides, then confirm the Contra voucher."
                                } else {
                                    "Existing bank account found and linked. Review both sides, then confirm the Contra voucher."
                                }
                                contraBankSetupDraftId = null
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                contraPostingMessage = exception.message ?: "Unable to create or link this bank account."
                            } finally {
                                contraBankSetupSaving = false
                            }
                        }
                    }
                ) { Text(if (contraBankSetupSaving) "Creating..." else "Create and link") }
            },
            dismissButton = {
                TextButton(enabled = !contraBankSetupSaving, onClick = { contraBankSetupDraftId = null }) { Text("Cancel") }
            }
        )
    }

    if (showSimilarTransactionsDialog) {
        val selectedCandidates = similarDraftIds.filter { selectedSimilarDraftIds[it] == true }
            .mapNotNull { id -> pendingDrafts.firstOrNull { it.draftId == id } }
        AlertDialog(
            onDismissRequest = { if (!similarPosting) showSimilarTransactionsDialog = false },
            title = { Text("Review similar SMS transactions") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Same merchant, direction and exact bank account. Amounts and dates may differ. Review each selected row before posting.")
                    similarDraftIds.forEach { id ->
                        val candidate = pendingDrafts.firstOrNull { it.draftId == id }
                        if (candidate != null) {
                            val bankId = selectedBankLedgers[id].orEmpty()
                            val categoryId = selectedCategoryLedgers[id].orEmpty()
                            val bankName = ledgers.firstOrNull { it.ledgerId == bankId }?.ledgerName ?: "Bank account not mapped"
                            val categoryName = ledgers.firstOrNull { it.ledgerId == categoryId }?.ledgerName ?: "Category not selected"
                            val candidatePurpose = selectedPostingPurposes[id]
                                ?: if (candidate.direction.equals("DEBIT", true)) "EXPENSE" else "INCOME"
                            val categoryLedger = ledgers.firstOrNull { it.ledgerId == categoryId }
                            val ready = bankId.isNotBlank() && categoryId.isNotBlank() &&
                                candidatePurpose == selectedPostingPurposes[similarPrimaryDraftId].orEmpty() &&
                                isSmsPurposeCompatible(candidatePurpose, candidate.direction, categoryLedger)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Checkbox(
                                    checked = selectedSimilarDraftIds[id] == true,
                                    onCheckedChange = { checked -> if (checked) selectedSimilarDraftIds[id] = true else selectedSimilarDraftIds.remove(id) },
                                    enabled = ready && !similarPosting
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("₹" + BigDecimal.valueOf(candidate.amountPaise, 2).toPlainString() + " • " + formatSmsDate(candidate.transactionDate))
                                    Text(candidate.merchantOrParty ?: candidate.narration)
                                    Text(candidate.direction + " • " + (candidate.transactionReference ?: "No bank reference"))
                                    Text("SMS bank: " + (candidate.bankName ?: "Unknown") + " • A/c XXXX" + (candidate.accountLast4 ?: "----"), style = MaterialTheme.typography.bodySmall)
                                    Text("Posting bank ledger: " + bankName, style = MaterialTheme.typography.bodySmall)
                                    Text("Category ledger: " + categoryName, style = MaterialTheme.typography.bodySmall)
                                    Text(candidate.narration, style = MaterialTheme.typography.bodySmall)
                                    if (!ready) Text("Needs account/category review — cannot be posted in this group.", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    if (similarPostingMessage.isNotBlank()) Text(similarPostingMessage, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(
                    enabled = !similarPosting && selectedCandidates.isNotEmpty() &&
                        selectedCandidates.all { candidate ->
                            val purpose = selectedPostingPurposes[candidate.draftId]
                                ?: if (candidate.direction.equals("DEBIT", true)) "EXPENSE" else "INCOME"
                            val ledger = ledgers.firstOrNull { it.ledgerId == selectedCategoryLedgers[candidate.draftId] }
                            selectedBankLedgers[candidate.draftId].orEmpty().isNotBlank() &&
                                isSmsPurposeCompatible(purpose, candidate.direction, ledger)
                        },
                    onClick = {
                        similarPosting = true
                        similarPostingMessage = ""
                        scope.launch {
                            var posted = 0
                            val failures = mutableListOf<String>()
                            try {
                                selectedCandidates.forEach { draft ->
                                    val result = postingService.postDraft(
                                        context, draft.draftId,
                                        selectedBankLedgers[draft.draftId].orEmpty(),
                                        selectedCategoryLedgers[draft.draftId].orEmpty(),
                                        selectedPostingPurposes[draft.draftId].orEmpty()
                                    )
                                    if (result.success) {
                                        posted++
                                        selectedSimilarDraftIds.remove(draft.draftId)
                                    } else failures.add((draft.merchantOrParty ?: draft.narration) + ": " + result.message)
                                }
                                similarPostingMessage = "Posted " + posted + " of " + selectedCandidates.size + " selected transactions."
                                if (failures.isNotEmpty()) similarPostingMessage += " Not posted: " + failures.take(3).joinToString(" | ")
                                if (failures.isEmpty()) {
                                    showSimilarTransactionsDialog = false
                                    similarDraftIds = emptyList()
                                    selectedSimilarDraftIds.clear()
                                }
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                similarPostingMessage = exception.message ?: "Group posting stopped. Review remaining drafts."
                            } finally { similarPosting = false }
                        }
                    }
                ) { Text(if (similarPosting) "Posting..." else "Confirm and post selected") }
            },
            dismissButton = {
                TextButton(enabled = !similarPosting, onClick = { showSimilarTransactionsDialog = false }) { Text("Back to review") }
            }
        )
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

        if (contraCandidates.isNotEmpty()) {
            item {
                Text("Possible transfers between your own accounts", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Suggestions only. Check the original SMS and confirm manually; a transfer is posted as one Contra voucher.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(
                items = contraCandidates,
                key = { "contra-${it.outgoingDraftId}-${it.incomingDraftId}" }
            ) { candidate ->
                val outgoing = pendingDrafts.firstOrNull { it.draftId == candidate.outgoingDraftId }
                val incoming = pendingDrafts.firstOrNull { it.draftId == candidate.incomingDraftId }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Possible own-account transfer", style = MaterialTheme.typography.titleSmall)
                        Text("₹" + BigDecimal.valueOf(candidate.amountPaise, 2).toPlainString(), style = MaterialTheme.typography.titleLarge)
                        Text("From: ${outgoing?.bankName ?: "Unknown"} XXXX${outgoing?.accountLast4 ?: "----"} • ${outgoing?.transactionReference ?: "No reference"}")
                        Text("To: ${incoming?.bankName ?: "Unknown"} XXXX${incoming?.accountLast4 ?: "----"} • ${incoming?.transactionReference ?: "No reference"}")
                        Text(candidate.matchReason, style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = {
                                contraPostingMessage = ""
                                selectedContraCandidate = candidate
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Review and confirm transfer") }
                    }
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

            val bankLedgers = postableLedgers.filter {
                it.accountType.equals("ASSET", ignoreCase = true)
            }

            val selectedPurpose = selectedPostingPurposes[draft.draftId]
                ?: if (direction == "DEBIT") "EXPENSE" else "INCOME"
            val categoryLedgers = postableLedgers.filter { ledger ->
                if (selectedPurpose == "OTHER_GL" && ledger.ledgerId == selectedBankLedgers[draft.draftId]) {
                    return@filter false
                }
                val type = ledger.accountType.uppercase(Locale.ROOT)
                when (selectedPurpose) {
                    "EXPENSE" -> direction == "DEBIT" && type == "EXPENSE"
                    "INCOME" -> direction == "CREDIT" && type == "INCOME"
                    "LOAN_REPAYMENT" -> direction == "DEBIT" && type == "LIABILITY" &&
                        !ledger.ledgerName.contains("credit card", true) &&
                        !ledger.ledgerCode.startsWith("CC", true)
                    "CREDIT_CARD_PAYMENT" -> direction == "DEBIT" && type == "LIABILITY" &&
                        (ledger.ledgerName.contains("credit card", true) ||
                         ledger.ledgerCode.startsWith("CC", true))
                    "OTHER_PAYABLE" -> direction == "DEBIT" && type == "LIABILITY" &&
                        !ledger.ledgerName.contains("credit card", true) &&
                        !ledger.ledgerCode.startsWith("CC", true)
                    "LOAN_RECEIVED" -> direction == "CREDIT" && type == "LIABILITY" &&
                        !ledger.ledgerName.contains("credit card", true) &&
                        !ledger.ledgerCode.startsWith("CC", true)
                    "OTHER_GL" -> true
                    else -> false
                }
            }

            val selectedBank =
                selectedBankLedgers[draft.draftId].orEmpty()

            val selectedCategory =
                selectedCategoryLedgers[draft.draftId].orEmpty()

            val isProcessing =
                processingDrafts[draft.draftId] == true

            SmsDraftCard(
                draft = draft,
                bankLedgers = bankLedgers,
                categoryLedgers = categoryLedgers,
                selectedBankLedgerId = selectedBank,
                selectedCategoryLedgerId = selectedCategory,
                selectedPostingPurpose = selectedPurpose,
                onPostingPurposeSelected = { purpose ->
                    selectedPostingPurposes[draft.draftId] = purpose
                    selectedCategoryLedgers.remove(draft.draftId)
                    actionMessages.remove(draft.draftId)
                },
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
                onLedgerCreated = { created ->
                    ledgers = (ledgers + created).distinctBy { it.ledgerId }
                        .sortedBy { it.ledgerName.lowercase() }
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
                            actionMessages[draft.draftId] =
                                "$setupMessage Review the suggested category, then tap Review similar transactions to confirm posting. Future SMS from this bank account will use the saved ledger."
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
                    if (selectedBank.isBlank()) { actionMessages[draft.draftId] = "Please select or create the bank account first."; return@SmsDraftCard }
                    if (selectedCategory.isBlank()) { actionMessages[draft.draftId] = "Please select a ledger for the selected transaction purpose."; return@SmsDraftCard }
                    if (direction != "DEBIT" && direction != "CREDIT") { actionMessages[draft.draftId] = "This transaction type requires manual accounting review."; return@SmsDraftCard }
                    val group = com.acctnaveen.familyaccounting.domain.accounting.SmsTransactionGrouping
                        .findSimilarPendingDrafts(draft, pendingDrafts)
                    similarDraftIds = group.map { it.draftId }.distinct()
                    similarPrimaryDraftId = draft.draftId
                    selectedSimilarDraftIds.clear()
                    group.forEach { candidate ->
                        val id = candidate.draftId
                        if (selectedBankLedgers[id].isNullOrBlank() && id != draft.draftId) selectedBankLedgers[id] = selectedBank
                        if (selectedCategoryLedgers[id].isNullOrBlank()) selectedCategoryLedgers[id] = selectedCategory
                        if (selectedPostingPurposes[id].isNullOrBlank()) selectedPostingPurposes[id] = selectedPostingPurposes[draft.draftId].orEmpty()
                        val candidatePurpose = selectedPostingPurposes[id].orEmpty()
                        val candidateLedger = ledgers.firstOrNull { it.ledgerId == selectedCategoryLedgers[id].orEmpty() }
                        if (
                            selectedBankLedgers[id].orEmpty().isNotBlank() &&
                            candidatePurpose == selectedPostingPurposes[draft.draftId].orEmpty() &&
                            isSmsPurposeCompatible(candidatePurpose, candidate.direction, candidateLedger)
                        ) selectedSimilarDraftIds[id] = true
                    }
                    showSimilarTransactionsDialog = true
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

@Composable
private fun SmsDraftCard(
    draft: DraftTransactionEntity,
    bankLedgers: List<LedgerEntity>,
    categoryLedgers: List<LedgerEntity>,
    selectedBankLedgerId: String,
    selectedCategoryLedgerId: String,
    selectedPostingPurpose: String,
    onPostingPurposeSelected: (String) -> Unit,
    isProcessing: Boolean,
    actionMessage: String,
    onSaveDraft: (Long, String, String) -> Unit,
    onBankSelected: (String) -> Unit,
    onLedgerCreated: (LedgerEntity) -> Unit,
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

    val selectedBankName = bankLedgers.firstOrNull { it.ledgerId == selectedBankLedgerId }?.ledgerName ?: "Select bank ledger"
    val selectedCategoryName = categoryLedgers.firstOrNull { it.ledgerId == selectedCategoryLedgerId }?.ledgerName ?: "Select category ledger"

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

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
                label = "SMS extraction confidence",
                value = "${draft.confidenceScore}% • " + when {
                    draft.confidenceScore >= 85 -> "High"
                    draft.confidenceScore >= 60 -> "Medium"
                    else -> "Low — check details"
                }
            )

            if (!draft.accountLast4.isNullOrBlank()) {
                DraftDetailRow(
                    label = "Account",
                    value = "XXXX${draft.accountLast4}"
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

            LedgerPickerWithCreate(
                ledgers = bankLedgers,
                selectedLedgerId = selectedBankLedgerId,
                enabled = !isProcessing,
                requiredAccountType = "ASSET",
                initialAccountType = "ASSET",
                placeholder = "Select bank / cash account",
                onSelected = onBankSelected,
                onLedgerCreated = onLedgerCreated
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
                Text("Transaction classification", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Choose what the bank movement represents. The voucher type is determined by its direction; the selected classification determines the other debit / credit ledger.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Voucher type: " + if (direction == "DEBIT") "PAYMENT" else "RECEIPT",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                PostingPurposeDropdown(
                    direction = direction,
                    selectedPurpose = selectedPostingPurpose,
                    onSelected = onPostingPurposeSelected
                )
                if (selectedPostingPurpose == "LOAN_REPAYMENT") {
                    Text(
                        "This posts the full SMS amount to loan principal. EMI interest must be split separately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Select ledger for " + postingPurposeLabel(selectedPostingPurpose),
                    style = MaterialTheme.typography.titleSmall
                )
            } else {
                Text(
                    text = when (direction) {
                        "TRANSFER" -> "Own-account transfer: match the outgoing and incoming bank SMS in the Contra suggestions above. Both SMS records will be posted together in one Contra voucher."
                        else -> "This SMS cannot be posted as a simple bank Payment / Receipt. Review it manually. Journal vouchers require a separate balanced debit and credit entry."
                    },
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (direction == "DEBIT" || direction == "CREDIT") {
                LedgerPickerWithCreate(
                    ledgers = categoryLedgers,
                    selectedLedgerId = selectedCategoryLedgerId,
                    enabled = !isProcessing,
                    requiredAccountType = when (selectedPostingPurpose) {
                        "EXPENSE" -> "EXPENSE"
                        "INCOME" -> "INCOME"
                        "LOAN_REPAYMENT", "CREDIT_CARD_PAYMENT", "OTHER_PAYABLE", "LOAN_RECEIVED" -> "LIABILITY"
                        else -> null
                    },
                    initialAccountType = when (selectedPostingPurpose) {
                        "EXPENSE" -> "EXPENSE"
                        "INCOME" -> "INCOME"
                        "LOAN_REPAYMENT", "CREDIT_CARD_PAYMENT", "OTHER_PAYABLE", "LOAN_RECEIVED" -> "LIABILITY"
                        else -> "EXPENSE"
                    },
                    placeholder = "Select category",
                    onSelected = onCategorySelected,
                    onLedgerCreated = onLedgerCreated
                )
                if (selectedPostingPurpose == "EXPENSE" || selectedPostingPurpose == "INCOME") {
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
                        "Saved merchant rules apply to expense/income classifications. Other GL types are always reviewed manually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Posting Preview",
                style = MaterialTheme.typography.titleSmall
            )

            if (direction == "DEBIT") {
                Text("Debit (Dr): $selectedCategoryName  ₹$amount")
                Text("Credit (Cr): $selectedBankName  ₹$amount")
            } else if (direction == "CREDIT") {
                Text("Debit (Dr): $selectedBankName  ₹$amount")
                Text("Credit (Cr): $selectedCategoryName  ₹$amount")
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
                        "Create and link bank account"
                    } else {
                        "Review similar transactions"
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

private fun isSmsPurposeCompatible(
    purpose: String,
    direction: String,
    ledger: LedgerEntity?
): Boolean {
    if (ledger == null || !ledger.isActive) return false
    val debit = direction.equals("DEBIT", true)
    val type = ledger.accountType.uppercase(Locale.ROOT)
    return when (purpose) {
        "EXPENSE" -> debit && type == "EXPENSE"
        "INCOME" -> !debit && type == "INCOME"
        "LOAN_REPAYMENT" -> debit && type == "LIABILITY" &&
            !ledger.ledgerName.contains("credit card", true) &&
            !ledger.ledgerCode.startsWith("CC", true)
        "CREDIT_CARD_PAYMENT" -> debit && type == "LIABILITY" &&
            (ledger.ledgerName.contains("credit card", true) ||
             ledger.ledgerCode.startsWith("CC", true))
        "OTHER_PAYABLE" -> debit && type == "LIABILITY" &&
            !ledger.ledgerName.contains("credit card", true) &&
            !ledger.ledgerCode.startsWith("CC", true)
        "LOAN_RECEIVED" -> !debit && type == "LIABILITY" &&
            !ledger.ledgerName.contains("credit card", true) &&
            !ledger.ledgerCode.startsWith("CC", true)
        "OTHER_GL" -> true
        else -> false
    }
}

private fun postingPurposeLabel(purpose: String): String = when (purpose) {
    "EXPENSE" -> "Expense"
    "INCOME" -> "Receipt / Income"
    "LOAN_REPAYMENT" -> "Loan principal repayment"
    "LOAN_RECEIVED" -> "Loan received"
    "CREDIT_CARD_PAYMENT" -> "Credit card payment"
    "OTHER_PAYABLE" -> "Other payable"
    "OTHER_GL" -> "Other GL (manual)"
    else -> "Transaction"
}

@Composable
private fun PostingPurposeDropdown(
    direction: String,
    selectedPurpose: String,
    onSelected: (String) -> Unit
) {
    val options = if (direction == "DEBIT") {
        listOf(
            "EXPENSE", "LOAN_REPAYMENT", "CREDIT_CARD_PAYMENT", "OTHER_PAYABLE", "OTHER_GL"
        )
    } else {
        listOf("INCOME", "LOAN_RECEIVED", "OTHER_GL")
    }
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(postingPurposeLabel(selectedPurpose))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { purpose ->
                DropdownMenuItem(
                    text = { Text(postingPurposeLabel(purpose)) },
                    onClick = {
                        onSelected(purpose)
                        expanded = false
                    }
                )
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
