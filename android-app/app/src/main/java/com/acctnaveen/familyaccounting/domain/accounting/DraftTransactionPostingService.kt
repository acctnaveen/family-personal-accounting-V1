
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class DraftPostingResult(
    val success: Boolean,
    val message: String,
    val voucherId: String? = null
)

/** Optional voucher header metadata collected while reviewing SMS evidence. */
data class SmsVoucherMetadata(
    val bookName: String? = null,
    val referenceNumber: String? = null,
    val bankReference: String? = null,
    val referenceDate: Long? = null,
    val referenceDateInvalid: Boolean = false,
    val preparedBy: String? = null,
    val approvedBy: String? = null,
    val voucherNumber: String? = null
)

class DraftTransactionPostingService(
    private val databaseProvider: (Context) -> com.acctnaveen.familyaccounting.data.local.database.AppDatabase = {
        DatabaseProvider.getDatabase(it.applicationContext)
    }
) {

    private val validator = AccountingValidator()
    private val postingService = VoucherPostingService()

    suspend fun postDraft(
        context: Context,
        draftId: String,
        bankLedgerId: String,
        categoryLedgerId: String,
        allowManualLedgerMapping: Boolean = false,
        editedAmountPaise: Long? = null,
        editedParty: String? = null,
        editedNarration: String? = null,
        metadata: SmsVoucherMetadata = SmsVoucherMetadata(),
        editedJournalLines: List<JournalLineEntity>? = null
    ): DraftPostingResult {

        if (metadata.referenceDateInvalid) return rejected("Enter the reference date as YYYY-MM-DD, or leave it blank.")
        if (draftId.isBlank()) {
            return rejected("Invalid SMS draft.")
        }

        if (bankLedgerId.isBlank() || categoryLedgerId.isBlank()) {
            return rejected("Please select both bank and category ledgers.")
        }

        if (bankLedgerId == categoryLedgerId) {
            return rejected("Bank and category ledgers cannot be the same.")
        }

        val database = databaseProvider(context.applicationContext)

        return try {
            database.withTransaction {

                val draftDao = database.draftTransactionDao()
                val draft = draftDao.getById(draftId)

                if (draft == null) {
                    return@withTransaction rejected("SMS draft not found.")
                }

                if (
                    draft.status == "POSTED" ||
                    !draft.postedVoucherId.isNullOrBlank()
                ) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "This SMS transaction has already been posted.",
                        voucherId = draft.postedVoucherId
                    )
                }

                if (draft.status == "IGNORED") {
                    return@withTransaction rejected(
                        "This SMS draft has already been ignored."
                    )
                }

                if (draft.status == "DUPLICATE") {
                    return@withTransaction rejected(
                        "This SMS is marked as a duplicate and cannot be posted."
                    )
                }

                if (!allowManualLedgerMapping && draft.requiresPurposeConfirmation && draft.confirmedPurpose.isNullOrBlank()) {
                    return@withTransaction rejected(
                        "Please confirm what this person-to-person or unclear transfer was for before posting. UPI direction alone is not a loan or expense."
                    )
                }

                val purpose = if (allowManualLedgerMapping) "MANUAL_LEDGER_MAPPING" else
                    (draft.confirmedPurpose
                        ?: draft.suggestedPurpose.takeIf { it != "UNKNOWN" }
                        ?: "UNKNOWN").uppercase()

                val direction = draft.direction.trim().uppercase()
                val postingAmountPaise = editedAmountPaise ?: draft.amountPaise
                val editedDebitLine = editedJournalLines?.singleOrNull { it.debitAmountPaise > 0L }
                val editedCreditLine = editedJournalLines?.singleOrNull { it.creditAmountPaise > 0L }
                if (editedJournalLines != null) {
                    if (editedJournalLines.size != 2 || editedDebitLine == null || editedCreditLine == null ||
                        editedDebitLine.creditAmountPaise != 0L || editedCreditLine.debitAmountPaise != 0L ||
                        editedDebitLine.debitAmountPaise != postingAmountPaise ||
                        editedCreditLine.creditAmountPaise != postingAmountPaise
                    ) {
                        return@withTransaction rejected("The common voucher form must contain one matching debit line and one matching credit line for the SMS amount.")
                    }
                }
                val resolvedBankLedgerId = if (editedJournalLines == null) bankLedgerId else when {
                    allowManualLedgerMapping -> editedDebitLine!!.ledgerId
                    direction == "DEBIT" -> editedCreditLine!!.ledgerId
                    else -> editedDebitLine!!.ledgerId
                }
                val resolvedCategoryLedgerId = if (editedJournalLines == null) categoryLedgerId else when {
                    allowManualLedgerMapping -> editedCreditLine!!.ledgerId
                    direction == "DEBIT" -> editedDebitLine!!.ledgerId
                    else -> editedCreditLine!!.ledgerId
                }
                val postingNarrationText = editedNarration?.trim() ?: draft.narration.trim()
                val postingPartyName = if (editedParty != null) {
                    editedParty.trim().ifBlank { null }
                } else draft.merchantOrParty?.trim()?.ifBlank { null }

                if (!allowManualLedgerMapping && (purpose == "UNKNOWN" || purpose.isBlank())) {
                    return@withTransaction rejected(
                        "Please confirm the transaction purpose before posting. Money direction alone does not identify whether it is income, expense, loan or transfer."
                    )
                }

                // A manual GL mapping is an explicit accounting decision by the user.
                // It may be used for a completed refund/reversal when the user has
                // selected the exact Dr and Cr ledgers. It must never turn a reminder,
                // failed payment, balance alert or informational SMS into a voucher.
                val nonPostableEvidenceKinds = setOf(
                    "UPCOMING_REMINDER",
                    "FAILED_TRANSACTION",
                    "BALANCE_INFORMATION",
                    "MANDATE_INFORMATION",
                    "NON_FINANCIAL"
                )
                if (draft.eventKind in nonPostableEvidenceKinds) {
                    return@withTransaction rejected(
                        "This SMS is not evidence of a completed money movement and cannot be posted."
                    )
                }
                if (!allowManualLedgerMapping && draft.eventKind in setOf("REFUND", "REVERSAL")) {
                    return@withTransaction rejected(
                        "This refund or reversal must be matched to its original transaction before purpose-based posting. Use explicit manual Dr/Cr mapping only after reviewing the original evidence."
                    )
                }

                val purposeDirectionIsValid = allowManualLedgerMapping || when (purpose) {
                    "PERSONAL_EXPENSE", "PURCHASE", "BILL_PAYMENT", "BANK_CHARGES",
                    "CASH_WITHDRAWAL", "LOAN_GIVEN", "LOAN_REPAYMENT", "CARD_BILL_SETTLEMENT" -> direction == "DEBIT"
                    "CASH_DEPOSIT", "LOAN_RECEIVED", "LOAN_RECOVERY", "SALARY_OR_INCOME",
                    "INTEREST_INCOME", "REFUND", "REIMBURSEMENT" -> direction == "CREDIT"
                    else -> true
                }
                if (!purposeDirectionIsValid) {
                    return@withTransaction rejected(
                        "The selected purpose does not match the SMS money direction. Please correct the purpose before posting."
                    )
                }

                if (!allowManualLedgerMapping && (purpose == "EMI_PAYMENT" || purpose == "CARD_PURCHASE" ||
                    purpose == "OWN_ACCOUNT_TRANSFER")
                ) {
                    return@withTransaction rejected(
                        when (purpose) {
                            "EMI_PAYMENT" -> "EMI posting needs a confirmed principal, interest and charges split. The SMS total alone is not enough."
                            "CARD_PURCHASE" -> "Card purchase needs a card-liability posting, not a bank payment. Use the card transaction workflow."
                            else -> "Own-account transfer must be matched to both accounts and posted as one Contra voucher."
                        }
                    )
                }

                if (postingAmountPaise <= 0L) {
                    return@withTransaction rejected(
                        "Transaction amount must be greater than zero."
                    )
                }

                if (draft.transactionDate < 0L) {
                    return@withTransaction rejected(
                        "Invalid transaction date."
                    )
                }

                if (!draft.currencyCode.equals("INR", ignoreCase = true)) {
                    return@withTransaction rejected(
                        "Only INR transactions can be posted currently."
                    )
                }

                if (!allowManualLedgerMapping && direction != "DEBIT" && direction != "CREDIT") {
                    return@withTransaction rejected(
                        "Transaction direction is unclear. Please review the SMS."
                    )
                }

                // Check whether another draft has the same fingerprint.
                val fingerprint = draft.sourceFingerprint

                if (!fingerprint.isNullOrBlank()) {
                    if (
                        draftDao.hasOtherPostedFingerprint(
                            fingerprint = fingerprint,
                            draftId = draft.draftId
                        )
                    ) {
                        return@withTransaction rejected(
                            "A matching transaction has already been posted."
                        )
                    }

                    if (
                        draftDao.hasOtherNonIgnoredFingerprint(
                            fingerprint = fingerprint,
                            draftId = draft.draftId
                        )
                    ) {
                        return@withTransaction rejected(
                            "A matching SMS draft already exists. Review the original draft."
                        )
                    }
                }

                // Load and validate selected ledgers.
                val bankLedger = database.ledgerDao()
                    .getById(resolvedBankLedgerId)

                val categoryLedger = database.ledgerDao()
                    .getById(resolvedCategoryLedgerId)

                if (bankLedger == null || !bankLedger.isActive) {
                    return@withTransaction rejected(
                        if (allowManualLedgerMapping) {
                            "Selected debit ledger is unavailable or inactive."
                        } else {
                            "Selected bank ledger is unavailable or inactive."
                        }
                    )
                }

                val allLedgers = database.ledgerDao().getAll()
                val groupLedgerIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
                if (resolvedBankLedgerId in groupLedgerIds || resolvedCategoryLedgerId in groupLedgerIds) {
                    return@withTransaction rejected(
                        "Select individual posting ledgers, not account group headings."
                    )
                }

                if (
                    !allowManualLedgerMapping &&
                    !draft.bankName.isNullOrBlank() &&
                    !draft.accountLast4.isNullOrBlank()
                ) {
                    val importedBankAccount = database.bankAccountDao()
                        .findByBankAndLast4(
                            bankName = draft.bankName,
                            accountLast4 = draft.accountLast4
                        )
                    val linkedLedgerId = importedBankAccount?.ledgerId
                    if (
                        !linkedLedgerId.isNullOrBlank() &&
                        linkedLedgerId != resolvedBankLedgerId
                    ) {
                        return@withTransaction rejected(
                            "This SMS belongs to the bank account linked to another ledger. Select that linked ledger or correct the bank-account mapping first."
                        )
                    }
                }

                if (categoryLedger == null || !categoryLedger.isActive) {
                    return@withTransaction rejected(
                        if (allowManualLedgerMapping) {
                            "Selected credit ledger is unavailable or inactive."
                        } else {
                            "Selected category ledger is unavailable or inactive."
                        }
                    )
                }

                if (!allowManualLedgerMapping) {
                    val linkedBankLedgerIds = database.bankAccountDao().getAllForLookup()
                        .filter { it.isActive }
                        .mapNotNull { it.ledgerId }
                        .toSet()
                    val eligibleBankLedgerIds = BankLedgerSelector.select(
                        allLedgers,
                        linkedBankLedgerIds
                    ).map { it.ledgerId }.toSet()
                    if (resolvedBankLedgerId !in eligibleBankLedgerIds) {
                        return@withTransaction rejected(
                            "Select an active Bank ledger. Fixed assets, receivables and other Asset ledgers cannot be used as a bank account."
                        )
                    }
                }

                if (!allowManualLedgerMapping && bankLedger.accountType.uppercase() != "ASSET") {
                    return@withTransaction rejected(
                        "Selected bank ledger must have account type ASSET."
                    )
                }

                val expectedCategoryType = if (allowManualLedgerMapping) null else when (purpose) {
                    "LOAN_GIVEN", "LOAN_RECOVERY", "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "ASSET"
                    "LOAN_RECEIVED", "LOAN_REPAYMENT", "CARD_BILL_SETTLEMENT" -> "LIABILITY"
                    "PERSONAL_EXPENSE", "PURCHASE", "SHARED_EXPENSE", "GIFT_OR_SUPPORT",
                    "FAMILY_TRANSFER", "BILL_PAYMENT", "BANK_CHARGES" ->
                        if (direction == "DEBIT") "EXPENSE" else "INCOME"
                    "SALARY_OR_INCOME", "INTEREST_INCOME", "REFUND", "REIMBURSEMENT" ->
                        if (direction == "CREDIT") "INCOME" else "EXPENSE"
                    "UNKNOWN" -> if (direction == "DEBIT") "EXPENSE" else "INCOME"
                    else -> return@withTransaction rejected(
                        "This transaction purpose is not supported by the current posting workflow. No voucher was created."
                    )
                }

                if (
                    !allowManualLedgerMapping &&
                    categoryLedger.accountType.uppercase() != expectedCategoryType
                ) {
                    return@withTransaction rejected(
                        "Selected category must have account type $expectedCategoryType."
                    )
                }

                if (!allowManualLedgerMapping) {
                    val accountingRuleError = AccountingRules.validateDraftPurpose(
                        direction = direction,
                        purpose = purpose,
                        category = categoryLedger
                    )
                    if (accountingRuleError != null) {
                        return@withTransaction rejected(accountingRuleError)
                    }
                }

                val now = System.currentTimeMillis()
                val voucherId = UUID.randomUUID().toString()
                val entryId = UUID.randomUUID().toString()

                val voucherType = if (allowManualLedgerMapping) {
                    VoucherType.JOURNAL.name
                } else if (direction == "DEBIT") {
                    VoucherType.PAYMENT.name
                } else {
                    VoucherType.RECEIPT.name
                }

                val voucherDao = database.voucherDao()
                val numberStem = VoucherNumberGenerator.numberStem(
                    voucherType = voucherType,
                    voucherDateMillis = draft.transactionDate
                )
                val voucherNumber = metadata.voucherNumber?.trim()?.takeIf { it.isNotBlank() }
                    ?: VoucherNumberGenerator.nextNumber(
                        voucherType = voucherType,
                        voucherDateMillis = draft.transactionDate,
                        existingVouchers = voucherDao.getByVoucherNumberPrefix(numberStem)
                    )

                val narration = buildString {
                    append(postingNarrationText)

                    if (!postingPartyName.isNullOrBlank()) {
                        append(" - ")
                        append(postingPartyName)
                    }

                    append(
                        if (allowManualLedgerMapping) {
                            " [SMS Import • Manual GL Mapping]"
                        } else {
                            " [SMS Import]"
                        }
                    )
                }

                if (postingNarrationText.isBlank() || narration.isBlank()) {
                    return@withTransaction rejected(
                        "Transaction narration is required."
                    )
                }

                val voucher = VoucherEntity(
                    voucherId = voucherId,
                    voucherNumber = voucherNumber,
                    voucherType = voucherType,
                    voucherDate = draft.transactionDate,
                    narration = narration,
                    externalReference = metadata.bankReference?.trim()?.ifBlank { null } ?: draft.transactionReference,
                    referenceDate = metadata.referenceDate,
                    referenceNumber = metadata.referenceNumber,
                    bookName = metadata.bookName,
                    preparedBy = metadata.preparedBy,
                    approvedBy = metadata.approvedBy
                )

                val entry = JournalEntryEntity(
                    entryId = entryId,
                    voucherId = voucherId,
                    // Use the bank transaction date so Day Book and
                    // date-filtered reports show imported SMS activity
                    // in the period in which it actually occurred.
                    postingDate = draft.transactionDate
                )

                val bankLine: JournalLineEntity
                val categoryLine: JournalLineEntity

                if (allowManualLedgerMapping) {
                    // Explicit user mapping: the first selected ledger is Dr
                    // and the second is Cr, independent of SMS money direction.
                    bankLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = bankLedgerId,
                        debitAmountPaise = postingAmountPaise,
                        creditAmountPaise = 0L
                    )
                    categoryLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = categoryLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = postingAmountPaise
                    )
                } else if (direction == "DEBIT") {
                    bankLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = bankLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = postingAmountPaise
                    )
                    categoryLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = categoryLedgerId,
                        debitAmountPaise = postingAmountPaise,
                        creditAmountPaise = 0L
                    )
                } else {
                    bankLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = bankLedgerId,
                        debitAmountPaise = postingAmountPaise,
                        creditAmountPaise = 0L
                    )
                    categoryLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = categoryLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = postingAmountPaise
                    )
                }

                val journalLines = editedJournalLines?.map { line ->
                    line.copy(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId
                    )
                } ?: listOf(bankLine, categoryLine)

                // Apply the same double-entry validation
                // used by the main accounting engine.
                if (!validator.validate(journalLines)) {
                    return@withTransaction rejected(
                        "Invalid or unbalanced journal entry. Posting cancelled."
                    )
                }

                // Confirm voucher number is unique.
                val existingVoucher = database.voucherDao()
                    .getByVoucherNumber(voucherNumber)

                if (existingVoucher != null) {
                    return@withTransaction rejected(
                        "Voucher number already exists. Please retry."
                    )
                }

                var loanRegisterEffectLoanId: String? = null
                var loanRegisterEffectApplied = false
                var loanRegisterPreviousStatus: String? = null

                // Keep the personal-loan subledger in lockstep with the GL.
                // Loan disbursements create a register when none exists; repayments
                // and recoveries must resolve to an existing, unambiguous register.
                if (!allowManualLedgerMapping) {
                    val loanDao = database.personalLoanAccountDao()
                    val partyName = postingPartyName.orEmpty()
                    when (purpose) {
                        "LOAN_GIVEN", "LOAN_RECEIVED" -> {
                            if (partyName.isBlank()) {
                                return@withTransaction rejected(
                                    "Enter the lender/borrower name before posting a loan disbursement."
                                )
                            }
                            val expectedDirection = if (purpose == "LOAN_GIVEN") "GIVEN" else "TAKEN"
                            val candidates = loanDao.findAllActiveByLedgerId(resolvedCategoryLedgerId)
                            val loan = loanDao.findActiveByLedgerIdAndPartyName(
                                resolvedCategoryLedgerId, partyName
                            )
                            if (loan == null && candidates.isNotEmpty()) {
                                return@withTransaction rejected(
                                    "A loan register already exists on this ledger, but none matches '$partyName'. Select the correct loan ledger or correct the party name."
                                )
                            }
                            if (loan == null) {
                                loanDao.insert(
                                    com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity(
                                        loanId = UUID.randomUUID().toString(),
                                        partyName = partyName,
                                        loanDirection = expectedDirection,
                                        principalPaise = postingAmountPaise,
                                        outstandingPaise = postingAmountPaise,
                                        startDate = draft.transactionDate,
                                        linkedLedgerId = resolvedCategoryLedgerId
                                    )
                                )
                            } else {
                                if (loan.loanDirection != expectedDirection) {
                                    return@withTransaction rejected(
                                        if (expectedDirection == "GIVEN")
                                            "The matched loan register is not a loan given by you."
                                        else "The matched loan register is not a loan borrowed by the household."
                                    )
                                }
                                val newPrincipal = Math.addExact(loan.principalPaise, postingAmountPaise)
                                val newOutstanding = Math.addExact(loan.outstandingPaise, postingAmountPaise)
                                loanDao.update(loan.copy(
                                    principalPaise = newPrincipal,
                                    outstandingPaise = newOutstanding,
                                    status = if (newOutstanding > 0L && loan.status == "SETTLED") "ACTIVE" else loan.status,
                                    updatedAt = now
                                ))
                            }
                        }
                        "LOAN_REPAYMENT", "LOAN_RECOVERY" -> {
                            val expectedDirection = if (purpose == "LOAN_REPAYMENT") "TAKEN" else "GIVEN"
                            val candidates = loanDao.findAllActiveByLedgerId(resolvedCategoryLedgerId)
                            val loan = if (partyName.isNotBlank()) {
                                loanDao.findActiveByLedgerIdAndPartyName(resolvedCategoryLedgerId, partyName)
                            } else {
                                candidates.singleOrNull()
                            } ?: return@withTransaction rejected(
                                when {
                                    candidates.isEmpty() ->
                                        "No active personal-loan register is linked to this ledger. Create/link the loan register before posting."
                                    partyName.isNotBlank() ->
                                        "No active loan register on this ledger matches '$partyName'. Correct the party name or select the correct loan ledger."
                                    else ->
                                        "More than one loan uses this ledger. Identify the lender/borrower in the SMS before posting."
                                }
                            )
                            if (loan.loanDirection != expectedDirection) {
                                return@withTransaction rejected(
                                    if (expectedDirection == "TAKEN")
                                        "The selected loan register is not a loan borrowed by you."
                                    else "The selected loan register is not a loan you gave."
                                )
                            }
                            if (postingAmountPaise > loan.outstandingPaise) {
                                return@withTransaction rejected(
                                    if (expectedDirection == "TAKEN")
                                        "Repayment exceeds the loan register's outstanding principal."
                                    else "Recovery exceeds the loan register's outstanding principal."
                                )
                            }
                            val remaining = Math.subtractExact(loan.outstandingPaise, postingAmountPaise)
                            loanDao.update(loan.copy(
                                outstandingPaise = remaining,
                                status = if (remaining == 0L) "SETTLED" else loan.status,
                                updatedAt = now
                            ))
                            loanRegisterEffectLoanId = loan.loanId
                            loanRegisterEffectApplied = true
                            loanRegisterPreviousStatus = loan.status
                        }
                    }
                }

                // The canonical posting boundary assigns FY/sequence metadata,
                // validates active postable ledgers and persists all GL rows atomically.
                postingService.postVoucherInTransaction(
                    database = database,
                    voucher = voucher,
                    entry = entry,
                    lines = journalLines
                )

                draftDao.update(
                    draft.copy(
                        status = "POSTED",
                        amountPaise = postingAmountPaise,
                        merchantOrParty = postingPartyName,
                        narration = postingNarrationText,
                        postedVoucherId = voucherId,
                        loanRegisterEffectChecked = allowManualLedgerMapping ||
                            purpose in setOf("LOAN_REPAYMENT", "LOAN_RECOVERY"),
                        loanRegisterEffectApplied = loanRegisterEffectApplied,
                        loanRegisterEffectLoanId = loanRegisterEffectLoanId,
                        loanRegisterEffectAmountPaise = if (loanRegisterEffectApplied) postingAmountPaise else 0L,
                        loanRegisterPreviousStatus = loanRegisterPreviousStatus,
                        updatedAt = now
                    )
                )

                DraftPostingResult(
                    success = true,
                    message = "SMS transaction posted successfully.",
                    voucherId = voucherId
                )
            }

        } catch (exception: CancellationException) {
            throw exception

        } catch (exception: Exception) {
            rejected(
                exception.message
                    ?: "Unable to post SMS transaction."
            )
        }
    }



    /**
     * Posts a credit-card purchase as expense against the card liability.
     * It deliberately does not touch a bank ledger: the bank is affected
     * only when the card bill is settled.
     */
    suspend fun postCardPurchaseDraft(
        context: Context,
        draftId: String,
        cardLiabilityLedgerId: String,
        expenseLedgerId: String,
        editedAmountPaise: Long? = null,
        editedParty: String? = null,
        editedNarration: String? = null,
        metadata: SmsVoucherMetadata = SmsVoucherMetadata()
    ): DraftPostingResult {
        if (metadata.referenceDateInvalid) return rejected("Enter the reference date as YYYY-MM-DD, or leave it blank.")
        if (draftId.isBlank() || cardLiabilityLedgerId.isBlank() || expenseLedgerId.isBlank()) {
            return rejected("Select the card liability and expense ledgers.")
        }
        if (cardLiabilityLedgerId == expenseLedgerId) {
            return rejected("Card liability and expense ledgers must be different.")
        }
        val database = databaseProvider(context.applicationContext)
        return try {
            database.withTransaction {
                val drafts = database.draftTransactionDao()
                val draft = drafts.getById(draftId)
                    ?: return@withTransaction rejected("Card purchase draft not found.")
                if (draft.status !in setOf("PENDING_REVIEW", "READY") ||
                    !draft.postedVoucherId.isNullOrBlank()) {
                    return@withTransaction rejected("This draft is no longer available for posting.")
                }
                if (draft.eventKind != "ACTUAL_DEBIT" ||
                    !draft.direction.equals("DEBIT", true) ||
                    (draft.confirmedPurpose ?: draft.suggestedPurpose) != "CARD_PURCHASE") {
                    return@withTransaction rejected("Confirm this as a credit-card purchase before posting.")
                }
                val postingAmountPaise = editedAmountPaise ?: draft.amountPaise
                val postingPartyName = if (editedParty != null) editedParty.trim().ifBlank { null }
                    else draft.merchantOrParty?.trim()?.ifBlank { null }
                val postingNarrationText = editedNarration?.trim() ?: draft.narration.trim()
                if (postingAmountPaise <= 0L || postingNarrationText.isBlank() || draft.transactionDate < 0L ||
                    !draft.currencyCode.equals("INR", true)) {
                    return@withTransaction rejected("Enter a valid INR card purchase amount and date.")
                }
                val fingerprint = draft.sourceFingerprint
                if (!fingerprint.isNullOrBlank() &&
                    (drafts.hasOtherPostedFingerprint(fingerprint, draft.draftId) ||
                        drafts.hasOtherNonIgnoredFingerprint(fingerprint, draft.draftId))) {
                    return@withTransaction rejected("A matching SMS draft or posted transaction already exists.")
                }
                val ledgerDao = database.ledgerDao()
                val ids = listOf(cardLiabilityLedgerId, expenseLedgerId)
                val activeIds = ledgerDao.getActivePostableLedgerIds(ids).toSet()
                if (ids.any { it !in activeIds }) {
                    return@withTransaction rejected("Select active individual posting ledgers, not group accounts.")
                }
                val cardLedger = ledgerDao.getById(cardLiabilityLedgerId)
                val expenseLedger = ledgerDao.getById(expenseLedgerId)
                if (!cardLedger?.accountType.equals("LIABILITY", true)) {
                    return@withTransaction rejected("The credit-card ledger must be a Liability.")
                }
                if (!expenseLedger?.accountType.equals("EXPENSE", true)) {
                    return@withTransaction rejected("The purchase category must be an Expense ledger.")
                }

                val voucherDao = database.voucherDao()
                val voucherType = VoucherType.JOURNAL.name
                val stem = VoucherNumberGenerator.numberStem(voucherType, draft.transactionDate)
                val number = metadata.voucherNumber?.trim()?.takeIf { it.isNotBlank() }
                    ?: VoucherNumberGenerator.nextNumber(
                        voucherType, draft.transactionDate, voucherDao.getByVoucherNumberPrefix(stem)
                    )
                if (voucherDao.getByVoucherNumber(number) != null) {
                    return@withTransaction rejected("Voucher number already exists. Please retry.")
                }
                val voucherId = UUID.randomUUID().toString()
                val entryId = UUID.randomUUID().toString()
                val lines = listOf(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(), entryId = entryId,
                        ledgerId = expenseLedgerId,
                        debitAmountPaise = postingAmountPaise, creditAmountPaise = 0L
                    ),
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(), entryId = entryId,
                        ledgerId = cardLiabilityLedgerId,
                        debitAmountPaise = 0L, creditAmountPaise = postingAmountPaise
                    )
                )
                if (!validator.validate(lines)) {
                    return@withTransaction rejected("Card purchase journal is not balanced.")
                }
                val voucher = VoucherEntity(
                    voucherId = voucherId, voucherNumber = number,
                    voucherType = voucherType, voucherDate = draft.transactionDate,
                    narration = "Credit-card purchase - " +
                        listOfNotNull(postingPartyName, postingNarrationText).joinToString(" • ") + " [SMS reviewed]",
                    externalReference = metadata.bankReference?.trim()?.ifBlank { null } ?: draft.transactionReference,
                    referenceDate = metadata.referenceDate,
                    referenceNumber = metadata.referenceNumber,
                    bookName = metadata.bookName,
                    preparedBy = metadata.preparedBy,
                    approvedBy = metadata.approvedBy
                )
                val entry = JournalEntryEntity(
                    entryId = entryId, voucherId = voucherId, postingDate = draft.transactionDate
                )
                postingService.postVoucherInTransaction(database, voucher, entry, lines)
                drafts.update(draft.copy(
                    status = "POSTED", amountPaise = postingAmountPaise,
                    merchantOrParty = postingPartyName, narration = postingNarrationText,
                    postedVoucherId = voucherId, confirmedPurpose = "CARD_PURCHASE",
                    updatedAt = System.currentTimeMillis()
                ))
                DraftPostingResult(true, "Credit-card purchase posted to expense and card liability.", voucherId)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            rejected(exception.message ?: "Unable to post credit-card purchase.")
        }
    }

    /**
     * Posts an EMI only after the user supplies the lender-confirmed split.
     * Principal reduces the linked TAKEN loan register; interest and charges
     * are expensed separately. The SMS total is never treated as principal.
     */
    suspend fun postEmiDraft(
        context: Context,
        draftId: String,
        bankLedgerId: String,
        loanLiabilityLedgerId: String,
        interestExpenseLedgerId: String?,
        chargesExpenseLedgerId: String?,
        principalPaise: Long,
        interestPaise: Long,
        chargesPaise: Long,
        editedAmountPaise: Long? = null,
        editedParty: String? = null,
        editedNarration: String? = null,
        metadata: SmsVoucherMetadata = SmsVoucherMetadata()
    ): DraftPostingResult {
        if (metadata.referenceDateInvalid) return rejected("Enter the reference date as YYYY-MM-DD, or leave it blank.")
        if (draftId.isBlank()) return rejected("Invalid EMI draft.")
        if (bankLedgerId.isBlank() || loanLiabilityLedgerId.isBlank()) {
            return rejected("Select the bank account and the loan liability ledger.")
        }
        if (principalPaise <= 0L || interestPaise < 0L || chargesPaise < 0L) {
            return rejected("Principal must be positive; interest and charges cannot be negative.")
        }
        if (interestPaise > 0L && interestExpenseLedgerId.isNullOrBlank()) {
            return rejected("Select an interest expense ledger.")
        }
        if (chargesPaise > 0L && chargesExpenseLedgerId.isNullOrBlank()) {
            return rejected("Select a bank/processing charges expense ledger.")
        }

        val totalPaise = try {
            Math.addExact(Math.addExact(principalPaise, interestPaise), chargesPaise)
        } catch (_: ArithmeticException) {
            return rejected("EMI split total is too large.")
        }

        val database = databaseProvider(context.applicationContext)
        return try {
            database.withTransaction {
                val drafts = database.draftTransactionDao()
                val draft = drafts.getById(draftId)
                    ?: return@withTransaction rejected("EMI draft not found.")
                if (draft.status !in setOf("PENDING_REVIEW", "READY") ||
                    !draft.postedVoucherId.isNullOrBlank()) {
                    return@withTransaction rejected("This draft is no longer available for posting.")
                }
                val confirmedPurpose = (draft.confirmedPurpose ?: draft.suggestedPurpose).uppercase()
                val isSupportedSplitPurpose = confirmedPurpose in setOf(
                    "EMI_PAYMENT", "LOAN_REPAYMENT_WITH_INTEREST"
                )
                if (draft.eventKind != "ACTUAL_DEBIT" ||
                    !draft.direction.equals("DEBIT", true) ||
                    !isSupportedSplitPurpose) {
                    return@withTransaction rejected(
                        "Confirm this as an actual loan/EMI debit before posting."
                    )
                }
                if (draft.requiresPurposeConfirmation &&
                    (draft.confirmedPurpose?.uppercase() ?: "") !in setOf("EMI_PAYMENT", "LOAN_REPAYMENT_WITH_INTEREST")) {
                    return@withTransaction rejected("Confirm the loan/EMI repayment purpose before posting.")
                }
                val postingAmountPaise = editedAmountPaise ?: draft.amountPaise
                val postingPartyName = if (editedParty != null) editedParty.trim().ifBlank { null }
                    else draft.merchantOrParty?.trim()?.ifBlank { null }
                val postingNarrationText = editedNarration?.trim() ?: draft.narration.trim()
                if (postingAmountPaise != totalPaise) {
                    return@withTransaction rejected(
                        "Principal + interest + charges must equal the corrected SMS amount of Rs " +
                            java.math.BigDecimal.valueOf(postingAmountPaise, 2).toPlainString() + "."
                    )
                }
                if (postingNarrationText.isBlank()) {
                    return@withTransaction rejected("Enter a narration before posting the EMI.")
                }
                if (draft.transactionDate < 0L || !draft.currencyCode.equals("INR", true)) {
                    return@withTransaction rejected("Only valid INR EMI transactions can be posted.")
                }
                val fingerprint = draft.sourceFingerprint
                if (!fingerprint.isNullOrBlank() &&
                    (drafts.hasOtherPostedFingerprint(fingerprint, draft.draftId) ||
                        drafts.hasOtherNonIgnoredFingerprint(fingerprint, draft.draftId))) {
                    return@withTransaction rejected("A matching SMS draft or posted transaction already exists.")
                }

                val ledgerDao = database.ledgerDao()
                val requiredIds = buildList {
                    add(bankLedgerId)
                    add(loanLiabilityLedgerId)
                    if (interestPaise > 0L) add(interestExpenseLedgerId!!)
                    if (chargesPaise > 0L) add(chargesExpenseLedgerId!!)
                }.distinct()
                val activePostableIds = ledgerDao.getActivePostableLedgerIds(requiredIds).toSet()
                if (requiredIds.any { it !in activePostableIds }) {
                    return@withTransaction rejected("One or more selected ledgers are missing, inactive or group accounts.")
                }

                val bank = ledgerDao.getById(bankLedgerId)
                    ?: return@withTransaction rejected("Bank ledger not found.")
                val loanLedger = ledgerDao.getById(loanLiabilityLedgerId)
                    ?: return@withTransaction rejected("Loan liability ledger not found.")
                val allLedgers = ledgerDao.getAll()
                val linkedBankLedgerIds = database.bankAccountDao().getAllForLookup()
                    .filter { it.isActive }
                    .mapNotNull { it.ledgerId }
                    .toSet()
                val eligibleBankLedgerIds = BankLedgerSelector.select(
                    allLedgers,
                    linkedBankLedgerIds
                ).map { it.ledgerId }.toSet()
                if (bankLedgerId !in eligibleBankLedgerIds) {
                    return@withTransaction rejected(
                        "Select an active Bank ledger. Fixed assets, receivables and other Asset ledgers cannot be used as a bank account."
                    )
                }
                if (!loanLedger.accountType.equals("LIABILITY", true)) {
                    return@withTransaction rejected("The loan ledger must be a Liability.")
                }
                if (interestPaise > 0L &&
                    ledgerDao.getById(interestExpenseLedgerId!!)?.accountType?.equals("EXPENSE", true) != true) {
                    return@withTransaction rejected("Interest must be posted to an Expense ledger.")
                }
                if (chargesPaise > 0L &&
                    ledgerDao.getById(chargesExpenseLedgerId!!)?.accountType?.equals("EXPENSE", true) != true) {
                    return@withTransaction rejected("Charges must be posted to an Expense ledger.")
                }

                if (!draft.bankName.isNullOrBlank() && !draft.accountLast4.isNullOrBlank()) {
                    val account = database.bankAccountDao().findByBankAndLast4(
                        draft.bankName, draft.accountLast4
                    )
                    if (account?.ledgerId != null && account.ledgerId != bankLedgerId) {
                        return@withTransaction rejected("This SMS is mapped to a different bank ledger.")
                    }
                }

                val loanDao = database.personalLoanAccountDao()
                val loanCandidates = loanDao.findAllActiveByLedgerId(loanLiabilityLedgerId)
                val partyName = postingPartyName.orEmpty()
                val loan = if (partyName.isNotBlank()) {
                    loanDao.findActiveByLedgerIdAndPartyName(loanLiabilityLedgerId, partyName)
                } else {
                    loanCandidates.singleOrNull()
                } ?: return@withTransaction rejected(
                    when {
                        loanCandidates.isEmpty() ->
                            "Create or link the active personal loan register to this liability ledger first."
                        partyName.isNotBlank() ->
                            "No active loan register on this liability ledger matches the lender/party name. Correct the draft party or select the correct loan ledger."
                        else ->
                            "More than one loan uses this liability ledger. Identify the lender/loan party in the SMS or use a separate liability ledger for each loan."
                    }
                )
                if (loan.loanDirection != "TAKEN") {
                    return@withTransaction rejected("The selected loan register must be a loan borrowed by the household.")
                }
                if (principalPaise > loan.outstandingPaise) {
                    return@withTransaction rejected("Principal repayment exceeds the loan register outstanding balance.")
                }

                val now = System.currentTimeMillis()
                val voucherDao = database.voucherDao()
                val voucherType = VoucherType.PAYMENT.name
                val numberStem = VoucherNumberGenerator.numberStem(voucherType, draft.transactionDate)
                val number = metadata.voucherNumber?.trim()?.takeIf { it.isNotBlank() }
                    ?: VoucherNumberGenerator.nextNumber(
                        voucherType, draft.transactionDate, voucherDao.getByVoucherNumberPrefix(numberStem)
                    )
                if (voucherDao.getByVoucherNumber(number) != null) {
                    return@withTransaction rejected("Voucher number already exists. Please retry.")
                }

                val voucherId = UUID.randomUUID().toString()
                val entryId = UUID.randomUUID().toString()
                val lines = buildList {
                    add(JournalLineEntity(
                        lineId = UUID.randomUUID().toString(), entryId = entryId,
                        ledgerId = loanLiabilityLedgerId,
                        debitAmountPaise = principalPaise, creditAmountPaise = 0L
                    ))
                    if (interestPaise > 0L) add(JournalLineEntity(
                        lineId = UUID.randomUUID().toString(), entryId = entryId,
                        ledgerId = interestExpenseLedgerId!!,
                        debitAmountPaise = interestPaise, creditAmountPaise = 0L
                    ))
                    if (chargesPaise > 0L) add(JournalLineEntity(
                        lineId = UUID.randomUUID().toString(), entryId = entryId,
                        ledgerId = chargesExpenseLedgerId!!,
                        debitAmountPaise = chargesPaise, creditAmountPaise = 0L
                    ))
                    add(JournalLineEntity(
                        lineId = UUID.randomUUID().toString(), entryId = entryId,
                        ledgerId = bankLedgerId,
                        debitAmountPaise = 0L, creditAmountPaise = totalPaise
                    ))
                }
                if (!validator.validate(lines)) {
                    return@withTransaction rejected("EMI journal is not balanced. No voucher was posted.")
                }

                val voucher = VoucherEntity(
                    voucherId = voucherId, voucherNumber = number,
                    voucherType = voucherType, voucherDate = draft.transactionDate,
                    narration = "EMI repayment - " + listOfNotNull(postingPartyName ?: loan.partyName, postingNarrationText).joinToString(" • ") + " [SMS reviewed]",
                    externalReference = metadata.bankReference?.trim()?.ifBlank { null } ?: draft.transactionReference,
                    referenceDate = metadata.referenceDate,
                    referenceNumber = metadata.referenceNumber,
                    bookName = metadata.bookName,
                    preparedBy = metadata.preparedBy,
                    approvedBy = metadata.approvedBy
                )
                val entry = JournalEntryEntity(
                    entryId = entryId, voucherId = voucherId, postingDate = draft.transactionDate
                )
                postingService.postVoucherInTransaction(database, voucher, entry, lines)
                val remainingPrincipal = Math.subtractExact(loan.outstandingPaise, principalPaise)
                database.personalLoanAccountDao().update(loan.copy(
                    outstandingPaise = remainingPrincipal,
                    status = if (remainingPrincipal == 0L) "SETTLED" else loan.status,
                    updatedAt = now
                ))
                drafts.update(draft.copy(
                    status = "POSTED", amountPaise = postingAmountPaise,
                    merchantOrParty = postingPartyName, narration = postingNarrationText,
                    postedVoucherId = voucherId,
                    loanRegisterEffectChecked = true,
                    loanRegisterEffectApplied = true,
                    loanRegisterEffectLoanId = loan.loanId,
                    loanRegisterEffectAmountPaise = principalPaise,
                    loanRegisterPreviousStatus = loan.status,
                    updatedAt = now
                ))
                DraftPostingResult(
                    true,
                    if (confirmedPurpose == "LOAN_REPAYMENT_WITH_INTEREST")
                        "Loan repayment posted with separate principal, interest and charges."
                    else "EMI posted with separate principal, interest and charges.",
                    voucherId
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            rejected(exception.message ?: "Unable to post EMI transaction.")
        }
    }

    suspend fun postConfirmedContraPair(
        context: Context,
        outgoingDraftId: String,
        incomingDraftId: String,
        outgoingBankLedgerId: String,
        incomingBankLedgerId: String,
        userConfirmed: Boolean,
        metadata: SmsVoucherMetadata = SmsVoucherMetadata(),
        editedAmountPaise: Long? = null,
        editedVoucherDate: Long? = null,
        editedNarration: String? = null
    ): DraftPostingResult {
        if (metadata.referenceDateInvalid) return rejected("Enter the reference date as YYYY-MM-DD, or leave it blank.")
        if (!userConfirmed) return rejected("Please confirm the proposed own-account transfer before posting.")
        if (outgoingDraftId.isBlank() || incomingDraftId.isBlank() || outgoingDraftId == incomingDraftId) {
            return rejected("Select two different SMS transactions for the transfer.")
        }
        if (outgoingBankLedgerId.isBlank() || incomingBankLedgerId.isBlank() ||
            outgoingBankLedgerId == incomingBankLedgerId) {
            return rejected("Select two different bank ledgers for the transfer.")
        }

        val database = databaseProvider(context.applicationContext)
        return try {
            database.withTransaction {
                val draftDao = database.draftTransactionDao()
                val outgoing = draftDao.getById(outgoingDraftId)
                    ?: return@withTransaction rejected("Outgoing SMS draft not found.")
                val incoming = draftDao.getById(incomingDraftId)
                    ?: return@withTransaction rejected("Incoming SMS draft not found.")

                val eligibleStatuses = setOf("PENDING_REVIEW", "READY")
                if (outgoing.status !in eligibleStatuses || incoming.status !in eligibleStatuses ||
                    !outgoing.postedVoucherId.isNullOrBlank() ||
                    !incoming.postedVoucherId.isNullOrBlank()) {
                    return@withTransaction rejected("Both SMS transactions must be unposted and awaiting review.")
                }
                if (!outgoing.sourceType.equals("SMS", true) || !incoming.sourceType.equals("SMS", true)) {
                    return@withTransaction rejected("Contra matching is available only for imported SMS transactions.")
                }
                val nonPostableKinds = setOf(
                    "UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION",
                    "MANDATE_INFORMATION", "NON_FINANCIAL", "REFUND", "REVERSAL"
                )
                if (outgoing.eventKind in nonPostableKinds || incoming.eventKind in nonPostableKinds) {
                    return@withTransaction rejected("Reminders, failed transactions, refunds and reversals cannot be posted as an own-account Contra transfer.")
                }
                if (!outgoing.direction.equals("DEBIT", true) || !incoming.direction.equals("CREDIT", true)) {
                    return@withTransaction rejected("Contra requires one outgoing DEBIT SMS and one incoming CREDIT SMS.")
                }
                if (outgoing.transactionDate < 0L || incoming.transactionDate < 0L) {
                    return@withTransaction rejected("Both bank transaction dates must be valid.")
                }
                if (outgoing.amountPaise <= 0L || outgoing.amountPaise != incoming.amountPaise) {
                    return@withTransaction rejected("The two bank SMS amounts must be equal and greater than zero.")
                }
                if (!outgoing.currencyCode.equals("INR", true) || !incoming.currencyCode.equals("INR", true)) {
                    return@withTransaction rejected("Only INR own-account transfers can be posted as Contra.")
                }
                if (outgoing.bankName.isNullOrBlank() || incoming.bankName.isNullOrBlank() ||
                    outgoing.accountLast4?.matches(Regex("\\d{4}")) != true ||
                    incoming.accountLast4?.matches(Regex("\\d{4}")) != true) {
                    return@withTransaction rejected("Both bank names and last four account digits must be identified before Contra posting.")
                }
                val outgoingAccountKey = outgoing.bankName.trim().lowercase() + "|" + outgoing.accountLast4
                val incomingAccountKey = incoming.bankName.trim().lowercase() + "|" + incoming.accountLast4
                if (outgoingAccountKey == incomingAccountKey) {
                    return@withTransaction rejected("The two SMS transactions appear to belong to the same bank account.")
                }
                val outRef = outgoing.transactionReference?.trim()?.uppercase()?.filter { it.isLetterOrDigit() }
                val inRef = incoming.transactionReference?.trim()?.uppercase()?.filter { it.isLetterOrDigit() }
                if (!outRef.isNullOrBlank() && !inRef.isNullOrBlank() && outRef != inRef) {
                    return@withTransaction rejected("The bank references do not match. Do not post this pair as Contra.")
                }
                val dateDifference = if (outgoing.transactionDate >= incoming.transactionDate)
                    outgoing.transactionDate - incoming.transactionDate
                else incoming.transactionDate - outgoing.transactionDate
                if (dateDifference > SmsContraMatcher.DEFAULT_TOLERANCE_MILLIS) {
                    return@withTransaction rejected("The two transactions are more than three days apart. Review them manually.")
                }

                if (outgoing.sourceFingerprint == incoming.sourceFingerprint &&
                    !outgoing.sourceFingerprint.isNullOrBlank()) {
                    return@withTransaction rejected("These SMS records share a duplicate fingerprint and cannot be paired.")
                }

                if (outgoing.sourceFingerprint == incoming.sourceFingerprint &&
                    !outgoing.sourceFingerprint.isNullOrBlank()) {
                    return@withTransaction rejected("These SMS records share a duplicate fingerprint and cannot be paired.")
                }

                val bankAccounts = database.bankAccountDao()
                val outgoingAccount = bankAccounts.findByBankAndLast4(outgoing.bankName!!, outgoing.accountLast4!!)
                val incomingAccount = bankAccounts.findByBankAndLast4(incoming.bankName!!, incoming.accountLast4!!)
                if (outgoingAccount == null || incomingAccount == null ||
                    !outgoingAccount.isActive || !incomingAccount.isActive ||
                    outgoingAccount.ledgerId != outgoingBankLedgerId ||
                    incomingAccount.ledgerId != incomingBankLedgerId) {
                    return@withTransaction rejected("Each SMS must use the bank ledger linked to its own bank account.")
                }

                val ledgers = database.ledgerDao()
                val outgoingLedger = ledgers.getById(outgoingBankLedgerId)
                val incomingLedger = ledgers.getById(incomingBankLedgerId)
                if (outgoingLedger == null || incomingLedger == null ||
                    !outgoingLedger.isActive || !incomingLedger.isActive ||
                    !outgoingLedger.accountType.equals("ASSET", true) ||
                    !incomingLedger.accountType.equals("ASSET", true)) {
                    return@withTransaction rejected("Both selected bank ledgers must be active ASSET posting ledgers.")
                }
                val allLedgers = ledgers.getAll()
                val linkedBankLedgerIds = bankAccounts.getAllForLookup()
                    .filter { it.isActive }
                    .mapNotNull { it.ledgerId }
                    .toSet()
                val eligibleBankLedgerIds = BankLedgerSelector.select(
                    allLedgers,
                    linkedBankLedgerIds
                ).map { it.ledgerId }.toSet()
                if (outgoingBankLedgerId !in eligibleBankLedgerIds ||
                    incomingBankLedgerId !in eligibleBankLedgerIds) {
                    return@withTransaction rejected(
                        "Both transfer accounts must be active, correctly classified Bank ledgers."
                    )
                }

                val now = System.currentTimeMillis()
                val postingAmountPaise = editedAmountPaise ?: outgoing.amountPaise
                if (postingAmountPaise <= 0L) return@withTransaction rejected("Contra amount must be greater than zero.")
                val voucherId = UUID.randomUUID().toString()
                val entryId = UUID.randomUUID().toString()
                val voucherDao = database.voucherDao()
                val voucherType = VoucherType.CONTRA.name
                // Both records use one canonical date: the later bank movement date.
                val contraPostingDate = editedVoucherDate ?: maxOf(outgoing.transactionDate, incoming.transactionDate)
                if (contraPostingDate < 0L) return@withTransaction rejected("Contra voucher date is invalid.")
                val numberStem = VoucherNumberGenerator.numberStem(voucherType, contraPostingDate)
                val voucherNumber = metadata.voucherNumber?.trim()?.takeIf { it.isNotBlank() }
                    ?: VoucherNumberGenerator.nextNumber(
                        voucherType, contraPostingDate, voucherDao.getByVoucherNumberPrefix(numberStem)
                    )
                if (voucherDao.getByVoucherNumber(voucherNumber) != null) {
                    return@withTransaction rejected("Contra voucher number already exists. Please retry.")
                }
                val voucher = VoucherEntity(
                    voucherId = voucherId,
                    voucherNumber = voucherNumber,
                    voucherType = voucherType,
                    voucherDate = contraPostingDate,
                    narration = editedNarration?.trim()?.takeIf { it.isNotBlank() }
                        ?: "Own account transfer: ${outgoing.bankName} XXXX${outgoing.accountLast4} to ${incoming.bankName} XXXX${incoming.accountLast4} [SMS pair]",
                    externalReference = metadata.bankReference?.trim()?.ifBlank { null }
                        ?: outgoing.transactionReference ?: incoming.transactionReference,
                    referenceDate = metadata.referenceDate,
                    referenceNumber = metadata.referenceNumber,
                    bookName = metadata.bookName,
                    preparedBy = metadata.preparedBy,
                    approvedBy = metadata.approvedBy
                )
                val entry = JournalEntryEntity(
                    entryId = entryId,
                    voucherId = voucherId,
                    postingDate = contraPostingDate
                )
                val lines = listOf(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = incomingBankLedgerId,
                        debitAmountPaise = postingAmountPaise,
                        creditAmountPaise = 0L
                    ),
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = outgoingBankLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = postingAmountPaise
                    )
                )
                if (!validator.validate(lines)) {
                    return@withTransaction rejected("Contra entry is not balanced. No voucher was posted.")
                }

                postingService.postVoucherInTransaction(database, voucher, entry, lines)
                draftDao.update(outgoing.copy(status = "POSTED", amountPaise = postingAmountPaise, postedVoucherId = voucherId, updatedAt = now))
                draftDao.update(incoming.copy(status = "POSTED", amountPaise = postingAmountPaise, postedVoucherId = voucherId, updatedAt = now))

                DraftPostingResult(
                    success = true,
                    message = "Contra voucher $voucherNumber posted. Both SMS transactions are linked to one voucher.",
                    voucherId = voucherId
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            rejected(exception.message ?: "Unable to post the confirmed Contra transfer.")
        }
    }


    suspend fun ignoreDraft(
        context: Context,
        draftId: String
    ): DraftPostingResult {

        if (draftId.isBlank()) {
            return rejected("Invalid SMS draft.")
        }

        val database = databaseProvider(context.applicationContext)

        return try {
            database.withTransaction {

                val dao = database.draftTransactionDao()
                val draft = dao.getById(draftId)

                if (draft == null) {
                    return@withTransaction rejected(
                        "SMS draft not found."
                    )
                }

                if (
                    draft.status == "POSTED" ||
                    !draft.postedVoucherId.isNullOrBlank()
                ) {
                    return@withTransaction rejected(
                        "A posted transaction cannot be ignored."
                    )
                }

                if (draft.status == "IGNORED") {
                    return@withTransaction DraftPostingResult(
                        success = true,
                        message = "This SMS draft is already ignored."
                    )
                }

                dao.update(
                    draft.copy(
                        status = "IGNORED",
                        updatedAt = System.currentTimeMillis()
                    )
                )

                DraftPostingResult(
                    success = true,
                    message = "SMS draft ignored. No voucher was created."
                )
            }

        } catch (exception: CancellationException) {
            throw exception

        } catch (exception: Exception) {
            rejected(
                exception.message
                    ?: "Unable to ignore SMS draft."
            )
        }
    }

    private fun rejected(
        message: String
    ): DraftPostingResult {
        return DraftPostingResult(
            success = false,
            message = message
        )
    }
}
