
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class DraftPostingResult(
    val success: Boolean,
    val message: String,
    val voucherId: String? = null
)

class DraftTransactionPostingService(
    private val databaseProvider: (Context) -> com.acctnaveen.familyaccounting.data.local.database.AppDatabase = {
        DatabaseProvider.getDatabase(it.applicationContext)
    }
) {

    private val validator = AccountingValidator()

    suspend fun postDraft(
        context: Context,
        draftId: String,
        bankLedgerId: String,
        categoryLedgerId: String
    ): DraftPostingResult {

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

                if (draft.requiresPurposeConfirmation && draft.confirmedPurpose.isNullOrBlank()) {
                    return@withTransaction rejected(
                        "Please confirm what this person-to-person or unclear transfer was for before posting. UPI direction alone is not a loan or expense."
                    )
                }

                val purpose = (draft.confirmedPurpose
                    ?: draft.suggestedPurpose.takeIf { it != "UNKNOWN" }
                    ?: "UNKNOWN").uppercase()

                val direction = draft.direction.trim().uppercase()

                if (purpose == "UNKNOWN" || purpose.isBlank()) {
                    return@withTransaction rejected(
                        "Please confirm the transaction purpose before posting. Money direction alone does not identify whether it is income, expense, loan or transfer."
                    )
                }

                if (draft.eventKind in setOf(
                        "UPCOMING_REMINDER", "FAILED_TRANSACTION",
                        "BALANCE_INFORMATION", "MANDATE_INFORMATION", "NON_FINANCIAL",
                        "REFUND", "REVERSAL"
                    )
                ) {
                    return@withTransaction rejected(
                        "This SMS is a reminder, failed transaction, refund or reversal that must be matched before posting."
                    )
                }

                val purposeDirectionIsValid = when (purpose) {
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

                if (purpose == "EMI_PAYMENT" || purpose == "CARD_PURCHASE" ||
                    purpose == "OWN_ACCOUNT_TRANSFER"
                ) {
                    return@withTransaction rejected(
                        when (purpose) {
                            "EMI_PAYMENT" -> "EMI posting needs a confirmed principal, interest and charges split. The SMS total alone is not enough."
                            "CARD_PURCHASE" -> "Card purchase needs a card-liability posting, not a bank payment. Use the card transaction workflow."
                            else -> "Own-account transfer must be matched to both accounts and posted as one Contra voucher."
                        }
                    )
                }

                if (draft.amountPaise <= 0L) {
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

                if (direction != "DEBIT" && direction != "CREDIT") {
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
                    .getById(bankLedgerId)

                val categoryLedger = database.ledgerDao()
                    .getById(categoryLedgerId)

                if (bankLedger == null || !bankLedger.isActive) {
                    return@withTransaction rejected(
                        "Selected bank ledger is unavailable or inactive."
                    )
                }

                val allLedgers = database.ledgerDao().getAll()
                val groupLedgerIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
                if (bankLedgerId in groupLedgerIds || categoryLedgerId in groupLedgerIds) {
                    return@withTransaction rejected(
                        "Select individual posting ledgers, not account group headings."
                    )
                }

                if (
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
                        linkedLedgerId != bankLedgerId
                    ) {
                        return@withTransaction rejected(
                            "This SMS belongs to the bank account linked to another ledger. Select that linked ledger or correct the bank-account mapping first."
                        )
                    }
                }

                if (categoryLedger == null || !categoryLedger.isActive) {
                    return@withTransaction rejected(
                        "Selected category ledger is unavailable or inactive."
                    )
                }

                if (bankLedger.accountType.uppercase() != "ASSET") {
                    return@withTransaction rejected(
                        "Selected bank ledger must have account type ASSET."
                    )
                }

                val expectedCategoryType = when (purpose) {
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
                    categoryLedger.accountType.uppercase() !=
                    expectedCategoryType
                ) {
                    return@withTransaction rejected(
                        "Selected category must have account type $expectedCategoryType."
                    )
                }

                val now = System.currentTimeMillis()
                val voucherId = UUID.randomUUID().toString()
                val entryId = UUID.randomUUID().toString()

                val voucherType = if (direction == "DEBIT") {
                    VoucherType.PAYMENT.name
                } else {
                    VoucherType.RECEIPT.name
                }

                val voucherDao = database.voucherDao()
                val numberStem = VoucherNumberGenerator.numberStem(
                    voucherType = voucherType,
                    voucherDateMillis = draft.transactionDate
                )
                val voucherNumber = VoucherNumberGenerator.nextNumber(
                    voucherType = voucherType,
                    voucherDateMillis = draft.transactionDate,
                    existingVouchers = voucherDao.getByVoucherNumberPrefix(numberStem)
                )

                val narration = buildString {
                    append(draft.narration.trim())

                    if (!draft.merchantOrParty.isNullOrBlank()) {
                        append(" - ")
                        append(draft.merchantOrParty.trim())
                    }

                    append(" [SMS Import]")
                }

                if (narration.isBlank()) {
                    return@withTransaction rejected(
                        "Transaction narration is required."
                    )
                }

                val voucher = VoucherEntity(
                    voucherId = voucherId,
                    voucherNumber = voucherNumber,
                    voucherType = voucherType,
                    voucherDate = draft.transactionDate,
                    narration = narration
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

                if (direction == "DEBIT") {

                    // Money went out:
                    // Debit Expense and Credit Bank.

                    bankLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = bankLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = draft.amountPaise
                    )

                    categoryLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = categoryLedgerId,
                        debitAmountPaise = draft.amountPaise,
                        creditAmountPaise = 0L
                    )

                } else {

                    // Money received:
                    // Debit Bank and Credit Income.

                    bankLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = bankLedgerId,
                        debitAmountPaise = draft.amountPaise,
                        creditAmountPaise = 0L
                    )

                    categoryLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = categoryLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = draft.amountPaise
                    )
                }

                val journalLines = listOf(
                    bankLine,
                    categoryLine
                )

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

                // Keep the person-wise loan register in the same Room transaction as the voucher.
                when (purpose) {
                    "LOAN_GIVEN", "LOAN_RECEIVED" -> {
                        val partyName = draft.merchantOrParty?.trim().orEmpty()
                        if (partyName.isBlank()) {
                            return@withTransaction rejected("Enter the person's name for a loan transaction so its outstanding balance can be tracked.")
                        }
                        val direction = if (purpose == "LOAN_GIVEN") "GIVEN" else "TAKEN"
                        val loanDao = database.personalLoanAccountDao()
                        val existing = loanDao.findActiveByLedgerIdAndPartyName(categoryLedgerId, partyName)
                        if (existing == null) {
                            loanDao.insert(
                                PersonalLoanAccountEntity(
                                    loanId = UUID.randomUUID().toString(),
                                    partyName = partyName,
                                    loanDirection = direction,
                                    principalPaise = draft.amountPaise,
                                    outstandingPaise = draft.amountPaise,
                                    startDate = voucher.voucherDate,
                                    linkedLedgerId = categoryLedgerId,
                                    notes = draft.narration,
                                    createdAt = now,
                                    updatedAt = now
                                )
                            )
                        } else {
                            if (existing.loanDirection != direction) {
                                return@withTransaction rejected("The existing loan register direction does not match the selected purpose.")
                            }
                            loanDao.update(existing.copy(
                                principalPaise = Math.addExact(existing.principalPaise, draft.amountPaise),
                                outstandingPaise = Math.addExact(existing.outstandingPaise, draft.amountPaise),
                                updatedAt = now
                            ))
                        }
                    }
                    "LOAN_REPAYMENT", "LOAN_RECOVERY" -> {
                        val partyName = draft.merchantOrParty?.trim().orEmpty()
                        if (partyName.isBlank()) {
                            return@withTransaction rejected("Select the person whose loan is being repaid or recovered.")
                        }
                        val loan = database.personalLoanAccountDao()
                            .findActiveByLedgerIdAndPartyName(categoryLedgerId, partyName)
                            ?: return@withTransaction rejected("No active linked loan was found for this person and ledger. Create or link the loan before posting repayment/recovery.")
                        val expectedDirection = if (purpose == "LOAN_REPAYMENT") "TAKEN" else "GIVEN"
                        if (loan.loanDirection != expectedDirection) {
                            return@withTransaction rejected("The selected loan register has the wrong direction for this transaction.")
                        }
                        if (draft.amountPaise > loan.outstandingPaise) {
                            return@withTransaction rejected(if (purpose == "LOAN_REPAYMENT") "Repayment exceeds the outstanding principal." else "Recovery exceeds the outstanding principal.")
                        }
                        val remaining = Math.subtractExact(loan.outstandingPaise, draft.amountPaise)
                        database.personalLoanAccountDao().update(
                            loan.copy(
                                outstandingPaise = remaining,
                                status = if (remaining == 0L) "SETTLED" else loan.status,
                                updatedAt = now
                            )
                        )
                    }
                }
                // Save all records atomically.
                database.voucherDao().insert(voucher)

                database.journalEntryDao().insert(entry)

                database.journalLineDao().insertAll(journalLines)

                draftDao.update(
                    draft.copy(
                        status = "POSTED",
                        postedVoucherId = voucherId,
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

    suspend fun postConfirmedContraPair(
        context: Context,
        outgoingDraftId: String,
        incomingDraftId: String,
        outgoingBankLedgerId: String,
        incomingBankLedgerId: String,
        userConfirmed: Boolean
    ): DraftPostingResult {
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
                val groupIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
                if (outgoingBankLedgerId in groupIds || incomingBankLedgerId in groupIds) {
                    return@withTransaction rejected("Select individual bank ledgers, not account group headings.")
                }

                val now = System.currentTimeMillis()
                val voucherId = UUID.randomUUID().toString()
                val entryId = UUID.randomUUID().toString()
                val voucherDao = database.voucherDao()
                val voucherType = VoucherType.CONTRA.name
                val numberStem = VoucherNumberGenerator.numberStem(voucherType, outgoing.transactionDate)
                val voucherNumber = VoucherNumberGenerator.nextNumber(
                    voucherType, outgoing.transactionDate, voucherDao.getByVoucherNumberPrefix(numberStem)
                )
                if (voucherDao.getByVoucherNumber(voucherNumber) != null) {
                    return@withTransaction rejected("Contra voucher number already exists. Please retry.")
                }
                val voucher = VoucherEntity(
                    voucherId = voucherId,
                    voucherNumber = voucherNumber,
                    voucherType = voucherType,
                    voucherDate = outgoing.transactionDate,
                    narration = "Own account transfer: ${outgoing.bankName} XXXX${outgoing.accountLast4} to ${incoming.bankName} XXXX${incoming.accountLast4} [SMS pair]"
                )
                val entry = JournalEntryEntity(
                    entryId = entryId,
                    voucherId = voucherId,
                    postingDate = maxOf(outgoing.transactionDate, incoming.transactionDate)
                )
                val lines = listOf(
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = incomingBankLedgerId,
                        debitAmountPaise = outgoing.amountPaise,
                        creditAmountPaise = 0L
                    ),
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = outgoingBankLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = outgoing.amountPaise
                    )
                )
                if (!validator.validate(lines)) {
                    return@withTransaction rejected("Contra entry is not balanced. No voucher was posted.")
                }

                voucherDao.insert(voucher)
                database.journalEntryDao().insert(entry)
                database.journalLineDao().insertAll(lines)
                draftDao.update(outgoing.copy(status = "POSTED", postedVoucherId = voucherId, updatedAt = now))
                draftDao.update(incoming.copy(status = "POSTED", postedVoucherId = voucherId, updatedAt = now))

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
