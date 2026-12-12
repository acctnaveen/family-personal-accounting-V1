
package com.acctnaveen.familyaccounting.feature.transactions

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import com.acctnaveen.familyaccounting.feature.accounts.LedgerPickerWithCreate
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.FinancialScheduleMatch
import com.acctnaveen.familyaccounting.domain.accounting.FinancialScheduleMatcher
import com.acctnaveen.familyaccounting.domain.accounting.FinancialScheduleOccurrenceCalculator
import com.acctnaveen.familyaccounting.domain.accounting.DraftTransactionPostingService
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.domain.accounting.SmsVoucherMetadata
import com.acctnaveen.familyaccounting.domain.accounting.SmsBankAccountSetupService
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.domain.accounting.SmsCrossChannelDuplicateMatcher
import com.acctnaveen.familyaccounting.domain.accounting.SmsDuplicateResolutionService
import com.acctnaveen.familyaccounting.domain.accounting.MerchantCategoryRuleService
import com.acctnaveen.familyaccounting.domain.accounting.TransactionSuggestionRequest
import com.acctnaveen.familyaccounting.domain.accounting.TransactionSuggestionService
import com.acctnaveen.familyaccounting.domain.accounting.TransactionIntelligenceEngine
import com.acctnaveen.familyaccounting.domain.accounting.IntelligenceDecision
import com.acctnaveen.familyaccounting.domain.accounting.SmsAssistantGuidance
import com.acctnaveen.familyaccounting.domain.accounting.SmsAssistantSeverity
import com.acctnaveen.familyaccounting.domain.accounting.SmsAssistantTarget
import com.acctnaveen.familyaccounting.domain.accounting.SmsVoucherAssistantGuide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private data class SmsCommonLineSpec(
    val role: String,
    val ledgerId: String,
    val debitPaise: Long,
    val creditPaise: Long
)

