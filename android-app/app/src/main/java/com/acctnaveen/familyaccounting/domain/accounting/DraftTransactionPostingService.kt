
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
        categoryLedgerId: String,
        postingPurpose: String = ""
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

                val direction = draft.direction.trim().uppercase()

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

                val purpose = postingPurpose.trim().uppercase().ifBlank {
                    if (direction == "DEBIT") "EXPENSE" else "INCOME"
                }
                val expectedLedgerType = when (purpose) {
                    "EXPENSE" -> if (direction == "DEBIT") "EXPENSE" else ""
                    "INCOME" -> if (direction == "CREDIT") "INCOME" else ""
                    "LOAN_REPAYMENT", "CREDIT_CARD_PAYMENT", "OTHER_PAYABLE" ->
                        if (direction == "DEBIT") "LIABILITY" else ""
                    "LOAN_RECEIVED" -> if (direction == "CREDIT") "LIABILITY" else ""
                    "OTHER_GL" -> categoryLedger.accountType.uppercase()
                    else -> ""
                }
                if (expectedLedgerType.isBlank()) {
                    return@withTransaction rejected(
                        "The selected transaction purpose does not match this SMS direction."
                    )
                }
                if (!categoryLedger.accountType.equals(expectedLedgerType, ignoreCase = true)) {
                    return@withTransaction rejected(
                        "Selected account must have account type $expectedLedgerType for $purpose."
                    )
                }
                if (purpose == "CREDIT_CARD_PAYMENT" &&
                    !categoryLedger.ledgerName.contains("credit card", ignoreCase = true) &&
                    !categoryLedger.ledgerCode.startsWith("CC", ignoreCase = true)
                ) {
                    return@withTransaction rejected(
                        "Select a credit-card liability ledger for a credit-card payment."
                    )
                }
                if (purpose == "OTHER_PAYABLE" &&
                    (categoryLedger.ledgerName.contains("credit card", ignoreCase = true) ||
                     categoryLedger.ledgerCode.startsWith("CC", ignoreCase = true))
                ) {
                    return@withTransaction rejected(
                        "Use Credit Card Payment for a credit-card liability ledger."
                    )
                }

                val accountingRuleError = AccountingRules.validateDraftPurpose(
                    direction = direction,
                    purpose = purpose,
                    category = categoryLedger
                )
                if (accountingRuleError != null) {
                    return@withTransaction rejected(accountingRuleError)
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
                    // Money left the bank. Debit the selected expense or liability GL.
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
                    // Money entered the bank. Credit income or loan liability.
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

                val journalLines = listOf(bankLine, categoryLine)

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

    /**
     * Posts two confirmed SMS drafts from different personal bank accounts as one Contra voucher.
     * Both source drafts are linked to the same voucher in one Room transaction, preventing a
     * second SMS from creating a duplicate transfer voucher. The caller must obtain explicit
     * user confirmation before calling this method.
     */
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