@Composable
fun SmsReviewScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedDraftId by rememberSaveable { mutableStateOf<String?>(null) }

    val database = remember {
        DatabaseProvider.getDatabase(context.applicationContext)
    }

    val draftDao = remember {
        database.draftTransactionDao()
    }

    val postingService = remember {
        DraftTransactionPostingService()
    }
    val merchantRuleService = remember {
        MerchantCategoryRuleService()
    }
    val transactionSuggestionService = remember {
        TransactionSuggestionService()
    }

    val pendingDrafts by draftDao.getPendingForReview().collectAsState(
        initial = emptyList()
    )
    BackHandler(enabled = selectedDraftId != null) {
        selectedDraftId = null
    }
    LaunchedEffect(pendingDrafts, selectedDraftId) {
        if (selectedDraftId != null && pendingDrafts.none { it.draftId == selectedDraftId }) {
            selectedDraftId = null
        }
    }
    val schedules by database.financialScheduleDao().observeAll().collectAsState(initial = emptyList())
    val scheduleMatchesByDraft = remember(pendingDrafts, schedules) {
        pendingDrafts.associate { draft ->
            draft.draftId to FinancialScheduleMatcher.suggest(draft, schedules)
        }
    }
    val allDrafts by draftDao.getAll().collectAsState(initial = emptyList())
    val crossChannelDuplicateCandidates = remember(allDrafts) {
        SmsCrossChannelDuplicateMatcher().suggest(allDrafts)
    }
    val duplicateDrafts = remember(allDrafts) {
        allDrafts.filter { it.status == "DUPLICATE" }.sortedByDescending { it.updatedAt }
    }
    val duplicateResolutionService = remember { SmsDuplicateResolutionService() }
    var duplicateResolutionMessage by remember { mutableStateOf("") }
    var resolvingDuplicateId by remember { mutableStateOf<String?>(null) }
    var duplicateUndoMessage by remember { mutableStateOf("") }
    var undoingDuplicateId by remember { mutableStateOf<String?>(null) }

    val lenderPaymentConfirmations = remember(allDrafts) {
        com.acctnaveen.familyaccounting.domain.accounting.SmsPaymentConfirmationMatcher()
            .suggest(allDrafts)
    }

    val contraCandidates = remember(pendingDrafts) {
        com.acctnaveen.familyaccounting.domain.accounting.SmsContraMatcher().suggest(pendingDrafts)
    }
    var selectedContraCandidate by remember {
        mutableStateOf<com.acctnaveen.familyaccounting.domain.accounting.SmsContraCandidate?>(null)
    }
    var contraPosting by remember { mutableStateOf(false) }
    var contraMessage by remember { mutableStateOf("") }
    var contraBookName by remember { mutableStateOf("") }
    var contraReferenceNumber by remember { mutableStateOf("") }
    var contraBankReference by remember { mutableStateOf("") }
    var contraReferenceDate by remember { mutableStateOf("") }
    var contraPreparedBy by remember { mutableStateOf("") }
    var contraApprovedBy by remember { mutableStateOf("") }
    var pendingContraForm by remember {
        mutableStateOf<Triple<VoucherEntity, JournalEntryEntity, List<JournalLineEntity>>?>(null)
    }
    var pendingContraCandidate by remember {
        mutableStateOf<com.acctnaveen.familyaccounting.domain.accounting.SmsContraCandidate?>(null)
    }

    var ledgers by remember {
        mutableStateOf<List<LedgerEntity>>(emptyList())
    }
    var linkedBankLedgerIds by remember { mutableStateOf<Set<String>>(emptySet()) }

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
    val selectedScheduleIds = remember {
        mutableStateMapOf<String, String>()
    }
    val smsVoucherMetadataByDraft = remember {
        mutableStateMapOf<String, SmsVoucherMetadata>()
    }

    suspend fun advanceSelectedSchedule(draftId: String, transactionDate: Long): String? {
        val scheduleId = selectedScheduleIds[draftId] ?: return null
        return try {
            val dao = database.financialScheduleDao()
            val schedule = dao.getById(scheduleId)
            if (schedule == null || !schedule.isActive) {
                selectedScheduleIds.remove(draftId)
                null
            } else {
                val advance = FinancialScheduleOccurrenceCalculator.afterPostedTransaction(
                    schedule, transactionDate
                )
                if (advance.shouldDeactivate || advance.nextDueDate == null) {
                    dao.deactivate(scheduleId)
                    selectedScheduleIds.remove(draftId)
                    " • Linked schedule completed."
                } else {
                    dao.updateNextDueDate(scheduleId, advance.nextDueDate)
                    selectedScheduleIds.remove(draftId)
                    " • Next scheduled date: " + Instant.ofEpochMilli(advance.nextDueDate)
                        .atZone(com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime.zone)
                        .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))) + "."
                }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            " • Voucher posted, but schedule could not advance: ${exception.message ?: "review schedule"}."
        }
    }

    val actionMessages = remember {
        mutableStateMapOf<String, String>()
    }

    val processingDrafts = remember {
        mutableStateMapOf<String, Boolean>()
    }

    var showSimilarTransactionsDialog by remember { mutableStateOf(false) }
    var similarDraftIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var similarConfirmedPurpose by remember { mutableStateOf("") }
    val selectedSimilarDraftIds = remember { mutableStateMapOf<String, Boolean>() }
    var similarPosting by remember { mutableStateOf(false) }
    var similarPostingMessage by remember { mutableStateOf("") }
    var merchantRulesRefreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(pendingDrafts, ledgers, merchantRulesRefreshKey) {
        if (pendingDrafts.isEmpty() || ledgers.isEmpty()) return@LaunchedEffect

        // Load bank accounts once for the whole review list instead of
        // issuing one database query for every pending SMS draft.
        val bankAccounts = database.bankAccountDao().getAllForLookup()
        linkedBankLedgerIds = bankAccounts.filter { it.isActive }
            .mapNotNull { it.ledgerId }.toSet()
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
        val parentLedgerIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
        val learnedCategories = mutableMapOf<String, MutableSet<String>>()

        postedDrafts.forEach { posted ->
            val merchantKey = merchantRuleService.normalizeMerchant(posted.merchantOrParty.orEmpty())
            val postedPurpose = (posted.confirmedPurpose ?: posted.suggestedPurpose)
                .trim().uppercase(Locale.ROOT)
            val categoryType = when (postedPurpose) {
                "LOAN_GIVEN", "LOAN_RECOVERY", "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "ASSET"
                "LOAN_RECEIVED", "LOAN_REPAYMENT", "LOAN_REPAYMENT_WITH_INTEREST",
                "EMI_PAYMENT", "CARD_BILL_SETTLEMENT", "CARD_PURCHASE" -> "LIABILITY"
                else -> when (posted.direction.uppercase(Locale.ROOT)) {
                    "DEBIT" -> "EXPENSE"
                    "CREDIT" -> "INCOME"
                    else -> ""
                }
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
        val activeAssetLedgerIds = BankLedgerSelector.select(
            ledgers,
            bankAccounts.filter { it.isActive }.mapNotNull { it.ledgerId }.toSet()
        ).map { it.ledgerId }.toSet()

        pendingDrafts.forEach { draft ->
            val savedRule = merchantRuleService.findEnabledRule(
                database = database,
                merchantName = draft.merchantOrParty,
                direction = draft.direction,
                purpose = draft.confirmedPurpose
                    ?: draft.suggestedPurpose.takeIf { !draft.requiresPurposeConfirmation }
            )
            val savedRuleSimilarity = savedRule?.let {
                TransactionIntelligenceEngine.merchantSimilarity(draft.merchantOrParty, it.merchantKey)
            } ?: 0.0
            val savedPurpose = savedRule?.purpose?.takeIf { it.isNotBlank() && savedRuleSimilarity >= 0.999 }
            val effectivePurpose = (
                savedPurpose ?: draft.confirmedPurpose ?: draft.suggestedPurpose
            ).trim().uppercase(Locale.ROOT)

            // A purpose-aware rule is an explicit user approval. Apply it to
            // this matching merchant/direction draft before showing the card.
            if (savedPurpose != null &&
                draft.confirmedPurpose.isNullOrBlank() &&
                draft.requiresPurposeConfirmation
            ) {
                draftDao.update(
                    draft.copy(
                        confirmedPurpose = savedPurpose,
                        requiresPurposeConfirmation = false,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }

            val merchantKey = merchantRuleService.normalizeMerchant(
                draft.merchantOrParty.orEmpty()
            )
            val categoryType = when (effectivePurpose) {
                "LOAN_GIVEN", "LOAN_RECOVERY", "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "ASSET"
                "LOAN_RECEIVED", "LOAN_REPAYMENT", "CARD_BILL_SETTLEMENT", "CARD_PURCHASE" -> "LIABILITY"
                else -> when (draft.direction.uppercase(Locale.ROOT)) {
                    "DEBIT" -> "EXPENSE"
                    "CREDIT" -> "INCOME"
                    else -> ""
                }
            }
            val learned = if (merchantKey.isBlank() || categoryType.isBlank()) null
                else learnedCategories["$categoryType|$merchantKey"]?.singleOrNull()
            val candidateLedgerId = when {
                savedRule == null -> learned
                savedRuleSimilarity >= 0.999 -> savedRule.categoryLedgerId
                !draft.requiresPurposeConfirmation -> savedRule.categoryLedgerId
                else -> learned
            }
            val matchingPostedHistory = postedDrafts.filter { posted ->
                merchantRuleService.normalizeMerchant(posted.merchantOrParty.orEmpty()) == merchantKey &&
                    posted.direction.equals(draft.direction, ignoreCase = true)
            }
            val purposeConfirmed = effectivePurpose.isNotBlank() &&
                effectivePurpose != "UNKNOWN" &&
                (savedPurpose != null || !draft.requiresPurposeConfirmation ||
                    !draft.confirmedPurpose.isNullOrBlank())
            val learningMerchantKey = savedRule?.merchantKey ?: merchantKey
            val learningFeedback = if (candidateLedgerId.isNullOrBlank() || learningMerchantKey.isBlank()) {
                emptyList()
            } else {
                database.transactionLearningFeedbackDao().getForMerchantDirection(
                    learningMerchantKey,
                    draft.direction.uppercase(Locale.ROOT)
                ).filter { it.purpose.equals(effectivePurpose, ignoreCase = true) }
            }
            val explicitApprovalsForCandidate = learningFeedback.count {
                it.selectedLedgerId == candidateLedgerId &&
                    it.outcome in setOf("CONFIRMED", "CORRECTED")
            }
            val correctionsAwayFromCandidate = learningFeedback.count {
                it.outcome == "CORRECTED" && it.selectedLedgerId != candidateLedgerId
            }

            if (selectedCategoryLedgers[draft.draftId].isNullOrBlank()) {
                val savedLedger = candidateLedgerId?.let { ledgerById[it] }
                if (savedLedger != null && savedLedger.isActive &&
                    savedLedger.accountType.equals(categoryType, ignoreCase = true)
                ) {
                    selectedCategoryLedgers[draft.draftId] = savedLedger.ledgerId
                    if (savedRule != null) {
                        actionMessages[draft.draftId] = if (savedRuleSimilarity >= 0.999) {
                            "Saved automation applied: " + effectivePurpose + " → " +
                                savedLedger.ledgerName + ". Verify the original SMS before posting."
                        } else {
                            "Possible merchant narration match (" + (savedRuleSimilarity * 100).toInt() +
                                "% similarity): " + savedLedger.ledgerName +
                                ". Check the original SMS and ledger before posting."
                        }
                    }
                } else {
                    val suggestion = transactionSuggestionService.evaluate(
                        TransactionSuggestionRequest(
                            merchantName = draft.merchantOrParty,
                            direction = draft.direction,
                            amountPaise = draft.amountPaise,
                            sourceFingerprint = draft.sourceFingerprint,
                            knownPostedFingerprints = postedDrafts.mapNotNull { it.sourceFingerprint }.toSet(),
                            eventKind = draft.eventKind,
                            purposeConfirmed = purposeConfirmed,
                            candidateLedgerId = candidateLedgerId,
                            approvedPostingCount = maxOf(matchingPostedHistory.size, explicitApprovalsForCandidate),
                            historicalAmountsPaise = matchingPostedHistory.map { it.amountPaise },
                            conflictingCorrectionCount = correctionsAwayFromCandidate
                        )
                    )
                    val suggestedLedger = suggestion.suggestedLedgerId?.let { ledgerById[it] }
                    if (suggestion.decision == IntelligenceDecision.SUGGESTED &&
                        suggestedLedger != null && suggestedLedger.isActive &&
                        suggestedLedger.accountType.equals(categoryType, ignoreCase = true)
                    ) {
                        selectedCategoryLedgers[draft.draftId] = suggestedLedger.ledgerId
                        actionMessages[draft.draftId] =
                            "Smart suggestion (" + suggestion.confidencePercent + "% confidence). " +
                                suggestion.reasons.joinToString(" ") + " Please verify before posting."
                    } else if (suggestion.reasons.isNotEmpty()) {
                        actionMessages[draft.draftId] = suggestion.reasons.joinToString(" ")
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
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            loadingError = exception.message
                ?: "Unable to load accounts."
        } finally {
            loadingLedgers = false
        }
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
                    Text(
                        "Same merchant, direction and compatible purpose across your bank accounts. Each row keeps its own bank ledger. Selected drafts without a confirmed purpose inherit the purpose below; review every row before posting."
                    )
                    Text(
                        "Purpose to apply: " + similarConfirmedPurpose.replace('_', ' '),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    similarDraftIds.forEach { id ->
                        val candidate = pendingDrafts.firstOrNull { it.draftId == id }
                        if (candidate != null) {
                            val bankId = selectedBankLedgers[id].orEmpty()
                            val categoryId = selectedCategoryLedgers[id].orEmpty()
                            val bankName = ledgers.firstOrNull { it.ledgerId == bankId }?.ledgerName ?: "Bank account not mapped"
                            val categoryName = ledgers.firstOrNull { it.ledgerId == categoryId }?.ledgerName ?: "Category not selected"
                            val ready = bankId.isNotBlank() && categoryId.isNotBlank() &&
                                (candidate.direction.equals("DEBIT", true) || candidate.direction.equals("CREDIT", true))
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
                        selectedCandidates.all { selectedBankLedgers[it.draftId].orEmpty().isNotBlank() && selectedCategoryLedgers[it.draftId].orEmpty().isNotBlank() },
                    onClick = {
                        similarPosting = true
                        similarPostingMessage = ""
                        scope.launch {
                            var posted = 0
                            val failures = mutableListOf<String>()
                            try {
                                selectedCandidates.forEach { draft ->
                                    val currentDraft = draftDao.getById(draft.draftId)
                                    if (currentDraft == null) {
                                        failures.add((draft.merchantOrParty ?: draft.narration) + ": draft no longer exists")
                                        return@forEach
                                    }
                                    if (currentDraft.confirmedPurpose.isNullOrBlank() &&
                                        similarConfirmedPurpose.isNotBlank()
                                    ) {
                                        draftDao.update(
                                            currentDraft.copy(
                                                confirmedPurpose = similarConfirmedPurpose,
                                                requiresPurposeConfirmation = false,
                                                updatedAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                    val result = postingService.postDraft(
                                        context,
                                        draft.draftId,
                                        selectedBankLedgers[draft.draftId].orEmpty(),
                                        selectedCategoryLedgers[draft.draftId].orEmpty(),
                                        metadata = smsVoucherMetadataByDraft[draft.draftId] ?: SmsVoucherMetadata()
                                    )
                                    if (result.success) {
                                        posted++
                                        val scheduleMessage = advanceSelectedSchedule(
                                            draft.draftId, currentDraft.transactionDate
                                        )
                                        if (!scheduleMessage.isNullOrBlank()) {
                                            actionMessages[draft.draftId] = result.message + scheduleMessage
                                        }
                                        selectedSimilarDraftIds.remove(draft.draftId)
                                    } else failures.add((draft.merchantOrParty ?: draft.narration) + ": " + result.message)
                                }
                                similarPostingMessage = "Posted " + posted + " of " + selectedCandidates.size + " selected transactions."
                                if (failures.isNotEmpty()) similarPostingMessage += " Not posted: " + failures.take(3).joinToString(" | ")
                                if (failures.isEmpty()) {
                                    showSimilarTransactionsDialog = false
                                    similarDraftIds = emptyList()
                                    similarConfirmedPurpose = ""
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

    if (selectedContraCandidate != null) {
        val candidate = selectedContraCandidate!!
        val outgoing = pendingDrafts.firstOrNull { it.draftId == candidate.outgoingDraftId }
        val incoming = pendingDrafts.firstOrNull { it.draftId == candidate.incomingDraftId }
        AlertDialog(
            onDismissRequest = { if (!contraPosting) selectedContraCandidate = null },
            title = { Text("Confirm transfer between your own accounts") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Both original bank SMS messages will be linked to ONE Contra voucher. No income or expense will be recorded.")
                    Text("Money out — ${outgoing?.bankName ?: "Unknown bank"} XXXX${outgoing?.accountLast4 ?: "----"}")
                    Text(outgoing?.originalMessage ?: "Original outgoing SMS unavailable.", style = MaterialTheme.typography.bodySmall)
                    Text("Money in — ${incoming?.bankName ?: "Unknown bank"} XXXX${incoming?.accountLast4 ?: "----"}")
                    Text(incoming?.originalMessage ?: "Original incoming SMS unavailable.", style = MaterialTheme.typography.bodySmall)
                    Text("Amount: ₹" + BigDecimal.valueOf(candidate.amountPaise, 2).toPlainString())
                    Text("Match confidence: ${candidate.confidenceScore}%")
                    Text(candidate.matchReason, style = MaterialTheme.typography.bodySmall)
                    Text("Verify both bank accounts and messages before confirming.")
                    VoucherMetadataFields(
                        bookName = contraBookName,
                        onBookNameChange = { contraBookName = it },
                        referenceNumber = contraReferenceNumber,
                        onReferenceNumberChange = { contraReferenceNumber = it },
                        referenceDate = contraReferenceDate,
                        onReferenceDateChange = { contraReferenceDate = it },
                        bankReference = contraBankReference,
                        onBankReferenceChange = { contraBankReference = it },
                        preparedBy = contraPreparedBy,
                        onPreparedByChange = { contraPreparedBy = it },
                        approvedBy = contraApprovedBy,
                        onApprovedByChange = { contraApprovedBy = it }
                    )
                    if (contraMessage.isNotBlank()) {
                        Text(contraMessage, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !contraPosting && outgoing != null && incoming != null,
                    onClick = {
                        contraPosting = true
                        contraMessage = ""
                        scope.launch {
                            try {
                                val outBank = outgoing?.bankName?.let { bank ->
                                    outgoing.accountLast4?.let { last4 ->
                                        database.bankAccountDao().findByBankAndLast4(bank, last4)
                                    }
                                }
                                val inBank = incoming?.bankName?.let { bank ->
                                    incoming.accountLast4?.let { last4 ->
                                        database.bankAccountDao().findByBankAndLast4(bank, last4)
                                    }
                                }
                                val outLedgerId = outBank?.ledgerId
                                val inLedgerId = inBank?.ledgerId
                                if (outBank == null || inBank == null ||
                                    !outBank.isActive || !inBank.isActive ||
                                    outLedgerId.isNullOrBlank() || inLedgerId.isNullOrBlank()
                                ) {
                                    contraMessage = "Link both bank accounts to their own active bank ledgers in Accounts before posting this transfer."
                                } else {
                                    val outDraft = outgoing ?: error("Outgoing SMS draft is no longer available.")
                                    val inDraft = incoming ?: error("Incoming SMS draft is no longer available.")
                                    val contraDate = maxOf(outDraft.transactionDate, inDraft.transactionDate)
                                    val voucherId = UUID.randomUUID().toString()
                                    val entryId = UUID.randomUUID().toString()
                                    val journalLines = listOf(
                                        JournalLineEntity(
                                            lineId = UUID.randomUUID().toString(),
                                            entryId = entryId,
                                            ledgerId = inLedgerId,
                                            debitAmountPaise = candidate.amountPaise,
                                            creditAmountPaise = 0L
                                        ),
                                        JournalLineEntity(
                                            lineId = UUID.randomUUID().toString(),
                                            entryId = entryId,
                                            ledgerId = outLedgerId,
                                            debitAmountPaise = 0L,
                                            creditAmountPaise = candidate.amountPaise
                                        )
                                    )
                                    val voucher = VoucherEntity(
                                        voucherId = voucherId,
                                        voucherNumber = "",
                                        voucherType = "CONTRA",
                                        voucherDate = contraDate,
                                        narration = "Own account transfer: ${outDraft.bankName} XXXX${outDraft.accountLast4} to ${inDraft.bankName} XXXX${inDraft.accountLast4} [SMS pair]",
                                        externalReference = contraBankReference.trim().ifBlank { null }
                                            ?: outDraft.transactionReference ?: inDraft.transactionReference,
                                        referenceDate = contraReferenceDate.trim().takeIf { it.isNotBlank() }?.let { value ->
                                            runCatching { LocalDate.parse(value).atStartOfDay(IndianDateTime.zone).toInstant().toEpochMilli() }.getOrNull()
                                        },
                                        referenceNumber = contraReferenceNumber.trim().ifBlank { null },
                                        bookName = contraBookName.trim().ifBlank { null },
                                        preparedBy = contraPreparedBy.trim().ifBlank { null },
                                        approvedBy = contraApprovedBy.trim().ifBlank { null }
                                    )
                                    val entry = JournalEntryEntity(entryId, voucherId, contraDate)
                                    pendingContraCandidate = candidate
                                    pendingContraForm = Triple(voucher, entry, journalLines)
                                    selectedContraCandidate = null
                                    contraMessage = "Review the common Contra voucher form before posting."
                                }
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                contraMessage = exception.message ?: "Unable to post the confirmed transfer."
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

    pendingContraForm?.let { form ->
        CommonVoucherFormDialog(
            voucher = form.first,
            entry = form.second,
            journalLines = form.third,
            ledgers = BankLedgerSelector.select(ledgers, linkedBankLedgerIds),
            title = "Review Contra Voucher",
            confirmLabel = "Confirm and Post Contra",
            allowAddRemove = false,
            onDismiss = {
                pendingContraForm = null
                pendingContraCandidate = null
            },
            onSave = { updatedVoucher, _, updatedLines ->
                val debit = updatedLines.singleOrNull { it.debitAmountPaise > 0L }
                    ?: error("Contra requires one debit bank ledger.")
                val credit = updatedLines.singleOrNull { it.creditAmountPaise > 0L }
                    ?: error("Contra requires one credit bank ledger.")
                require(updatedLines.size == 2 && debit.debitAmountPaise == credit.creditAmountPaise) {
                    "Contra debit and credit amounts must match."
                }
                val candidate = pendingContraCandidate ?: error("Contra match is no longer available.")
                val metadata = SmsVoucherMetadata(
                    bookName = updatedVoucher.bookName,
                    referenceNumber = updatedVoucher.referenceNumber,
                    bankReference = updatedVoucher.externalReference,
                    referenceDate = updatedVoucher.referenceDate,
                    preparedBy = updatedVoucher.preparedBy,
                    approvedBy = updatedVoucher.approvedBy,
                    voucherNumber = updatedVoucher.voucherNumber
                )
                contraPosting = true
                scope.launch {
                    try {
                        val result = postingService.postConfirmedContraPair(
                            context = context,
                            outgoingDraftId = candidate.outgoingDraftId,
                            incomingDraftId = candidate.incomingDraftId,
                            outgoingBankLedgerId = credit.ledgerId,
                            incomingBankLedgerId = debit.ledgerId,
                            userConfirmed = true,
                            metadata = metadata,
                            editedAmountPaise = debit.debitAmountPaise,
                            editedVoucherDate = updatedVoucher.voucherDate,
                            editedNarration = updatedVoucher.narration
                        )
                        contraMessage = result.message
                        if (result.success) {
                            pendingContraForm = null
                            pendingContraCandidate = null
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        contraMessage = exception.message ?: "Unable to post the confirmed Contra."
                    } finally {
                        contraPosting = false
                    }
                }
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
            FinanceScreenHero(
                eyebrow = if (selectedDraftId == null) "Automation • Human confirmation" else "SMS • Transaction workspace",
                title = if (selectedDraftId == null) "SMS & UPI Review" else "Review Transaction",
                description = if (selectedDraftId == null)
                    "Select one message to open its full-screen review form. Original SMS evidence and accounting controls stay together."
                else
                    "Review the original message, correct its details, verify ledger mapping and confirm the voucher before posting."
            )
            if (selectedDraftId != null) {
                OutlinedButton(
                    onClick = { selectedDraftId = null },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("← Back to SMS Review list") }
            }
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

        if (selectedDraftId == null && contraCandidates.isNotEmpty()) {
            item {
                Text("Possible transfers between your own accounts", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Suggestions only. Check both original SMS messages. A confirmed pair creates one Contra voucher, never an expense or income.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                contraCandidates.forEach { candidate ->
                    val outgoing = pendingDrafts.firstOrNull { it.draftId == candidate.outgoingDraftId }
                    val incoming = pendingDrafts.firstOrNull { it.draftId == candidate.incomingDraftId }
                    Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("₹" + BigDecimal.valueOf(candidate.amountPaise, 2).toPlainString(), style = MaterialTheme.typography.titleLarge)
                            Text("From: ${outgoing?.bankName ?: "Unknown"} XXXX${outgoing?.accountLast4 ?: "----"}")
                            Text("To: ${incoming?.bankName ?: "Unknown"} XXXX${incoming?.accountLast4 ?: "----"}")
                            Text(candidate.matchReason, style = MaterialTheme.typography.bodySmall)
                            Button(
                                onClick = {
                                    contraMessage = ""
                                    selectedContraCandidate = candidate
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Review both SMS and confirm") }
                        }
                    }
                }
            }
        }


        if (selectedDraftId == null && crossChannelDuplicateCandidates.isNotEmpty()) {
            item {
                Text("Possible duplicate UPI and bank SMS", style = MaterialTheme.typography.titleMedium)
                Text(
                    "The same payment may have arrived from both your UPI app and bank. Review both original messages. Confirming keeps the bank SMS as the single transaction record and retains the UPI message as duplicate evidence.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                crossChannelDuplicateCandidates.forEach { candidate ->
                    val bankDraft = allDrafts.firstOrNull { it.draftId == candidate.bankDraftId }
                    val upiDraft = allDrafts.firstOrNull { it.draftId == candidate.upiDraftId }
                    if (bankDraft != null && upiDraft != null) {
                        Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "₹" + BigDecimal.valueOf(candidate.amountPaise, 2).toPlainString(),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text("Bank: ${bankDraft.bankName} • XXXX${bankDraft.accountLast4}")
                                Text("UPI app: ${upiDraft.senderAddress ?: "UPI"}")
                                Text("Bank SMS: ${bankDraft.originalMessage ?: bankDraft.narration}", style = MaterialTheme.typography.bodySmall)
                                Text("UPI SMS: ${upiDraft.originalMessage ?: upiDraft.narration}", style = MaterialTheme.typography.bodySmall)
                                Text(candidate.reason, style = MaterialTheme.typography.bodySmall)
                                Button(
                                    enabled = resolvingDuplicateId != upiDraft.draftId,
                                    onClick = {
                                        duplicateResolutionMessage = ""
                                        resolvingDuplicateId = upiDraft.draftId
                                        scope.launch {
                                            try {
                                                val result = duplicateResolutionService.confirmBankAndUpiDuplicate(
                                                    context = context,
                                                    bankDraftId = candidate.bankDraftId,
                                                    upiDraftId = candidate.upiDraftId
                                                )
                                                duplicateResolutionMessage = result.message
                                            } catch (exception: CancellationException) {
                                                throw exception
                                            } catch (exception: Exception) {
                                                duplicateResolutionMessage = exception.message
                                                    ?: "Unable to confirm this duplicate."
                                            } finally {
                                                resolvingDuplicateId = null
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (resolvingDuplicateId == upiDraft.draftId) "Linking..." else
                                            "Confirm same transaction — keep one posting"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (selectedDraftId == null && duplicateResolutionMessage.isNotBlank()) {
            item { Text(duplicateResolutionMessage, style = MaterialTheme.typography.bodySmall) }
        }

        if (selectedDraftId == null && lenderPaymentConfirmations.isNotEmpty()) {
            item {
                Text("Possible lender payment confirmations", style = MaterialTheme.typography.titleMedium)
                Text(
                    "A bank debit SMS and a lender receipt SMS can describe the same EMI. Confirm the pair below so only the bank debit is posted; the lender message is retained as supporting evidence.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                lenderPaymentConfirmations.forEach { candidate ->
                    val bankDraft = allDrafts.firstOrNull { it.draftId == candidate.bankDebitDraftId }
                    val lenderDraft = allDrafts.firstOrNull { it.draftId == candidate.lenderConfirmationDraftId }
                    if (bankDraft != null && lenderDraft != null) {
                        Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("₹" + BigDecimal.valueOf(candidate.amountPaise, 2).toPlainString(), style = MaterialTheme.typography.titleLarge)
                                Text("Bank debit: ${bankDraft.bankName ?: "Bank"} • XXXX${bankDraft.accountLast4 ?: "----"}")
                                Text("Lender confirmation: ${lenderDraft.merchantOrParty ?: lenderDraft.senderAddress ?: lenderDraft.narration}")
                                Text("Bank SMS: ${bankDraft.narration}", style = MaterialTheme.typography.bodySmall)
                                Text("Lender SMS: ${lenderDraft.narration}", style = MaterialTheme.typography.bodySmall)
                                Text(candidate.reason, style = MaterialTheme.typography.bodySmall)
                                Button(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                val currentBank = draftDao.getById(candidate.bankDebitDraftId)
                                                val currentLender = draftDao.getById(candidate.lenderConfirmationDraftId)
                                                if (currentBank == null || currentLender == null ||
                                                    currentLender.status !in setOf("PENDING_REVIEW", "READY") ||
                                                    currentBank.status !in setOf("PENDING_REVIEW", "READY", "POSTED")
                                                ) {
                                                    contraMessage = "These SMS drafts changed. Refresh and review them again."
                                                } else {
                                                    draftDao.update(
                                                        currentLender.copy(
                                                            status = "DUPLICATE",
                                                            duplicateOfDraftId = currentBank.draftId,
                                                            classificationReason = "User-confirmed lender receipt acknowledgement for the same bank debit. Do not post this SMS as a second transaction.",
                                                            updatedAt = System.currentTimeMillis()
                                                        )
                                                    )
                                                    contraMessage = "Lender confirmation linked. Post the bank debit only; do not post this receipt SMS separately."
                                                }
                                            } catch (exception: CancellationException) {
                                                throw exception
                                            } catch (exception: Exception) {
                                                contraMessage = exception.message ?: "Unable to link lender confirmation."
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Confirm same EMI payment — do not post twice") }
                            }
                        }
                    }
                }
                if (contraMessage.isNotBlank()) Text(contraMessage, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (selectedDraftId == null && duplicateDrafts.isNotEmpty()) {
            item {
                Text("Duplicate / suppressed SMS evidence", style = MaterialTheme.typography.titleMedium)
                Text(
                    "These original messages were linked to another transaction after confirmation. You can restore one to Pending Review if the match was incorrect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                duplicateDrafts.forEach { duplicate ->
                    Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("₹" + BigDecimal.valueOf(duplicate.amountPaise, 2).toPlainString())
                            Text("Linked to draft: ${duplicate.duplicateOfDraftId ?: "Not available"}")
                            Text(duplicate.originalMessage ?: duplicate.narration, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                enabled = undoingDuplicateId != duplicate.draftId,
                                onClick = {
                                    duplicateUndoMessage = ""
                                    undoingDuplicateId = duplicate.draftId
                                    scope.launch {
                                        try {
                                            val result = duplicateResolutionService.undoDuplicateResolution(
                                                context,
                                                duplicate.draftId
                                            )
                                            duplicateUndoMessage = result.message
                                        } catch (exception: CancellationException) {
                                            throw exception
                                        } catch (exception: Exception) {
                                            duplicateUndoMessage = exception.message
                                                ?: "Unable to restore this SMS."
                                        } finally {
                                            undoingDuplicateId = null
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (undoingDuplicateId == duplicate.draftId) "Restoring..." else "Restore to Pending Review")
                            }
                        }
                    }
                }
            }
        }
        if (selectedDraftId == null && duplicateUndoMessage.isNotBlank()) {
            item { Text(duplicateUndoMessage, style = MaterialTheme.typography.bodySmall) }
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
            items = pendingDrafts.filter { selectedDraftId == null || it.draftId == selectedDraftId },
            key = { it.draftId }
        ) { draft ->

            val direction = draft.direction.uppercase()

            val parentLedgerIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
            val bankLedgers = BankLedgerSelector.select(ledgers, linkedBankLedgerIds)

            val purpose = draft.confirmedPurpose ?: draft.suggestedPurpose
            val expectedCategoryType = when (purpose) {
                "LOAN_GIVEN", "LOAN_RECOVERY", "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "ASSET"
                "LOAN_RECEIVED", "LOAN_REPAYMENT", "CARD_BILL_SETTLEMENT", "EMI_PAYMENT", "CARD_PURCHASE" -> "LIABILITY"
                else -> when (direction) {
                    "DEBIT" -> "EXPENSE"
                    "CREDIT" -> "INCOME"
                    else -> ""
                }
            }

            // Keep the recommended account type at the top, but never hide other
            // postable ledgers. If the user selects a different classification,
            // the draft switches to explicit Dr/Cr mapping instead of blocking
            // the user behind an incorrect purpose-to-account suggestion.
            val categoryLedgers = ledgers.filter { it.isActive }

            val selectedBank =
                selectedBankLedgers[draft.draftId].orEmpty()

            val selectedCategory =
                selectedCategoryLedgers[draft.draftId].orEmpty()

            val isProcessing =
                processingDrafts[draft.draftId] == true

            if (selectedDraftId == null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "₹" + BigDecimal.valueOf(draft.amountPaise, 2).toPlainString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(draft.merchantOrParty ?: draft.senderAddress ?: "Unknown party", style = MaterialTheme.typography.titleMedium)
                        Text(
                            draft.originalMessage ?: draft.narration,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            listOfNotNull(draft.bankName, draft.accountLast4?.let { "XXXX" + it }, draft.suggestedPurpose.takeIf { it.isNotBlank() })
                                .joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Button(
                            onClick = { selectedDraftId = draft.draftId },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open full-screen review") }
                    }
                }
            } else {
            SmsDraftCard(
                draft = draft,
                allPostableLedgers = ledgers.filter { it.isActive && it.ledgerId !in parentLedgerIds },
                bankLedgers = bankLedgers,
                categoryLedgers = categoryLedgers,
                expenseLedgers = ledgers.filter { it.accountType.equals("EXPENSE", true) && it.ledgerId !in parentLedgerIds },
                selectedBankLedgerId = selectedBank,
                selectedCategoryLedgerId = selectedCategory,
                isProcessing = isProcessing,
                actionMessage = actionMessages[draft.draftId].orEmpty(),
                selectedPurpose = draft.confirmedPurpose.orEmpty(),
                scheduleMatches = scheduleMatchesByDraft[draft.draftId].orEmpty(),
                selectedScheduleId = selectedScheduleIds[draft.draftId].orEmpty(),
                suggestedInterestLedgerId = selectedScheduleIds[draft.draftId]
                    ?.let { id -> schedules.firstOrNull { it.scheduleId == id }?.categoryLedgerId },
                onScheduleSelected = { scheduleId ->
                    val schedule = schedules.firstOrNull { it.scheduleId == scheduleId }
                    if (schedule == null) {
                        actionMessages[draft.draftId] = "This schedule is no longer available."
                    } else {
                        selectedScheduleIds[draft.draftId] = scheduleId
                        schedule.bankLedgerId?.takeIf { id -> ledgers.any { it.ledgerId == id && it.isActive } }
                            ?.let { selectedBankLedgers[draft.draftId] = it }
                        when (schedule.scheduleType.uppercase(Locale.ROOT)) {
                            "EMI" -> {
                                schedule.linkedLedgerId?.takeIf { id -> ledgers.any { it.ledgerId == id && it.isActive } }
                                    ?.let { selectedCategoryLedgers[draft.draftId] = it }
                                scope.launch {
                                    val current = draftDao.getById(draft.draftId)
                                    if (current != null && current.status != "POSTED") {
                                        draftDao.update(current.copy(
                                            confirmedPurpose = "EMI_PAYMENT",
                                            requiresPurposeConfirmation = false,
                                            updatedAt = System.currentTimeMillis()
                                        ))
                                    }
                                }
                            }
                            "CREDIT_CARD" -> {
                                schedule.linkedLedgerId?.takeIf { id -> ledgers.any { it.ledgerId == id && it.isActive } }
                                    ?.let { selectedCategoryLedgers[draft.draftId] = it }
                                scope.launch {
                                    val current = draftDao.getById(draft.draftId)
                                    if (current != null && current.status != "POSTED") {
                                        draftDao.update(current.copy(
                                            confirmedPurpose = "CARD_BILL_SETTLEMENT",
                                            requiresPurposeConfirmation = false,
                                            updatedAt = System.currentTimeMillis()
                                        ))
                                    }
                                }
                            }
                            else -> schedule.categoryLedgerId
                                ?.takeIf { id -> ledgers.any { it.ledgerId == id && it.isActive } }
                                ?.let { selectedCategoryLedgers[draft.draftId] = it }
                        }
                        actionMessages[draft.draftId] =
                            "Applied schedule: ${schedule.title}. Review the suggested bank and category ledgers before posting."
                    }
                },
                onPurposeSelected = { purpose ->
                    selectedCategoryLedgers.remove(draft.draftId)
                    selectedScheduleIds.remove(draft.draftId)
                    scope.launch {
                        try {
                            val current = draftDao.getById(draft.draftId)
                            if (current != null && current.status != "POSTED") {
                                draftDao.update(current.copy(
                                    confirmedPurpose = purpose,
                                    requiresPurposeConfirmation = false,
                                    updatedAt = System.currentTimeMillis()
                                ))
                                actionMessages[draft.draftId] = "Purpose saved. Please verify the account/category before posting."
                            }
                        } catch (exception: Exception) {
                            actionMessages[draft.draftId] = exception.message ?: "Unable to save purpose."
                        }
                    }
                },
                onSaveDraft = { amountPaise, party, narration, transactionDate ->
                    if (amountPaise <= 0L || narration.isBlank() || transactionDate < 0L) {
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
                                            transactionDate = transactionDate,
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
                onMetadataChanged = { metadata ->
                    smsVoucherMetadataByDraft[draft.draftId] = metadata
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
                                categoryLedgerId = categoryId,
                                purpose = (draft.confirmedPurpose
                                    ?: draft.suggestedPurpose.takeIf { !draft.requiresPurposeConfirmation }
                                    ?: ""),
                                draftId = draft.draftId,
                                voucherId = draft.postedVoucherId
                            )
                            actionMessages[draft.draftId] = result.message
                            if (result.success) merchantRulesRefreshKey++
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
                onPostCardPurchase = { cardLiabilityLedgerId, expenseLedgerId, amountPaise, party, narration, transactionDate, metadata ->
                    if (cardLiabilityLedgerId.isBlank()) {
                        actionMessages[draft.draftId] = "Select the credit-card liability ledger first."
                    } else if (expenseLedgerId.isBlank()) {
                        actionMessages[draft.draftId] = "Select the expense category."
                    } else {
                        processingDrafts[draft.draftId] = true
                        scope.launch {
                            try {
                                val currentDraft = draftDao.getById(draft.draftId)
                                if (currentDraft == null) error("SMS draft no longer exists.")
                                draftDao.update(currentDraft.copy(transactionDate = transactionDate, updatedAt = System.currentTimeMillis()))
                                val result = postingService.postCardPurchaseDraft(
                                    context = context,
                                    draftId = draft.draftId,
                                    cardLiabilityLedgerId = cardLiabilityLedgerId,
                                    expenseLedgerId = expenseLedgerId,
                                    editedAmountPaise = amountPaise,
                                    editedParty = party,
                                    editedNarration = narration,
                                    metadata = metadata
                                )
                                val scheduleMessage = if (result.success) {
                                    advanceSelectedSchedule(draft.draftId, transactionDate)
                                } else null
                                actionMessages[draft.draftId] = result.message + scheduleMessage.orEmpty()
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                actionMessages[draft.draftId] = exception.message ?: "Unable to post card purchase."
                            } finally {
                                processingDrafts[draft.draftId] = false
                            }
                        }
                    }
                },
                onPostEmi = { bankLedgerId, loanLiabilityLedgerId, principal, interest, charges, interestLedgerId, chargesLedgerId, amountPaise, party, narration, transactionDate, metadata ->
                    if (bankLedgerId.isBlank()) {
                        actionMessages[draft.draftId] = "Select or link the bank account first."
                    } else if (loanLiabilityLedgerId.isBlank()) {
                        actionMessages[draft.draftId] = "Select the loan liability ledger linked to your loan register."
                    } else {
                        processingDrafts[draft.draftId] = true
                        scope.launch {
                            try {
                                val currentDraft = draftDao.getById(draft.draftId)
                                if (currentDraft == null) error("SMS draft no longer exists.")
                                draftDao.update(currentDraft.copy(transactionDate = transactionDate, updatedAt = System.currentTimeMillis()))
                                val result = postingService.postEmiDraft(
                                    context = context,
                                    draftId = draft.draftId,
                                    bankLedgerId = bankLedgerId,
                                    loanLiabilityLedgerId = loanLiabilityLedgerId,
                                    interestExpenseLedgerId = interestLedgerId.ifBlank { null },
                                    chargesExpenseLedgerId = chargesLedgerId.ifBlank { null },
                                    principalPaise = principal,
                                    interestPaise = interest,
                                    chargesPaise = charges,
                                    editedAmountPaise = amountPaise,
                                    editedParty = party,
                                    editedNarration = narration,
                                    metadata = metadata
                                )
                                val scheduleMessage = if (result.success) {
                                    advanceSelectedSchedule(draft.draftId, transactionDate)
                                } else null
                                actionMessages[draft.draftId] = result.message + scheduleMessage.orEmpty()
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                actionMessages[draft.draftId] = exception.message ?: "Unable to post EMI."
                            } finally {
                                processingDrafts[draft.draftId] = false
                            }
                        }
                    }
                },
                onPostManual = { debitLedgerId, creditLedgerId, amountPaise, party, narration, transactionDate, metadata ->
                    processingDrafts[draft.draftId] = true
                    scope.launch {
                        try {
                            val currentDraft = draftDao.getById(draft.draftId)
                            if (currentDraft == null) error("SMS draft no longer exists.")
                            draftDao.update(currentDraft.copy(transactionDate = transactionDate, updatedAt = System.currentTimeMillis()))
                            val result = postingService.postDraft(
                                context = context,
                                draftId = draft.draftId,
                                bankLedgerId = debitLedgerId,
                                categoryLedgerId = creditLedgerId,
                                allowManualLedgerMapping = true,
                                editedAmountPaise = amountPaise,
                                editedParty = party,
                                editedNarration = narration,
                                metadata = metadata
                            )
                            val scheduleMessage = if (result.success) {
                                advanceSelectedSchedule(draft.draftId, transactionDate)
                            } else null
                            actionMessages[draft.draftId] = result.message + scheduleMessage.orEmpty()
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            actionMessages[draft.draftId] = exception.message ?: "Unable to post manual ledger mapping."
                        } finally {
                            processingDrafts[draft.draftId] = false
                        }
                    }
                },
                onPost = { editedBankLedgerId, editedCategoryLedgerId, amountPaise, party, narration, transactionDate, metadata ->
                    if ((draft.confirmedPurpose ?: draft.suggestedPurpose) == "EMI_PAYMENT") {
                        actionMessages[draft.draftId] = "Use the EMI split panel to confirm principal, interest and charges."
                        return@SmsDraftCard
                    }
                    if ((draft.confirmedPurpose ?: draft.suggestedPurpose) == "CARD_PURCHASE") {
                        actionMessages[draft.draftId] = "Use the credit-card purchase panel to select the card liability and expense."
                        return@SmsDraftCard
                    }
                    if (editedBankLedgerId.isBlank()) { actionMessages[draft.draftId] = "Please select or create the bank account first."; return@SmsDraftCard }
                    if (editedCategoryLedgerId.isBlank()) { actionMessages[draft.draftId] = "Please select an income or expense category."; return@SmsDraftCard }
                    if (direction != "DEBIT" && direction != "CREDIT") { actionMessages[draft.draftId] = "This transaction type requires manual accounting review."; return@SmsDraftCard }
                    if (amountPaise <= 0L || narration.isBlank()) {
                        actionMessages[draft.draftId] = "Enter a valid corrected amount and narration before posting."
                        return@SmsDraftCard
                    }
                    processingDrafts[draft.draftId] = true
                    scope.launch {
                        try {
                            val current = draftDao.getById(draft.draftId)
                            if (current == null || current.status in setOf("POSTED", "IGNORED", "DUPLICATE")) {
                                actionMessages[draft.draftId] = "This draft can no longer be posted. Refresh and review again."
                            } else {
                                val corrected = current.copy(
                                    amountPaise = amountPaise,
                                    merchantOrParty = party.trim().ifBlank { null },
                                    narration = narration.trim(),
                                    transactionDate = transactionDate,
                                    updatedAt = System.currentTimeMillis()
                                )
                                draftDao.update(corrected)
                                selectedBankLedgers[draft.draftId] = editedBankLedgerId
                                selectedCategoryLedgers[draft.draftId] = editedCategoryLedgerId
                                val group = com.acctnaveen.familyaccounting.domain.accounting.SmsTransactionGrouping
                                    .findSimilarPendingDrafts(
                                        corrected,
                                        pendingDrafts.map { if (it.draftId == corrected.draftId) corrected else it }
                                    )
                                smsVoucherMetadataByDraft[draft.draftId] = metadata
                        similarDraftIds = group.map { it.draftId }.distinct()
                                similarConfirmedPurpose = (corrected.confirmedPurpose ?: corrected.suggestedPurpose)
                                    .trim().uppercase(Locale.ROOT)
                                selectedSimilarDraftIds.clear()
                                group.forEach { candidate ->
                                    val id = candidate.draftId
                                    if (candidate.confirmedPurpose.isNullOrBlank() ||
                                        selectedCategoryLedgers[id].isNullOrBlank()
                                    ) {
                                        selectedCategoryLedgers[id] = editedCategoryLedgerId
                                    }
                                    if (selectedBankLedgers[id].orEmpty().isNotBlank() &&
                                        selectedCategoryLedgers[id].orEmpty().isNotBlank() &&
                                        (candidate.direction.equals("DEBIT", true) ||
                                            candidate.direction.equals("CREDIT", true))
                                    ) {
                                        selectedSimilarDraftIds[id] = true
                                    }
                                }
                                actionMessages[draft.draftId] = "Your corrected details are saved. Review the selected drafts before posting."
                                showSimilarTransactionsDialog = true
                            }
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            actionMessages[draft.draftId] = exception.message
                                ?: "Unable to save corrected SMS details before posting."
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
@OptIn(ExperimentalFoundationApi::class)
private fun SmsDraftCard(
    draft: DraftTransactionEntity,
    allPostableLedgers: List<LedgerEntity>,
    bankLedgers: List<LedgerEntity>,
    categoryLedgers: List<LedgerEntity>,
    expenseLedgers: List<LedgerEntity>,
    selectedBankLedgerId: String,
    selectedCategoryLedgerId: String,
    isProcessing: Boolean,
    actionMessage: String,
    selectedPurpose: String,
    scheduleMatches: List<FinancialScheduleMatch>,
    selectedScheduleId: String,
    suggestedInterestLedgerId: String?,
    onScheduleSelected: (String) -> Unit,
    onPurposeSelected: (String) -> Unit,
    onSaveDraft: (Long, String, String, Long) -> Unit,
    onBankSelected: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onMetadataChanged: (SmsVoucherMetadata) -> Unit,
    onSaveCategoryRule: () -> Unit,
    onPostEmi: (String, String, Long, Long, Long, String, String, Long, String, String, Long, SmsVoucherMetadata) -> Unit,
    onPostCardPurchase: (String, String, Long, String, String, Long, SmsVoucherMetadata) -> Unit,
    onPostManual: (String, String, Long, String, String, Long, SmsVoucherMetadata) -> Unit,
    onPost: (String, String, Long, String, String, Long, SmsVoucherMetadata) -> Unit,
    onIgnore: () -> Unit
) {

    val direction = draft.direction.uppercase()

    val purposeForLabel = (draft.confirmedPurpose ?: selectedPurpose.ifBlank { draft.suggestedPurpose })
        .trim().uppercase(Locale.ROOT)
    val directionLabel = when (direction) {
        "DEBIT" -> when (purposeForLabel) {
            "CASH_WITHDRAWAL" -> "Cash withdrawal / Bank to cash"
            "LOAN_GIVEN" -> "Money given / Loan receivable"
            "LOAN_REPAYMENT", "LOAN_REPAYMENT_WITH_INTEREST", "EMI_PAYMENT" -> "Loan repayment"
            "CARD_BILL_SETTLEMENT" -> "Credit card bill payment"
            else -> "Money Out / Payment"
        }
        "CREDIT" -> when (purposeForLabel) {
            "CASH_DEPOSIT" -> "Cash deposit / Cash to bank"
            "LOAN_RECOVERY" -> "Money received / Loan recovery"
            "LOAN_RECEIVED" -> "Borrowed money received"
            "REIMBURSEMENT" -> "Reimbursement received"
            else -> "Money In / Receipt"
        }
        "REFUND" -> "Refund - Match original purchase before posting"
        "REVERSAL" -> "Reversal - Match original voucher before posting"
        "TRANSFER" -> "Own Account Transfer - Manual Review Required"
        "REMINDER" -> "Upcoming payment reminder - Not a completed transaction"
        else -> when (draft.eventKind) {
            "FAILED_TRANSACTION" -> "Failed payment - Not posted"
            "REFUND" -> "Refund - Match original purchase before posting"
            "REVERSAL" -> "Reversal - Match original voucher before posting"
            else -> "Unknown - Manual Review Required"
        }
    }

    val directionColor = when (direction) {
        "DEBIT", "CREDIT" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }

    val chosenPurpose = selectedPurpose.ifBlank { draft.suggestedPurpose }
    val isEmiWorkflow = chosenPurpose in setOf("EMI_PAYMENT", "LOAN_REPAYMENT_WITH_INTEREST")
    val isCardPurchaseWorkflow = chosenPurpose == "CARD_PURCHASE"
    val specialWorkflowRequired = chosenPurpose in setOf(
        "CARD_PURCHASE", "OWN_ACCOUNT_TRANSFER",
        "LOAN_REPAYMENT_WITH_INTEREST", "REFUND", "REVERSAL", "OTHER"
    )
    val needsPurposeConfirmation = draft.requiresPurposeConfirmation ||
        draft.counterpartyType == "PERSON" || draft.suggestedPurpose == "UNKNOWN"
    val canPost = (direction == "DEBIT" || direction == "CREDIT") &&
        !specialWorkflowRequired && !isEmiWorkflow && !isCardPurchaseWorkflow &&
        (!needsPurposeConfirmation || selectedPurpose.isNotBlank())

    var editedTransactionDate by remember(draft.draftId) {
        mutableStateOf(Instant.ofEpochMilli(draft.transactionDate).atZone(IndianDateTime.zone).toLocalDate().toString())
    }
    val editedTransactionDateMillis = runCatching {
        LocalDate.parse(editedTransactionDate.trim()).atStartOfDay(IndianDateTime.zone).toInstant().toEpochMilli()
    }.getOrNull()
    var availableLedgers by remember(draft.draftId, categoryLedgers) {
        mutableStateOf(categoryLedgers)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val assistantDetailsRequester = remember(draft.draftId) { BringIntoViewRequester() }
    val assistantPurposeRequester = remember(draft.draftId) { BringIntoViewRequester() }
    val assistantBankRequester = remember(draft.draftId) { BringIntoViewRequester() }
    val assistantCategoryRequester = remember(draft.draftId) { BringIntoViewRequester() }
    val assistantPreviewRequester = remember(draft.draftId) { BringIntoViewRequester() }
    fun jumpToAssistantTarget(target: SmsAssistantTarget) {
        val requester = when (target) {
            SmsAssistantTarget.DETAILS -> assistantDetailsRequester
            SmsAssistantTarget.PURPOSE -> assistantPurposeRequester
            SmsAssistantTarget.BANK -> assistantBankRequester
            SmsAssistantTarget.CATEGORY -> assistantCategoryRequester
            SmsAssistantTarget.PREVIEW -> assistantPreviewRequester
        }
        scope.launch { requester.bringIntoView() }
    }
    var showBankSetupDialog by remember(draft.draftId) { mutableStateOf(false) }
    var bankLast4 by remember(draft.draftId) { mutableStateOf(draft.accountLast4.orEmpty()) }
    var bankSetupInProgress by remember(draft.draftId) { mutableStateOf(false) }
    var bankSetupError by remember(draft.draftId) { mutableStateOf("") }
    var editedAmount by remember(draft.draftId) {
        mutableStateOf(BigDecimal.valueOf(draft.amountPaise, 2).toPlainString())
    }
    var editedParty by remember(draft.draftId) {
        mutableStateOf(draft.merchantOrParty.orEmpty())
    }
    var editedNarration by remember(draft.draftId) {
        mutableStateOf(draft.narration)
    }
    var metadataBookName by rememberSaveable(draft.draftId) { mutableStateOf("") }
    var metadataReferenceNumber by rememberSaveable(draft.draftId) { mutableStateOf("") }
    var metadataBankReference by rememberSaveable(draft.draftId) { mutableStateOf(draft.transactionReference.orEmpty()) }
    var metadataReferenceDate by rememberSaveable(draft.draftId) { mutableStateOf("") }
    var metadataPreparedBy by rememberSaveable(draft.draftId) { mutableStateOf("") }
    var metadataApprovedBy by rememberSaveable(draft.draftId) { mutableStateOf("") }
    val smsVoucherMetadata = remember(metadataBookName, metadataReferenceNumber, metadataBankReference, metadataReferenceDate, metadataPreparedBy, metadataApprovedBy) {
        SmsVoucherMetadata(
            bookName = metadataBookName.trim().ifBlank { null },
            referenceNumber = metadataReferenceNumber.trim().ifBlank { null },
            bankReference = metadataBankReference.trim().ifBlank { null },
            referenceDate = metadataReferenceDate.trim().takeIf { it.isNotBlank() }?.let { value ->
                runCatching { LocalDate.parse(value).atStartOfDay(IndianDateTime.zone).toInstant().toEpochMilli() }.getOrNull()
            },
            referenceDateInvalid = metadataReferenceDate.isNotBlank() && runCatching { LocalDate.parse(metadataReferenceDate.trim()) }.isFailure,
            preparedBy = metadataPreparedBy.trim().ifBlank { null },
            approvedBy = metadataApprovedBy.trim().ifBlank { null }
        )
    }
    LaunchedEffect(smsVoucherMetadata) {
        onMetadataChanged(smsVoucherMetadata)
    }

    var emiPrincipalText by remember(draft.draftId) { mutableStateOf("") }
    var emiInterestText by remember(draft.draftId) { mutableStateOf("") }
    var emiChargesText by remember(draft.draftId) { mutableStateOf("0.00") }
    var emiInterestLedgerId by remember(draft.draftId, suggestedInterestLedgerId) {
        mutableStateOf(suggestedInterestLedgerId.orEmpty())
    }
    var emiChargesLedgerId by remember(draft.draftId) { mutableStateOf("") }
    var manualMappingEnabled by remember(draft.draftId) { mutableStateOf(false) }
    var selectedCardExpenseLedgerId by remember(draft.draftId) { mutableStateOf("") }
    var manualDebitLedgerId by remember(draft.draftId) { mutableStateOf("") }
    var manualCreditLedgerId by remember(draft.draftId) { mutableStateOf("") }
    var pendingCommonVoucher by remember(draft.draftId) {
        mutableStateOf<Triple<VoucherEntity, JournalEntryEntity, List<JournalLineEntity>>?>(null)
    }
    var pendingCommonWorkflow by remember(draft.draftId) { mutableStateOf("") }
    var pendingCommonLineRoles by remember(draft.draftId) { mutableStateOf<Map<String, String>>(emptyMap()) }

    fun openCommonSmsForm(
        voucherType: String,
        dateMillis: Long,
        narrationText: String,
        specs: List<SmsCommonLineSpec>,
        workflow: String
    ) {
        val voucherId = UUID.randomUUID().toString()
        val entryId = UUID.randomUUID().toString()
        val roles = mutableMapOf<String, String>()
        val journalLines = specs.map { spec ->
            val lineId = UUID.randomUUID().toString()
            roles[spec.role] = lineId
            JournalLineEntity(
                lineId = lineId,
                entryId = entryId,
                ledgerId = spec.ledgerId,
                debitAmountPaise = spec.debitPaise,
                creditAmountPaise = spec.creditPaise
            )
        }
        val voucher = VoucherEntity(
            voucherId = voucherId,
            voucherNumber = "",
            voucherType = voucherType,
            voucherDate = dateMillis,
            narration = narrationText,
            externalReference = smsVoucherMetadata.bankReference ?: draft.transactionReference,
            referenceDate = smsVoucherMetadata.referenceDate,
            referenceNumber = smsVoucherMetadata.referenceNumber,
            bookName = smsVoucherMetadata.bookName,
            preparedBy = smsVoucherMetadata.preparedBy,
            approvedBy = smsVoucherMetadata.approvedBy
        )
        val entry = JournalEntryEntity(
            entryId = entryId,
            voucherId = voucherId,
            postingDate = dateMillis
        )
        pendingCommonWorkflow = workflow
        pendingCommonLineRoles = roles
        pendingCommonVoucher = Triple(voucher, entry, journalLines)
    }

    fun parseEmiAmount(value: String): Long? = runCatching {
        BigDecimal(value.trim()).setScale(2, java.math.RoundingMode.UNNECESSARY)
            .movePointRight(2).longValueExact()
    }.getOrNull()

    val emiPrincipalPaise = parseEmiAmount(emiPrincipalText)
    val emiInterestPaise = parseEmiAmount(emiInterestText)
    val emiChargesPaise = parseEmiAmount(emiChargesText)
    val emiSplitTotal = if (emiPrincipalPaise != null && emiInterestPaise != null && emiChargesPaise != null) {
        runCatching { Math.addExact(Math.addExact(emiPrincipalPaise, emiInterestPaise), emiChargesPaise) }.getOrNull()
    } else null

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
    val assistantPostingError = actionMessage.takeIf { message ->
        listOf("unable", "failed", "invalid", "cannot", "must", "inactive", "duplicate", "not found", "not linked", "not selected", "not active", "not postable", "not balanced", "mismatch", "rejected", "requires", "no active", "no longer")
            .any { message.contains(it, ignoreCase = true) } &&
            !message.contains("successfully", ignoreCase = true)
    }.orEmpty()
    var assistantConfirmedTargets by remember(
        draft.draftId,
        draft.eventKind,
        draft.suggestedPurpose,
        draft.confirmedPurpose,
        direction,
        needsPurposeConfirmation,
        editedTransactionDate,
        editedAmountPaise,
        editedNarration,
        selectedPurpose,
        selectedBankLedgerId,
        selectedCategoryLedgerId,
        selectedCardExpenseLedgerId,
        manualMappingEnabled,
        manualDebitLedgerId,
        manualCreditLedgerId,
        emiPrincipalPaise,
        emiInterestPaise,
        emiChargesPaise,
        emiInterestLedgerId,
        emiChargesLedgerId,
        emiSplitTotal
    ) { mutableStateOf(emptySet<SmsAssistantTarget>()) }
    val assistantGuidance = SmsVoucherAssistantGuide.evaluate(
        eventKind = draft.eventKind,
        direction = direction,
        purpose = selectedPurpose,
        suggestedPurpose = draft.suggestedPurpose,
        manualLedgersDistinct = manualDebitLedgerId != manualCreditLedgerId,
        confirmedTargets = assistantConfirmedTargets,
        purposeAlreadyConfirmed = draft.confirmedPurpose != null,
        purposeConfirmationRequired = needsPurposeConfirmation,
        bankLedgerSelected = selectedBankLedgerId.isNotBlank(),
        categoryLedgerSelected = selectedCategoryLedgerId.isNotBlank(),
        cardExpenseLedgerSelected = selectedCardExpenseLedgerId.isNotBlank(),
        requiresBankLedger = !isCardPurchaseWorkflow && !manualMappingEnabled,
        isCardPurchaseWorkflow = isCardPurchaseWorkflow,
        amountValid = editedAmountPaise != null && editedAmountPaise > 0L,
        dateValid = editedTransactionDateMillis != null,
        narrationValid = editedNarration.isNotBlank(),
        isEmiWorkflow = isEmiWorkflow,
        emiSplitMatches = !isEmiWorkflow || (
            emiPrincipalPaise != null && emiPrincipalPaise > 0L &&
                emiInterestPaise != null && emiInterestPaise >= 0L &&
                emiChargesPaise != null && emiChargesPaise >= 0L &&
                emiSplitTotal != null && emiSplitTotal == editedAmountPaise &&
                selectedCategoryLedgerId.isNotBlank() && emiInterestLedgerId.isNotBlank() &&
                (emiChargesPaise == 0L || emiChargesLedgerId.isNotBlank())
        ),
        manualMapping = manualMappingEnabled,
        manualDebitSelected = manualDebitLedgerId.isNotBlank(),
        manualCreditSelected = manualCreditLedgerId.isNotBlank(),
        postingError = assistantPostingError
    )

    if (showBankSetupDialog) {
        AlertDialog(
            onDismissRequest = { if (!bankSetupInProgress) showBankSetupDialog = false },
            title = { Text("Add detected bank account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bank: ${draft.bankName.orEmpty()}")
                    OutlinedTextField(
                        value = bankLast4,
                        onValueChange = { bankLast4 = it.filter(Char::isDigit).take(4); bankSetupError = "" },
                        label = { Text("Account last 4 digits") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Only the last four digits are stored. The full account number is never requested.", style = MaterialTheme.typography.bodySmall)
                    if (bankSetupError.isNotBlank()) Text(bankSetupError, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(
                    enabled = !bankSetupInProgress && bankLast4.length == 4,
                    onClick = {
                        bankSetupInProgress = true
                        bankSetupError = ""
                        scope.launch {
                            try {
                                val result = SmsBankAccountSetupService().createOrLink(
                                    DatabaseProvider.getDatabase(context.applicationContext),
                                    draft.bankName.orEmpty(),
                                    bankLast4
                                )
                                availableLedgers = (availableLedgers + result.ledger).distinctBy { it.ledgerId }
                                onBankSelected(result.ledger.ledgerId)
                                showBankSetupDialog = false
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                bankSetupError = exception.message ?: "Unable to add this bank account."
                            } finally {
                                bankSetupInProgress = false
                            }
                        }
                    }
                ) { Text(if (bankSetupInProgress) "Adding..." else "Create and link bank") }
            },
            dismissButton = {
                TextButton(enabled = !bankSetupInProgress, onClick = { showBankSetupDialog = false }) { Text("Cancel") }
            }
        )
    }

    SmsVoucherAssistantPanel(
        guidance = assistantGuidance,
        onJump = ::jumpToAssistantTarget,
        onConfirmStep = { target -> assistantConfirmedTargets = assistantConfirmedTargets + target },
        onRejectStep = { target -> assistantConfirmedTargets = assistantConfirmedTargets - target },
        modifier = Modifier.fillMaxWidth()
    )

    VoucherMetadataFields(
        bookName = metadataBookName,
        onBookNameChange = { metadataBookName = it },
        referenceNumber = metadataReferenceNumber,
        onReferenceNumberChange = { metadataReferenceNumber = it },
        referenceDate = metadataReferenceDate,
        onReferenceDateChange = { metadataReferenceDate = it },
        bankReference = metadataBankReference,
        onBankReferenceChange = { metadataBankReference = it },
        preparedBy = metadataPreparedBy,
        onPreparedByChange = { metadataPreparedBy = it },
        approvedBy = metadataApprovedBy,
        onApprovedByChange = { metadataApprovedBy = it },
        modifier = Modifier.fillMaxWidth()
    )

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

            if (scheduleMatches.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Possible saved schedule matches", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Apply a schedule to prefill its linked ledgers. This does not post automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        scheduleMatches.forEach { match ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(match.schedule.title, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${match.confidencePercent}% • ${match.matchReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Due ${Instant.ofEpochMilli(match.schedule.nextDueDate).atZone(ZoneId.of("Asia/Kolkata")).format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN")))}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Button(
                                    enabled = !isProcessing && selectedScheduleId != match.schedule.scheduleId,
                                    onClick = { onScheduleSelected(match.schedule.scheduleId) }
                                ) {
                                    Text(if (selectedScheduleId == match.schedule.scheduleId) "Applied" else "Apply")
                                }
                            }
                        }
                    }
                }
            }

            if (!draft.classificationReason.isNullOrBlank()) {
                Text(
                    text = draft.classificationReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (specialWorkflowRequired && !manualMappingEnabled) {
                Text(
                    when (chosenPurpose) {
                        "CARD_PURCHASE" -> "Card purchase needs a credit-card liability account. It must not reduce your bank balance as an ordinary payment."
                        "EMI_PAYMENT", "LOAN_REPAYMENT_WITH_INTEREST" -> "Confirm the principal, interest and charges from your lender schedule before posting. The SMS total alone is not enough."
                        "REFUND", "REVERSAL" -> "Match this refund/reversal to the original transaction before posting. No new income voucher should be created."
                        "OTHER" -> "This purpose needs manual review. No automatic voucher will be created."
                        else -> "This transfer needs both account sides matched and must be posted as a single Contra voucher."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            DraftDetailRow(
                label = "Confidence",
                value = "${draft.confidenceScore}%"
            )

            if (needsPurposeConfirmation && !manualMappingEnabled) {
                var purposeMenuExpanded by remember(draft.draftId) { mutableStateOf(false) }
                val purposeChoices = listOf(
                    "PERSONAL_EXPENSE" to "Personal expense / service",
                    "PURCHASE" to "Purchase",
                    "SHARED_EXPENSE" to "Shared expense / contribution",
                    "FAMILY_TRANSFER" to "Family transfer",
                    "GIFT_OR_SUPPORT" to "Gift / family support",
                    "CASH_WITHDRAWAL" to "ATM cash withdrawal (bank to cash)",
                    "CASH_DEPOSIT" to "Cash deposit (cash to bank)",
                    "OWN_ACCOUNT_TRANSFER" to "Transfer between my own accounts (Contra)",
                    "LOAN_GIVEN" to "Loan given (principal)",
                    "LOAN_RECEIVED" to "Loan received (principal)",
                    "LOAN_REPAYMENT" to "Principal repayment only (excludes interest)",
                    "LOAN_REPAYMENT_WITH_INTEREST" to "Repayment including interest (split required)",
                    "EMI_PAYMENT" to "EMI total (principal / interest split required)",
                    "LOAN_RECOVERY" to "Receive back money previously lent (loan / advance recovery)",
                    "REIMBURSEMENT" to "Reimbursement received",
                    "REFUND" to "Refund",
                    "CARD_BILL_SETTLEMENT" to "Credit card bill payment",
                    "BILL_PAYMENT" to "Bill payment",
                    "BANK_CHARGES" to "Bank charges",
                    "SALARY_OR_INCOME" to "Income",
                    "OTHER" to "Other / review manually"
                ).filter { (value, _) ->
                    when (direction) {
                        "DEBIT" -> value !in setOf(
                            "LOAN_RECEIVED", "LOAN_RECOVERY", "CASH_DEPOSIT", "REIMBURSEMENT",
                            "REFUND", "SALARY_OR_INCOME", "INTEREST_INCOME"
                        )
                        "CREDIT" -> value !in setOf(
                            "PERSONAL_EXPENSE", "PURCHASE", "CASH_WITHDRAWAL", "LOAN_GIVEN",
                            "LOAN_REPAYMENT", "LOAN_REPAYMENT_WITH_INTEREST",
                            "EMI_PAYMENT", "CARD_BILL_SETTLEMENT", "BILL_PAYMENT", "BANK_CHARGES", "REFUND"
                        )
                        else -> false
                    }
                }
                Text(
                    "Confirm the purpose of this UPI/person transaction",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.bringIntoViewRequester(assistantPurposeRequester)
                )
                Text(
                    "The payment direction and UPI ID do not tell us whether this is a loan, expense, gift or shared payment.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { purposeMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(purposeChoices.firstOrNull { it.first == selectedPurpose }?.second
                        ?: "Select transaction purpose")
                }
                DropdownMenu(
                    expanded = purposeMenuExpanded,
                    onDismissRequest = { purposeMenuExpanded = false }
                ) {
                    purposeChoices.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                purposeMenuExpanded = false
                                onPurposeSelected(value)
                            }
                        )
                    }
                }
            }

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

            Text("Correct extracted details before posting", style = MaterialTheme.typography.titleSmall, modifier = Modifier.bringIntoViewRequester(assistantDetailsRequester))
            OutlinedTextField(
                value = editedTransactionDate,
                onValueChange = { editedTransactionDate = it },
                label = { Text("Transaction date (YYYY-MM-DD)") },
                supportingText = { Text("This date will be used for voucher numbering, financial year and reports.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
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
                        editedTransactionDateMillis?.let { date -> onSaveDraft(it, editedParty, editedNarration, date) }
                    }
                },
                enabled = !isProcessing && editedAmountPaise != null &&
                    editedAmountPaise > 0L && editedNarration.isNotBlank() && editedTransactionDateMillis != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Draft Corrections")
            }

            if (!isCardPurchaseWorkflow && !manualMappingEnabled) {
                Text(
                    text = "Select Bank Account",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.bringIntoViewRequester(assistantBankRequester)
                )
                LedgerPickerWithCreate(
                    ledgers = availableLedgers,
                    selectedLedgerId = selectedBankLedgerId,
                    enabled = !isProcessing,
                    requiredAccountType = "ASSET",
                    initialAccountType = "ASSET",
                    placeholder = "Select or create bank / cash ledger",
                    onSelected = onBankSelected,
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        onBankSelected(created.ledgerId)
                    }
                )
                if (!draft.bankName.isNullOrBlank() && selectedBankLedgerId.isBlank()) {
                    OutlinedButton(
                        onClick = {
                            bankLast4 = draft.accountLast4.orEmpty()
                            bankSetupError = ""
                            showBankSetupDialog = true
                        },
                        enabled = !isProcessing && !bankSetupInProgress,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("＋ Add ${draft.bankName} to Bank Accounts") }
                }
            }

            if (!isCardPurchaseWorkflow && !manualMappingEnabled) {
                Text(
                    "Unmapped bank accounts can be added here. Confirm the last four digits; the app creates and links a bank ledger under Assets → Current Assets → Bank Accounts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isEmiWorkflow && !manualMappingEnabled) {
                Text("EMI accounting split", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Use the lender statement or amortisation schedule. Do not estimate principal or interest from the bank SMS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DraftDetailRow(
                    label = "Bank SMS total",
                    value = "₹" + BigDecimal.valueOf(editedAmountPaise ?: draft.amountPaise, 2).toPlainString()
                )
                Text("Loan liability ledger", style = MaterialTheme.typography.labelLarge, modifier = Modifier.bringIntoViewRequester(assistantCategoryRequester))
                LedgerPickerWithCreate(
                    ledgers = availableLedgers,
                    selectedLedgerId = selectedCategoryLedgerId,
                    enabled = !isProcessing,
                    requiredAccountType = "LIABILITY",
                    initialAccountType = "LIABILITY",
                    placeholder = "Select or create loan liability ledger",
                    onSelected = onCategorySelected,
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        onCategorySelected(created.ledgerId)
                    }
                )
                OutlinedTextField(
                    value = emiPrincipalText,
                    onValueChange = { emiPrincipalText = it },
                    label = { Text("Principal repaid (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emiInterestText,
                    onValueChange = { emiInterestText = it },
                    label = { Text("Interest (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LedgerPickerWithCreate(
                    ledgers = availableLedgers,
                    selectedLedgerId = emiInterestLedgerId,
                    enabled = !isProcessing,
                    requiredAccountType = "EXPENSE",
                    initialAccountType = "EXPENSE",
                    placeholder = "Select or create interest expense ledger",
                    onSelected = { emiInterestLedgerId = it },
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        emiInterestLedgerId = created.ledgerId
                    }
                )
                OutlinedTextField(
                    value = emiChargesText,
                    onValueChange = { emiChargesText = it },
                    label = { Text("Other charges (₹, enter 0 if none)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LedgerPickerWithCreate(
                    ledgers = availableLedgers,
                    selectedLedgerId = emiChargesLedgerId,
                    enabled = !isProcessing,
                    requiredAccountType = "EXPENSE",
                    initialAccountType = "EXPENSE",
                    placeholder = "Select or create charges expense ledger",
                    onSelected = { emiChargesLedgerId = it },
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        emiChargesLedgerId = created.ledgerId
                    }
                )
                val splitMatches = emiSplitTotal == editedAmountPaise && (emiPrincipalPaise ?: 0L) > 0L &&
                    (emiInterestPaise ?: -1L) >= 0L && (emiChargesPaise ?: -1L) >= 0L &&
                    ((emiInterestPaise ?: 0L) == 0L || emiInterestLedgerId.isNotBlank()) &&
                    ((emiChargesPaise ?: 0L) == 0L || emiChargesLedgerId.isNotBlank())
                Text(
                    if (emiSplitTotal != null) {
                        "Split total: ₹" + BigDecimal.valueOf(emiSplitTotal, 2).toPlainString() +
                            if (splitMatches) " — matches SMS" else " — does not match SMS"
                    } else "Enter valid amounts with up to two decimal places.",
                    color = if (splitMatches) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                if (splitMatches) {
                    Text("Dr Loan Liability  ₹" + BigDecimal.valueOf(emiPrincipalPaise!!, 2).toPlainString())
                    if (emiInterestPaise!! > 0L) Text("Dr Interest Expense  ₹" + BigDecimal.valueOf(emiInterestPaise, 2).toPlainString())
                    if (emiChargesPaise!! > 0L) Text("Dr Charges Expense  ₹" + BigDecimal.valueOf(emiChargesPaise, 2).toPlainString())
                    Text("Cr Bank  ₹" + BigDecimal.valueOf(editedAmountPaise ?: draft.amountPaise, 2).toPlainString())
                }
                Button(
                    onClick = {
                        val amountPaise = editedAmountPaise ?: return@Button
                        val specs = buildList {
                            add(SmsCommonLineSpec("loan", selectedCategoryLedgerId, emiPrincipalPaise!!, 0L))
                            if (emiInterestPaise!! > 0L) add(SmsCommonLineSpec("interest", emiInterestLedgerId, emiInterestPaise, 0L))
                            if (emiChargesPaise!! > 0L) add(SmsCommonLineSpec("charges", emiChargesLedgerId, emiChargesPaise, 0L))
                            add(SmsCommonLineSpec("bank", selectedBankLedgerId, 0L, amountPaise))
                        }
                        openCommonSmsForm("JOURNAL", editedTransactionDateMillis ?: draft.transactionDate,
                            editedNarration, specs, "EMI")
                    },
                    enabled = !isProcessing && splitMatches &&
                        selectedBankLedgerId.isNotBlank() && selectedCategoryLedgerId.isNotBlank() &&
                        (!needsPurposeConfirmation || selectedPurpose == "EMI_PAYMENT"),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isProcessing) "Posting EMI..." else "Confirm split and post EMI") }
            }

            if (isCardPurchaseWorkflow && !manualMappingEnabled) {
                Text("Credit-card purchase accounting", style = MaterialTheme.typography.titleSmall)
                Text(
                    "This purchase increases the card liability. It must not reduce your bank balance; the bank is affected when the card bill is paid.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Credit-card liability ledger", style = MaterialTheme.typography.labelLarge, modifier = Modifier.bringIntoViewRequester(assistantCategoryRequester))
                LedgerPickerWithCreate(
                    ledgers = availableLedgers,
                    selectedLedgerId = selectedCategoryLedgerId,
                    enabled = !isProcessing,
                    requiredAccountType = "LIABILITY",
                    initialAccountType = "LIABILITY",
                    placeholder = "Select or create credit-card liability ledger",
                    onSelected = onCategorySelected,
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        onCategorySelected(created.ledgerId)
                    }
                )
                Text("Expense category", style = MaterialTheme.typography.labelLarge)
                LedgerPickerWithCreate(
                    ledgers = availableLedgers,
                    selectedLedgerId = selectedCardExpenseLedgerId,
                    enabled = !isProcessing,
                    requiredAccountType = "EXPENSE",
                    initialAccountType = "EXPENSE",
                    placeholder = "Select or create purchase expense",
                    onSelected = { selectedCardExpenseLedgerId = it },
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        selectedCardExpenseLedgerId = created.ledgerId
                    }
                )
                if (selectedCategoryLedgerId.isNotBlank() && selectedCardExpenseLedgerId.isNotBlank()) {
                    Text("Dr Expense  ₹" + BigDecimal.valueOf(editedAmountPaise ?: draft.amountPaise, 2).toPlainString())
                    Text("Cr Credit Card Liability  ₹" + BigDecimal.valueOf(editedAmountPaise ?: draft.amountPaise, 2).toPlainString())
                }
                Button(
                    onClick = {
                        val amountPaise = editedAmountPaise ?: return@Button
                        openCommonSmsForm(
                            "JOURNAL", editedTransactionDateMillis ?: draft.transactionDate, editedNarration,
                            listOf(
                                SmsCommonLineSpec("expense", selectedCardExpenseLedgerId, amountPaise, 0L),
                                SmsCommonLineSpec("card", selectedCategoryLedgerId, 0L, amountPaise)
                            ), "CARD"
                        )
                    },
                    enabled = !isProcessing && selectedCategoryLedgerId.isNotBlank() &&
                        selectedCardExpenseLedgerId.isNotBlank() && editedAmountPaise != null && editedAmountPaise > 0L && editedNarration.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isProcessing) "Posting card purchase..." else "Confirm and post card purchase") }
            }

            if (!manualMappingEnabled && (direction == "DEBIT" || direction == "CREDIT") && !specialWorkflowRequired && !isEmiWorkflow && !isCardPurchaseWorkflow) {
                Text(
                    text = when (draft.confirmedPurpose ?: draft.suggestedPurpose) {
                        "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "Select cash-on-hand ledger"
                        "LOAN_GIVEN" -> "Select loan receivable account"
                        "LOAN_RECEIVED" -> "Select loan payable account"
                        "LOAN_REPAYMENT" -> "Select loan liability account"
                        "LOAN_RECOVERY" -> "Select loan receivable account"
                        "CARD_BILL_SETTLEMENT" -> "Select credit card liability"
                        "CARD_PURCHASE" -> "Credit card liability workflow required"
                        else -> if (direction == "DEBIT") "Select Expense Category" else "Select Income Category"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.bringIntoViewRequester(assistantCategoryRequester)
                )
            } else if (!manualMappingEnabled && !isEmiWorkflow && !isCardPurchaseWorkflow) {
                Text(
                    text = "Category selection is disabled for this transaction type. Verify it manually before posting.",
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (!manualMappingEnabled && (direction == "DEBIT" || direction == "CREDIT") && !specialWorkflowRequired && !isEmiWorkflow && !isCardPurchaseWorkflow) {
                LedgerPickerWithCreate(
                    ledgers = categoryLedgers,
                    selectedLedgerId = selectedCategoryLedgerId,
                    enabled = !isProcessing,
                    initialAccountType = when (chosenPurpose) {
                        "LOAN_GIVEN", "LOAN_RECOVERY", "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "ASSET"
                        "LOAN_RECEIVED", "LOAN_REPAYMENT", "CARD_BILL_SETTLEMENT" -> "LIABILITY"
                        else -> if (direction == "DEBIT") "EXPENSE" else "INCOME"
                    },
                    placeholder = "Select or create the correct account",
                    onSelected = { ledgerId ->
                        onCategorySelected(ledgerId)
                        val selectedLedger = availableLedgers.firstOrNull { it.ledgerId == ledgerId }
                        val expectedType = when (chosenPurpose) {
                            "LOAN_GIVEN", "LOAN_RECOVERY", "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "ASSET"
                            "LOAN_RECEIVED", "LOAN_REPAYMENT", "CARD_BILL_SETTLEMENT" -> "LIABILITY"
                            else -> if (direction == "DEBIT") "EXPENSE" else "INCOME"
                        }
                        if (selectedLedger != null &&
                            !selectedLedger.accountType.equals(expectedType, ignoreCase = true)
                        ) manualMappingEnabled = true
                    },
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        onCategorySelected(created.ledgerId)
                        val expectedType = when (chosenPurpose) {
                            "LOAN_GIVEN", "LOAN_RECOVERY", "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "ASSET"
                            "LOAN_RECEIVED", "LOAN_REPAYMENT", "CARD_BILL_SETTLEMENT" -> "LIABILITY"
                            else -> if (direction == "DEBIT") "EXPENSE" else "INCOME"
                        }
                        if (!created.accountType.equals(expectedType, ignoreCase = true)) {
                            manualMappingEnabled = true
                        }
                    }
                )

                val previewBankLedger = availableLedgers.firstOrNull {
                    it.ledgerId == selectedBankLedgerId
                }
                val previewCategoryLedger = availableLedgers.firstOrNull {
                    it.ledgerId == selectedCategoryLedgerId
                }
                if (previewBankLedger != null && previewCategoryLedger != null) {
                    val debitLedger = if (direction == "DEBIT") previewCategoryLedger else previewBankLedger
                    val creditLedger = if (direction == "DEBIT") previewBankLedger else previewCategoryLedger
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Accounting preview", style = MaterialTheme.typography.titleSmall)
                            Text("Dr  ${debitLedger.ledgerName}", color = MaterialTheme.colorScheme.primary)
                            Text("Cr  ${creditLedger.ledgerName}", color = MaterialTheme.colorScheme.tertiary)
                            Text(
                                "₹" + BigDecimal.valueOf(editedAmountPaise ?: draft.amountPaise, 2).toPlainString(),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "The same debit and credit ledgers will be used when this voucher is posted.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onSaveCategoryRule,
                    enabled = !isProcessing &&
                        selectedCategoryLedgerId.isNotBlank() &&
                        !draft.merchantOrParty.isNullOrBlank() &&
                        (!draft.requiresPurposeConfirmation || !draft.confirmedPurpose.isNullOrBlank()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Remember purpose + category for this merchant")
                }
                Text(
                    "Future matching SMS can reuse this confirmed purpose and ledger. Posting remains review-first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            androidx.compose.material3.HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(
                    checked = manualMappingEnabled,
                    onCheckedChange = { enabled ->
                        manualMappingEnabled = enabled
                        manualDebitLedgerId = ""
                        manualCreditLedgerId = ""
                    },
                    enabled = !isProcessing
                )
                Column {
                    Text("Manual debit / credit mapping", style = MaterialTheme.typography.titleSmall)
                    Text("Choose any two active posting ledgers. Your selection defines Dr and Cr, regardless of SMS direction or suggested purpose. Reminders, failed payments and informational messages remain non-postable.", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (manualMappingEnabled && draft.eventKind in setOf("REFUND", "REVERSAL")) {
                Text(
                    "This creates a user-mapped Journal entry. It is not a linked reversal of the original voucher; match the original separately if you need a formal reversal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            if (manualMappingEnabled) {
                Text("Debit ledger (Dr)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.bringIntoViewRequester(assistantCategoryRequester))
                LedgerPickerWithCreate(
                    ledgers = availableLedgers,
                    selectedLedgerId = manualDebitLedgerId,
                    enabled = !isProcessing,
                    initialAccountType = "ASSET",
                    placeholder = "Select or create any debit ledger",
                    onSelected = { manualDebitLedgerId = it },
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        manualDebitLedgerId = created.ledgerId
                    }
                )
                Text("Credit ledger (Cr)", style = MaterialTheme.typography.labelLarge)
                LedgerPickerWithCreate(
                    ledgers = availableLedgers,
                    selectedLedgerId = manualCreditLedgerId,
                    enabled = !isProcessing,
                    initialAccountType = "INCOME",
                    placeholder = "Select or create any credit ledger",
                    onSelected = { manualCreditLedgerId = it },
                    onLedgerCreated = { created ->
                        availableLedgers = (availableLedgers + created).distinctBy { it.ledgerId }
                        manualCreditLedgerId = created.ledgerId
                    }
                )
                val drName = allPostableLedgers.firstOrNull { it.ledgerId == manualDebitLedgerId }?.ledgerName
                val crName = allPostableLedgers.firstOrNull { it.ledgerId == manualCreditLedgerId }?.ledgerName
                if (drName != null && crName != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Dr  $drName")
                            Text("Cr  $crName")
                            Text("₹" + BigDecimal.valueOf(editedAmountPaise ?: 0L, 2).toPlainString())
                            Text("Narration: " + editedNarration, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Button(
                    onClick = {
                        val amountPaise = editedAmountPaise ?: return@Button
                        openCommonSmsForm(
                            "JOURNAL", editedTransactionDateMillis ?: draft.transactionDate, editedNarration,
                            listOf(
                                SmsCommonLineSpec("debit", manualDebitLedgerId, amountPaise, 0L),
                                SmsCommonLineSpec("credit", manualCreditLedgerId, 0L, amountPaise)
                            ), "MANUAL"
                        )
                    },
                    enabled = !isProcessing && manualDebitLedgerId.isNotBlank() &&
                        manualCreditLedgerId.isNotBlank() && manualDebitLedgerId != manualCreditLedgerId &&
                        editedAmountPaise != null && editedAmountPaise > 0L && editedNarration.isNotBlank() &&
                        draft.eventKind !in setOf("UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION", "MANDATE_INFORMATION", "NON_FINANCIAL"),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isProcessing) "Posting..." else "Post with selected Dr / Cr ledgers") }
            }

            if (!manualMappingEnabled) {
                Text(
                    text = "Posting Preview",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.bringIntoViewRequester(assistantPreviewRequester)
                )

                if (isEmiWorkflow) {
                    Text("Principal + interest + charges must match the SMS amount and the linked loan register before posting.")
                } else if (isCardPurchaseWorkflow) {
                    Text("Credit-card purchase posts Dr Expense / Cr Card Liability.")
                } else if (direction == "DEBIT") {
                    Text("Debit: Selected Category / Receivable Ledger  ₹$amount")
                    Text("Credit: Selected Bank Ledger  ₹$amount")
                } else if (direction == "CREDIT") {
                    Text("Debit: Selected Bank Ledger  ₹$amount")
                    Text("Credit: Selected Category / Receivable Ledger  ₹$amount")
                } else {
                    Text(
                        text = "This transaction cannot be posted automatically. Review its classification first.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                Text("Manual Posting Preview", style = MaterialTheme.typography.titleSmall)
                Text("The selected Dr and Cr ledgers above will be used exactly as shown, regardless of whether this SMS reports money in or out.")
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

            if (!manualMappingEnabled && !isEmiWorkflow && !isCardPurchaseWorkflow) {
            Button(
                onClick = {
                    val amountPaise = editedAmountPaise ?: return@Button
                    val specs = if (direction == "DEBIT") {
                        listOf(
                            SmsCommonLineSpec("category", selectedCategoryLedgerId, amountPaise, 0L),
                            SmsCommonLineSpec("bank", selectedBankLedgerId, 0L, amountPaise)
                        )
                    } else {
                        listOf(
                            SmsCommonLineSpec("bank", selectedBankLedgerId, amountPaise, 0L),
                            SmsCommonLineSpec("category", selectedCategoryLedgerId, 0L, amountPaise)
                        )
                    }
                    openCommonSmsForm(
                        if (direction == "DEBIT") "PAYMENT" else "RECEIPT",
                        editedTransactionDateMillis ?: draft.transactionDate,
                        editedNarration,
                        specs,
                        "NORMAL"
                    )
                },
                enabled = !isProcessing &&
                    canPost &&
                    editedAmountPaise != null && editedAmountPaise > 0L &&
                    editedNarration.isNotBlank() &&
                    bankLedgers.isNotEmpty() &&
                    categoryLedgers.isNotEmpty() &&
                    selectedBankLedgerId.isNotBlank() &&
                    selectedCategoryLedgerId.isNotBlank() &&
                    (!needsPurposeConfirmation || selectedPurpose.isNotBlank()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isProcessing) "Processing..." else "Review similar transactions"
                )
            }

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

    pendingCommonVoucher?.let { form ->
        CommonVoucherFormDialog(
            voucher = form.first,
            entry = form.second,
            journalLines = form.third,
            ledgers = allPostableLedgers,
            title = "Review SMS Voucher",
            confirmLabel = "Confirm SMS Voucher",
            allowAddRemove = false,
            onDismiss = { pendingCommonVoucher = null; pendingCommonWorkflow = "" },
            onSave = { updatedVoucher, _, updatedLines ->
                val debitLine = updatedLines.firstOrNull { it.debitAmountPaise > 0L }
                    ?: error("Select a debit ledger.")
                val creditLine = updatedLines.firstOrNull { it.creditAmountPaise > 0L }
                    ?: error("Select a credit ledger.")
                val totalDebit = updatedLines.sumOf { it.debitAmountPaise }
                val totalCredit = updatedLines.sumOf { it.creditAmountPaise }
                require(totalDebit > 0L && totalDebit == totalCredit) {
                    "SMS voucher debit and credit totals must match."
                }
                val metadata = SmsVoucherMetadata(
                    bookName = updatedVoucher.bookName,
                    referenceNumber = updatedVoucher.referenceNumber,
                    bankReference = updatedVoucher.externalReference,
                    referenceDate = updatedVoucher.referenceDate,
                    preparedBy = updatedVoucher.preparedBy,
                    approvedBy = updatedVoucher.approvedBy,
                    voucherNumber = updatedVoucher.voucherNumber
                )
                val date = updatedVoucher.voucherDate
                val narrationText = updatedVoucher.narration
                when (pendingCommonWorkflow) {
                    "NORMAL" -> {
                        require(updatedLines.size == 2 && totalDebit == debitLine.debitAmountPaise) {
                            "A normal SMS voucher must have one Dr and one Cr line."
                        }
                        val bankId = if (direction == "DEBIT") creditLine.ledgerId else debitLine.ledgerId
                        val categoryId = if (direction == "DEBIT") debitLine.ledgerId else creditLine.ledgerId
                        onPost(bankId, categoryId, totalDebit, editedParty, narrationText, date, metadata)
                    }
                    "MANUAL" -> {
                        require(updatedLines.size == 2 && totalDebit == debitLine.debitAmountPaise) {
                            "Manual SMS mapping requires one Dr and one Cr line."
                        }
                        onPostManual(debitLine.ledgerId, creditLine.ledgerId, totalDebit,
                            editedParty, narrationText, date, metadata)
                    }
                    "CARD" -> {
                        val expense = updatedLines.first { it.lineId == pendingCommonLineRoles["expense"] }
                        val card = updatedLines.first { it.lineId == pendingCommonLineRoles["card"] }
                        require(updatedLines.size == 2 && expense.debitAmountPaise > 0L &&
                            card.creditAmountPaise == totalCredit && totalDebit == expense.debitAmountPaise
                        ) { "Card purchase must remain Dr Expense and Cr Card Liability." }
                        onPostCardPurchase(card.ledgerId, expense.ledgerId, expense.debitAmountPaise,
                            editedParty, narrationText, date, metadata)
                    }
                    "EMI" -> {
                        val loan = updatedLines.first { it.lineId == pendingCommonLineRoles["loan"] }
                        val bank = updatedLines.first { it.lineId == pendingCommonLineRoles["bank"] }
                        val interest = pendingCommonLineRoles["interest"]?.let { id -> updatedLines.first { it.lineId == id } }
                        val charges = pendingCommonLineRoles["charges"]?.let { id -> updatedLines.first { it.lineId == id } }
                        require(loan.debitAmountPaise > 0L && bank.creditAmountPaise > 0L &&
                            (interest == null || interest.debitAmountPaise > 0L) &&
                            (charges == null || charges.debitAmountPaise > 0L) &&
                            bank.creditAmountPaise == totalCredit && totalDebit == totalCredit
                        ) { "EMI must remain Dr loan principal/interest/charges and Cr bank." }
                        onPostEmi(
                            bank.ledgerId, loan.ledgerId, loan.debitAmountPaise,
                            interest?.debitAmountPaise ?: 0L, charges?.debitAmountPaise ?: 0L,
                            interest?.ledgerId.orEmpty(), charges?.ledgerId.orEmpty(),
                            bank.creditAmountPaise, editedParty, narrationText, date, metadata
                        )
                    }
                }
                pendingCommonVoucher = null
                pendingCommonWorkflow = ""
            }
        )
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
            .atZone(ZoneId.of("Asia/Kolkata"))
            .format(
                DateTimeFormatter.ofPattern("dd-MMM-yyyy, hh:mm:ss a", Locale.ENGLISH)
            )
    } catch (_: Exception) {
        "Invalid date"
    }
}


@Composable
private fun SmsVoucherAssistantPanel(
    guidance: SmsAssistantGuidance,
    onJump: (SmsAssistantTarget) -> Unit,
    onConfirmStep: (SmsAssistantTarget) -> Unit,
    onRejectStep: (SmsAssistantTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (guidance.severity) {
        SmsAssistantSeverity.BLOCKED -> MaterialTheme.colorScheme.error
        SmsAssistantSeverity.ACTION_REQUIRED -> MaterialTheme.colorScheme.tertiary
        SmsAssistantSeverity.READY -> MaterialTheme.colorScheme.primary
        SmsAssistantSeverity.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    var showAllSteps by remember(guidance.nextTarget, guidance.severity) { mutableStateOf(false) }
    val currentStep = guidance.steps.firstOrNull { it.target == guidance.nextTarget }
        ?: guidance.steps.firstOrNull { !it.complete }
    val completedRequiredSteps = guidance.steps.dropLast(1).count { it.complete }
    val askYesNo = guidance.severity == SmsAssistantSeverity.ACTION_REQUIRED &&
        currentStep?.readyForConfirmation == true && !guidance.requiresCorrection
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Smart Voucher Assistant", style = MaterialTheme.typography.titleMedium)
                Text(
                    when (guidance.severity) {
                        SmsAssistantSeverity.BLOCKED -> "Not postable"
                        SmsAssistantSeverity.ACTION_REQUIRED -> "Action needed"
                        SmsAssistantSeverity.READY -> "Ready to review"
                        SmsAssistantSeverity.INFO -> "Guide"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )
            }
            Text(guidance.headline, style = MaterialTheme.typography.titleSmall, color = statusColor)
            Text(guidance.explanation, style = MaterialTheme.typography.bodySmall)
            Text(
                "$completedRequiredSteps of 4 review steps complete",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            currentStep?.let { step ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(step.title, style = MaterialTheme.typography.bodyMedium)
                    Text(step.explanation, style = MaterialTheme.typography.bodySmall)
                    if (askYesNo) {
                        Text("Is this correct?", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onConfirmStep(step.target) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Yes — continue") }
                            TextButton(
                                onClick = {
                                    onRejectStep(step.target)
                                    onJump(step.target)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("No — change it") }
                        }
                    }
                }
            }
            if (guidance.severity == SmsAssistantSeverity.READY) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onJump(SmsAssistantTarget.PREVIEW) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Yes — review voucher") }
                    TextButton(
                        onClick = { onJump(SmsAssistantTarget.DETAILS) },
                        modifier = Modifier.weight(1f)
                    ) { Text("No — edit details") }
                }
            } else if (!askYesNo) {
                Button(
                    onClick = { onJump(guidance.nextTarget) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (guidance.severity == SmsAssistantSeverity.BLOCKED) {
                        "Review SMS details"
                    } else {
                        "Next — open required field"
                    })
                }
            }
            TextButton(onClick = { showAllSteps = !showAllSteps }) {
                Text(if (showAllSteps) "Hide all steps" else "Show all steps")
            }
            if (showAllSteps) {
                guidance.steps.forEachIndexed { index, step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                (if (step.complete) "✓ " else "${index + 1}. ") + step.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (step.complete) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                step.explanation,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onJump(step.target) }) { Text("Open") }
                    }
                }
            }
            Text(
                "You can change any suggestion. Nothing is posted until you confirm; the accounting engine validates the voucher again.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
