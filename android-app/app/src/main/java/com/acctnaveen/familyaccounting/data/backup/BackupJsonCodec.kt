
package com.acctnaveen.familyaccounting.data.backup

import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardStatementEntity
import com.acctnaveen.familyaccounting.data.local.entity.AssetEntity
import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import com.acctnaveen.familyaccounting.data.local.entity.TransactionLearningFeedbackEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.FamilyExpenseAllocationValidator
import com.acctnaveen.familyaccounting.domain.accounting.FamilyExpenseShare
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object BackupJsonCodec {

    private const val CURRENT_BACKUP_FORMAT_VERSION = 6
    private const val CURRENT_DATABASE_VERSION = 30

    fun toJson(model: BackupFileModel): String {
        validateModel(model)

        val root = JSONObject()

        root.put("backupFormatVersion", model.backupFormatVersion)
        root.put("databaseVersion", model.databaseVersion)
        root.put("exportedAt", model.exportedAt)

        root.put("ledgers", JSONArray().apply {
            model.ledgers.forEach { ledger ->
                put(JSONObject().apply {
                    put("ledgerId", ledger.ledgerId)
                    put("ledgerCode", ledger.ledgerCode)
                    put("ledgerName", ledger.ledgerName)
                    put("accountType", ledger.accountType)
                    putNullable("parentLedgerId", ledger.parentLedgerId)
                    put("isActive", ledger.isActive)
                    put("accountSubType", ledger.accountSubType)
                    put("normalBalance", ledger.normalBalance)
                    put("cashFlowCategory", ledger.cashFlowCategory)
                })
            }
        })

        root.put("vouchers", JSONArray().apply {
            model.vouchers.forEach { voucher ->
                put(JSONObject().apply {
                    put("voucherId", voucher.voucherId)
                    put("voucherNumber", voucher.voucherNumber)
                    put("voucherType", voucher.voucherType)
                    put("voucherDate", voucher.voucherDate)
                    put("narration", voucher.narration)
                    put("externalReference", voucher.externalReference)
                    put("referenceDate", voucher.referenceDate ?: JSONObject.NULL)
                    put("referenceNumber", voucher.referenceNumber)
                    put("voucherMode", voucher.voucherMode)
                    put("bookName", voucher.bookName)
                    put("preparedBy", voucher.preparedBy)
                    put("approvedBy", voucher.approvedBy)
                })
            }
        })

        root.put("journalEntries", JSONArray().apply {
            model.journalEntries.forEach { entry ->
                put(JSONObject().apply {
                    put("entryId", entry.entryId)
                    put("voucherId", entry.voucherId)
                    put("postingDate", entry.postingDate)
                    putNullable("financialYearId", entry.financialYearId)
                    put("postingSequence", entry.postingSequence ?: JSONObject.NULL)
                    putNullable("reversalOfVoucherId", entry.reversalOfVoucherId)
                    putNullable("correctsVoucherId", entry.correctsVoucherId)
                    put("sourceType", entry.sourceType)
                })
            }
        })

        root.put("financialYears", JSONArray().apply {
            model.financialYears.forEach { year ->
                put(JSONObject().apply {
                    put("financialYearId", year.financialYearId)
                    put("label", year.label)
                    put("startDate", year.startDate)
                    put("endDate", year.endDate)
                    put("status", year.status)
                    putNullable("previousFinancialYearId", year.previousFinancialYearId)
                    putNullable("closingEntryId", year.closingEntryId)
                    putNullable("openingEntryId", year.openingEntryId)
                    put("createdAt", year.createdAt)
                    put("closedAt", year.closedAt ?: JSONObject.NULL)
                })
            }
        })

        root.put("journalLines", JSONArray().apply {
            model.journalLines.forEach { line ->
                put(JSONObject().apply {
                    put("lineId", line.lineId)
                    put("entryId", line.entryId)
                    put("ledgerId", line.ledgerId)
                    put("debitAmountPaise", line.debitAmountPaise)
                    put("creditAmountPaise", line.creditAmountPaise)
                    put("billReferenceType", line.billReferenceType)
                    put("billReference", line.billReference)
                    put("costCentre", line.costCentre)
                })
            }
        })

        root.put("draftTransactions", JSONArray().apply {
            model.draftTransactions.forEach { draft ->
                put(JSONObject().apply {
                    put("draftId", draft.draftId)
                    put("sourceType", draft.sourceType)
                    putNullable("sourceFingerprint", draft.sourceFingerprint)
                    putNullable("originalMessage", draft.originalMessage)
                    putNullable("senderAddress", draft.senderAddress)
                    putNullable("bankName", draft.bankName)
                    putNullable("accountLast4", draft.accountLast4)
                    putNullable("transactionReference", draft.transactionReference)
                    put("transactionDate", draft.transactionDate)
                    put("amountPaise", draft.amountPaise)
                    put("currencyCode", draft.currencyCode)
                    put("direction", draft.direction)
                    putNullable("merchantOrParty", draft.merchantOrParty)
                    put("narration", draft.narration)
                    put("status", draft.status)
                    put("confidenceScore", draft.confidenceScore)
                    putNullable("duplicateOfDraftId", draft.duplicateOfDraftId)
                    put("createdAt", draft.createdAt)
                    put("updatedAt", draft.updatedAt)
                    putNullable("postedVoucherId", draft.postedVoucherId)
                    put("eventKind", draft.eventKind)
                    put("suggestedPurpose", draft.suggestedPurpose)
                    put("counterpartyType", draft.counterpartyType)
                    put("requiresPurposeConfirmation", draft.requiresPurposeConfirmation)
                    putNullable("confirmedPurpose", draft.confirmedPurpose)
                    putNullable("classificationReason", draft.classificationReason)
                    put("loanRegisterEffectChecked", draft.loanRegisterEffectChecked)
                    put("loanRegisterEffectApplied", draft.loanRegisterEffectApplied)
                    putNullable("loanRegisterEffectLoanId", draft.loanRegisterEffectLoanId)
                    put("loanRegisterEffectAmountPaise", draft.loanRegisterEffectAmountPaise)
                    putNullable("loanRegisterPreviousStatus", draft.loanRegisterPreviousStatus)
                })
            }
        })

        root.put("bankStatementTransactions", JSONArray().apply {
            model.bankStatementTransactions.forEach { row ->
                put(JSONObject().apply {
                    put("statementRowId", row.statementRowId)
                    put("importBatchId", row.importBatchId)
                    put("sourceFileName", row.sourceFileName)
                    putNullable("bankLedgerId", row.bankLedgerId)
                    put("transactionDate", row.transactionDate)
                    put("narration", row.narration)
                    put("direction", row.direction)
                    put("amountPaise", row.amountPaise)
                    putNullable("transactionReference", row.transactionReference)
                    put("balancePaise", row.balancePaise ?: JSONObject.NULL)
                    put("sourceRowNumber", row.sourceRowNumber)
                    put("sourceFingerprint", row.sourceFingerprint)
                    put("status", row.status)
                    putNullable("matchedJournalEntryId", row.matchedJournalEntryId)
                    put("createdAt", row.createdAt)
                })
            }
        })

        root.put("bankAccounts", JSONArray().apply {
            model.bankAccounts.forEach { account ->
                put(JSONObject().apply {
                    put("accountId", account.accountId)
                    put("bankName", account.bankName)
                    put("accountLast4", account.accountLast4)
                    putNullable("ledgerId", account.ledgerId)
                    put("openingBalancePaise", account.openingBalancePaise ?: JSONObject.NULL)
                    put("openingBalanceDate", account.openingBalanceDate ?: JSONObject.NULL)
                    put("lastSmsBalancePaise", account.lastSmsBalancePaise ?: JSONObject.NULL)
                    put("lastSmsBalanceDate", account.lastSmsBalanceDate ?: JSONObject.NULL)
                    put("isActive", account.isActive)
                    put("createdAt", account.createdAt)
                    put("updatedAt", account.updatedAt)
                })
            }
        })

        root.put("assets", JSONArray().apply {
            model.assets.forEach { asset ->
                put(JSONObject().apply {
                    put("assetId", asset.assetId)
                    put("assetName", asset.assetName)
                    put("assetCategory", asset.assetCategory)
                    putNullable("linkedLedgerId", asset.linkedLedgerId)
                    put("purchaseDate", asset.purchaseDate)
                    put("purchaseCostPaise", asset.purchaseCostPaise)
                    put("currentValuePaise", asset.currentValuePaise)
                    putNullable("notes", asset.notes)
                    put("isActive", asset.isActive)
                    put("createdAt", asset.createdAt)
                    put("updatedAt", asset.updatedAt)
                })
            }
        })

        root.put("budgets", JSONArray().apply {
            model.budgets.forEach { budget ->
                put(JSONObject().apply {
                    put("budgetId", budget.budgetId)
                    put("budgetName", budget.budgetName)
                    put("categoryLedgerId", budget.categoryLedgerId)
                    put("periodStart", budget.periodStart)
                    put("periodEnd", budget.periodEnd)
                    put("limitPaise", budget.limitPaise)
                    put("alertPercent", budget.alertPercent)
                    put("isActive", budget.isActive)
                    put("createdAt", budget.createdAt)
                    put("updatedAt", budget.updatedAt)
                })
            }
        })

        root.put("familyMembers", JSONArray().apply {
            model.familyMembers.forEach { member ->
                put(JSONObject().apply {
                    put("memberId", member.memberId)
                    put("displayName", member.displayName)
                    put("relationship", member.relationship)
                    put("isHousehold", member.isHousehold)
                    put("isActive", member.isActive)
                    put("createdAt", member.createdAt)
                    put("updatedAt", member.updatedAt)
                })
            }
        })

        root.put("expenseAllocations", JSONArray().apply {
            model.expenseAllocations.forEach { allocation ->
                put(JSONObject().apply {
                    put("allocationId", allocation.allocationId)
                    put("voucherId", allocation.voucherId)
                    put("memberId", allocation.memberId)
                    put("allocatedAmountPaise", allocation.allocatedAmountPaise)
                    put("allocationType", allocation.allocationType)
                    putNullable("notes", allocation.notes)
                    put("createdAt", allocation.createdAt)
                    put("isActive", allocation.isActive)
                    put("removedAt", allocation.removedAt ?: JSONObject.NULL)
                })
            }
        })

        root.put("merchantCategoryRules", JSONArray().apply {
            model.merchantCategoryRules.forEach { rule ->
                put(JSONObject().apply {
                    put("ruleId", rule.ruleId)
                    put("merchantKey", rule.merchantKey)
                    put("merchantDisplayName", rule.merchantDisplayName)
                    put("direction", rule.direction)
                    put("categoryLedgerId", rule.categoryLedgerId)
                    put("purpose", rule.purpose)
                    put("isEnabled", rule.isEnabled)
                    put("createdAt", rule.createdAt)
                    put("updatedAt", rule.updatedAt)
                })
            }
        })

        root.put("personalLoanAccounts", JSONArray().apply {
            model.personalLoanAccounts.forEach { loan ->
                put(JSONObject().apply {
                    put("loanId", loan.loanId)
                    put("partyName", loan.partyName)
                    put("loanDirection", loan.loanDirection)
                    put("principalPaise", loan.principalPaise)
                    put("outstandingPaise", loan.outstandingPaise)
                    putNullable("annualInterestRatePercent", loan.annualInterestRatePercent)
                    put("startDate", loan.startDate)
                    put("nextDueDate", loan.nextDueDate ?: JSONObject.NULL)
                    put("emiAmountPaise", loan.emiAmountPaise ?: JSONObject.NULL)
                    putNullable("linkedLedgerId", loan.linkedLedgerId)
                    putNullable("notes", loan.notes)
                    put("status", loan.status)
                    put("createdAt", loan.createdAt)
                    put("updatedAt", loan.updatedAt)
                })
            }
        })

        root.put("financialSchedules", JSONArray().apply {
            model.financialSchedules.forEach { item ->
                put(JSONObject().apply {
                    put("scheduleId", item.scheduleId)
                    put("scheduleType", item.scheduleType)
                    put("title", item.title)
                    put("amountPaise", item.amountPaise)
                    put("direction", item.direction)
                    put("frequency", item.frequency)
                    put("nextDueDate", item.nextDueDate)
                    put("endDate", item.endDate ?: JSONObject.NULL)
                    putNullable("linkedLedgerId", item.linkedLedgerId)
                    putNullable("categoryLedgerId", item.categoryLedgerId)
                    putNullable("bankLedgerId", item.bankLedgerId)
                    put("principalOutstandingPaise", item.principalOutstandingPaise ?: JSONObject.NULL)
                    put("annualInterestRateBps", item.annualInterestRateBps ?: JSONObject.NULL)
                    put("statementDay", item.statementDay ?: JSONObject.NULL)
                    put("dueDay", item.dueDay ?: JSONObject.NULL)
                    put("minimumDuePaise", item.minimumDuePaise ?: JSONObject.NULL)
                    putNullable("notes", item.notes)
                    put("isActive", item.isActive)
                    put("createdAt", item.createdAt)
                    put("updatedAt", item.updatedAt)
                })
            }
        })

        root.put("creditCardStatements", JSONArray().apply {
            model.creditCardStatements.forEach { statement ->
                put(JSONObject().apply {
                    put("statementId", statement.statementId)
                    put("cardLedgerId", statement.cardLedgerId)
                    put("statementDate", statement.statementDate)
                    put("dueDate", statement.dueDate)
                    put("totalDuePaise", statement.totalDuePaise)
                    put("minimumDuePaise", statement.minimumDuePaise ?: JSONObject.NULL)
                    putNullable("notes", statement.notes)
                    put("createdAt", statement.createdAt)
                    put("updatedAt", statement.updatedAt)
                })
            }
        })

        root.put("creditCardPaymentAllocations", JSONArray().apply {
            model.creditCardPaymentAllocations.forEach { allocation ->
                put(JSONObject().apply {
                    put("allocationId", allocation.allocationId)
                    put("statementId", allocation.statementId)
                    put("voucherId", allocation.voucherId)
                    put("allocatedAmountPaise", allocation.allocatedAmountPaise)
                    put("isActive", allocation.isActive)
                    put("removedAt", allocation.removedAt ?: JSONObject.NULL)
                    put("createdAt", allocation.createdAt)
                })
            }
        })

        root.put("transactionLearningFeedback", JSONArray().apply {
            model.transactionLearningFeedback.forEach { feedback ->
                put(JSONObject().apply {
                    put("feedbackId", feedback.feedbackId)
                    putNullable("draftId", feedback.draftId)
                    putNullable("voucherId", feedback.voucherId)
                    put("merchantKey", feedback.merchantKey)
                    put("merchantDisplayName", feedback.merchantDisplayName)
                    put("direction", feedback.direction)
                    put("purpose", feedback.purpose)
                    putNullable("originalSuggestedLedgerId", feedback.originalSuggestedLedgerId)
                    put("selectedLedgerId", feedback.selectedLedgerId)
                    put("outcome", feedback.outcome)
                    put("sourceType", feedback.sourceType)
                    put("createdAt", feedback.createdAt)
                })
            }
        })

        return root.toString(2)
    }

    fun fromJson(json: String): BackupFileModel {
        require(json.isNotBlank()) {
            "The backup file is empty."
        }

        val root = try {
            JSONObject(json)
        } catch (exception: Exception) {
            throw IllegalArgumentException(
                "The backup file is not valid JSON.",
                exception
            )
        }

        val formatVersion = root.getInt("backupFormatVersion")
        val databaseVersion = root.getInt("databaseVersion")
        val exportedAt = root.getLong("exportedAt")

        // Older backup files do not contain journal source metadata. Reconstruct
        // the baseline origin from the voucher type instead of treating old OB rows
        // as ordinary vouchers after restore.
        val voucherTypeById = root.requiredArray("vouchers").toList { item ->
            item.requiredString("voucherId") to item.requiredString("voucherType")
        }.toMap()

        require(formatVersion in 1..CURRENT_BACKUP_FORMAT_VERSION) {
            "Unsupported backup format version: $formatVersion."
        }

        require(databaseVersion in 1..CURRENT_DATABASE_VERSION) {
            "This backup was created by an unsupported database version."
        }

        val draftTransactions =
            if (root.has("draftTransactions")) {
                root.requiredArray("draftTransactions").toList { item ->
                    DraftTransactionEntity(
                        draftId = item.requiredString("draftId"),
                        sourceType = item.requiredString("sourceType"),
                        sourceFingerprint = item.nullableString("sourceFingerprint"),
                        originalMessage = item.nullableString("originalMessage"),
                        senderAddress = item.nullableString("senderAddress"),
                        bankName = item.nullableString("bankName"),
                        accountLast4 = item.nullableString("accountLast4"),
                        transactionReference = item.nullableString("transactionReference"),
                        transactionDate = item.getLong("transactionDate"),
                        amountPaise = item.getLong("amountPaise"),
                        currencyCode = item.requiredString("currencyCode"),
                        direction = item.requiredString("direction"),
                        merchantOrParty = item.nullableString("merchantOrParty"),
                        narration = item.requiredString("narration"),
                        status = item.requiredString("status"),
                        confidenceScore = item.getInt("confidenceScore"),
                        duplicateOfDraftId = item.nullableString("duplicateOfDraftId"),
                        createdAt = item.getLong("createdAt"),
                        updatedAt = item.getLong("updatedAt"),
                        postedVoucherId = item.nullableString("postedVoucherId"),
                        eventKind = item.optString("eventKind", "UNKNOWN"),
                        suggestedPurpose = item.optString("suggestedPurpose", "UNKNOWN"),
                        counterpartyType = item.optString("counterpartyType", "UNKNOWN"),
                        requiresPurposeConfirmation = item.optBoolean("requiresPurposeConfirmation", false),
                        confirmedPurpose = item.nullableString("confirmedPurpose"),
                        classificationReason = item.nullableString("classificationReason"),
                        loanRegisterEffectChecked = item.optBoolean("loanRegisterEffectChecked", false),
                        loanRegisterEffectApplied = item.optBoolean("loanRegisterEffectApplied", false),
                        loanRegisterEffectLoanId = item.nullableString("loanRegisterEffectLoanId"),
                        loanRegisterEffectAmountPaise = item.optLong("loanRegisterEffectAmountPaise", 0L),
                        loanRegisterPreviousStatus = item.nullableString("loanRegisterPreviousStatus")
                    )
                }
            } else {
                require(databaseVersion < 2) {
                    "This backup is missing its draft transactions section."
                }
                emptyList()
            }

        val bankStatementTransactions =
            if (root.has("bankStatementTransactions")) {
                root.requiredArray("bankStatementTransactions").toList { item ->
                    BankStatementTransactionEntity(
                        statementRowId = item.requiredString("statementRowId"),
                        importBatchId = item.requiredString("importBatchId"),
                        sourceFileName = item.requiredString("sourceFileName"),
                        bankLedgerId = item.nullableString("bankLedgerId"),
                        transactionDate = item.getLong("transactionDate"),
                        narration = item.requiredString("narration"),
                        direction = item.requiredString("direction"),
                        amountPaise = item.getLong("amountPaise"),
                        transactionReference = item.nullableString("transactionReference"),
                        balancePaise = item.nullableLong("balancePaise"),
                        sourceRowNumber = item.getInt("sourceRowNumber"),
                        sourceFingerprint = item.requiredString("sourceFingerprint"),
                        status = item.requiredString("status"),
                        matchedJournalEntryId = item.nullableString("matchedJournalEntryId"),
                        createdAt = item.getLong("createdAt")
                    )
                }
            } else {
                require(databaseVersion < 3) {
                    "The version 3 backup is missing its bank statement section."
                }
                emptyList()
            }

        val bankAccounts =
            if (root.has("bankAccounts")) {
                root.requiredArray("bankAccounts").toList { item ->
                    BankAccountEntity(
                        accountId = item.requiredString("accountId"),
                        bankName = item.requiredString("bankName"),
                        accountLast4 = item.requiredString("accountLast4"),
                        ledgerId = item.nullableString("ledgerId"),
                        openingBalancePaise = item.nullableLong("openingBalancePaise"),
                        openingBalanceDate = item.nullableLong("openingBalanceDate"),
                        lastSmsBalancePaise = item.nullableLong("lastSmsBalancePaise"),
                        lastSmsBalanceDate = item.nullableLong("lastSmsBalanceDate"),
                        isActive = item.getBoolean("isActive"),
                        createdAt = item.getLong("createdAt"),
                        updatedAt = item.getLong("updatedAt")
                    )
                }
            } else {
                require(databaseVersion < 4) {
                    "The version 4 backup is missing its bank accounts section."
                }
                emptyList()
            }

        val assets =
            if (root.has("assets")) {
                root.requiredArray("assets").toList { item ->
                    AssetEntity(
                        assetId = item.requiredString("assetId"),
                        assetName = item.requiredString("assetName"),
                        assetCategory = item.requiredString("assetCategory"),
                        linkedLedgerId = item.nullableString("linkedLedgerId"),
                        purchaseDate = item.getLong("purchaseDate"),
                        purchaseCostPaise = item.getLong("purchaseCostPaise"),
                        currentValuePaise = item.getLong("currentValuePaise"),
                        notes = item.nullableString("notes"),
                        isActive = item.getBoolean("isActive"),
                        createdAt = item.getLong("createdAt"),
                        updatedAt = item.getLong("updatedAt")
                    )
                }
            } else {
                require(databaseVersion < 5) {
                    "The version 5 backup is missing its assets section."
                }
                emptyList()
            }

        val budgets =
            if (root.has("budgets")) {
                root.requiredArray("budgets").toList { item ->
                    BudgetEntity(
                        budgetId = item.requiredString("budgetId"),
                        budgetName = item.requiredString("budgetName"),
                        categoryLedgerId = item.requiredString("categoryLedgerId"),
                        periodStart = item.getLong("periodStart"),
                        periodEnd = item.getLong("periodEnd"),
                        limitPaise = item.getLong("limitPaise"),
                        alertPercent = item.getInt("alertPercent"),
                        isActive = item.getBoolean("isActive"),
                        createdAt = item.getLong("createdAt"),
                        updatedAt = item.getLong("updatedAt")
                    )
                }
            } else {
                require(databaseVersion < 6) {
                    "The version 6 backup is missing its budgets section."
                }
                emptyList()
            }

        val familyMembers =
            if (root.has("familyMembers")) {
                root.requiredArray("familyMembers").toList { item ->
                    FamilyMemberEntity(
                        memberId = item.requiredString("memberId"),
                        displayName = item.requiredString("displayName"),
                        relationship = item.requiredString("relationship"),
                        isHousehold = item.getBoolean("isHousehold"),
                        isActive = item.getBoolean("isActive"),
                        createdAt = item.getLong("createdAt"),
                        updatedAt = item.getLong("updatedAt")
                    )
                }
            } else {
                require(databaseVersion < 7) {
                    "The version 7 backup is missing its family members section."
                }
                emptyList()
            }

        val expenseAllocations =
            if (root.has("expenseAllocations")) {
                root.requiredArray("expenseAllocations").toList { item ->
                    ExpenseAllocationEntity(
                        allocationId = item.requiredString("allocationId"),
                        voucherId = item.requiredString("voucherId"),
                        memberId = item.requiredString("memberId"),
                        allocatedAmountPaise = item.getLong("allocatedAmountPaise"),
                        allocationType = item.requiredString("allocationType"),
                        notes = item.nullableString("notes"),
                        createdAt = item.getLong("createdAt"),
                        isActive = item.optBoolean("isActive", true),
                        removedAt = item.nullableLong("removedAt")
                    )
                }
            } else {
                require(databaseVersion < 7) {
                    "The version 7 backup is missing its expense allocations section."
                }
                emptyList()
            }

        val merchantCategoryRules =
            if (root.has("merchantCategoryRules")) {
                root.requiredArray("merchantCategoryRules").toList { item ->
                    MerchantCategoryRuleEntity(
                        ruleId = item.requiredString("ruleId"),
                        merchantKey = item.requiredString("merchantKey"),
                        merchantDisplayName = item.requiredString("merchantDisplayName"),
                        direction = item.requiredString("direction"),
                        categoryLedgerId = item.requiredString("categoryLedgerId"),
                        purpose = item.optString("purpose", ""),
                        isEnabled = item.getBoolean("isEnabled"),
                        createdAt = item.getLong("createdAt"),
                        updatedAt = item.getLong("updatedAt")
                    )
                }
            } else {
                require(databaseVersion < 8) {
                    "The version 8 backup is missing its merchant category rules section."
                }
                emptyList()
            }

        val personalLoanAccounts =
            if (root.has("personalLoanAccounts")) {
                root.requiredArray("personalLoanAccounts").toList { item ->
                    PersonalLoanAccountEntity(
                        loanId = item.requiredString("loanId"),
                        partyName = item.requiredString("partyName"),
                        loanDirection = item.requiredString("loanDirection"),
                        principalPaise = item.getLong("principalPaise"),
                        outstandingPaise = item.getLong("outstandingPaise"),
                        annualInterestRatePercent = item.nullableString("annualInterestRatePercent"),
                        startDate = item.getLong("startDate"),
                        nextDueDate = if (item.isNull("nextDueDate")) null else item.getLong("nextDueDate"),
                        emiAmountPaise = if (item.isNull("emiAmountPaise")) null else item.getLong("emiAmountPaise"),
                        linkedLedgerId = item.nullableString("linkedLedgerId"),
                        notes = item.nullableString("notes"),
                        status = item.optString("status", "ACTIVE"),
                        createdAt = item.getLong("createdAt"),
                        updatedAt = item.getLong("updatedAt")
                    )
                }
            } else {
                require(databaseVersion < 10) {
                    "The version 10 backup is missing its personal loan accounts section."
                }
                emptyList()
            }

        val financialYears = if (root.has("financialYears")) {
            root.requiredArray("financialYears").toList { item ->
                FinancialYearEntity(
                    financialYearId = item.requiredString("financialYearId"),
                    label = item.requiredString("label"),
                    startDate = item.getLong("startDate"),
                    endDate = item.getLong("endDate"),
                    status = item.requiredString("status"),
                    previousFinancialYearId = item.nullableString("previousFinancialYearId"),
                    closingEntryId = item.nullableString("closingEntryId"),
                    openingEntryId = item.nullableString("openingEntryId"),
                    createdAt = item.getLong("createdAt"),
                    closedAt = item.nullableLong("closedAt")
                )
            }
        } else {
            require(databaseVersion < 11) {
                "The version 11 backup is missing its financial years section."
            }
            emptyList()
        }

        val financialSchedules = if (root.has("financialSchedules")) {
            root.requiredArray("financialSchedules").toList { item ->
                FinancialScheduleEntity(
                    scheduleId = item.requiredString("scheduleId"),
                    scheduleType = item.requiredString("scheduleType"),
                    title = item.requiredString("title"),
                    amountPaise = item.getLong("amountPaise"),
                    direction = item.requiredString("direction"),
                    frequency = item.requiredString("frequency"),
                    nextDueDate = item.getLong("nextDueDate"),
                    endDate = item.nullableLong("endDate"),
                    linkedLedgerId = item.nullableString("linkedLedgerId"),
                    categoryLedgerId = item.nullableString("categoryLedgerId"),
                    bankLedgerId = item.nullableString("bankLedgerId"),
                    principalOutstandingPaise = item.nullableLong("principalOutstandingPaise"),
                    annualInterestRateBps = item.nullableInt("annualInterestRateBps"),
                    statementDay = item.nullableInt("statementDay"),
                    dueDay = item.nullableInt("dueDay"),
                    minimumDuePaise = item.nullableLong("minimumDuePaise"),
                    notes = item.nullableString("notes"),
                    isActive = item.getBoolean("isActive"),
                    createdAt = item.getLong("createdAt"),
                    updatedAt = item.getLong("updatedAt")
                )
            }
        } else {
            require(databaseVersion < 13) {
                "The version 13 backup is missing its financial schedules section."
            }
            emptyList()
        }

        val creditCardStatements = if (root.has("creditCardStatements")) {
            root.requiredArray("creditCardStatements").toList { item ->
                CreditCardStatementEntity(
                    statementId = item.requiredString("statementId"),
                    cardLedgerId = item.requiredString("cardLedgerId"),
                    statementDate = item.getLong("statementDate"),
                    dueDate = item.getLong("dueDate"),
                    totalDuePaise = item.getLong("totalDuePaise"),
                    minimumDuePaise = item.nullableLong("minimumDuePaise"),
                    notes = item.nullableString("notes"),
                    createdAt = item.getLong("createdAt"),
                    updatedAt = item.getLong("updatedAt")
                )
            }
        } else {
            require(databaseVersion < 17) {
                "The version 17 backup is missing its credit-card statements section."
            }
            emptyList()
        }

        val creditCardPaymentAllocations = if (root.has("creditCardPaymentAllocations")) {
            root.requiredArray("creditCardPaymentAllocations").toList { item ->
                CreditCardPaymentAllocationEntity(
                    allocationId = item.requiredString("allocationId"),
                    statementId = item.requiredString("statementId"),
                    voucherId = item.requiredString("voucherId"),
                    allocatedAmountPaise = item.getLong("allocatedAmountPaise"),
                    isActive = item.optBoolean("isActive", true),
                    removedAt = item.nullableLong("removedAt"),
                    createdAt = item.getLong("createdAt")
                )
            }
        } else {
            require(databaseVersion < 17) {
                "The version 17 backup is missing its credit-card payment allocations section."
            }
            emptyList()
        }

        val transactionLearningFeedback = if (root.has("transactionLearningFeedback")) {
            root.requiredArray("transactionLearningFeedback").toList { item ->
                TransactionLearningFeedbackEntity(
                    feedbackId = item.requiredString("feedbackId"),
                    draftId = item.nullableString("draftId"),
                    voucherId = item.nullableString("voucherId"),
                    merchantKey = item.requiredString("merchantKey"),
                    merchantDisplayName = item.requiredString("merchantDisplayName"),
                    direction = item.requiredString("direction"),
                    purpose = item.requiredString("purpose"),
                    originalSuggestedLedgerId = item.nullableString("originalSuggestedLedgerId"),
                    selectedLedgerId = item.requiredString("selectedLedgerId"),
                    outcome = item.requiredString("outcome"),
                    sourceType = item.requiredString("sourceType"),
                    createdAt = item.getLong("createdAt")
                )
            }
        } else {
            // Older backup formats predate explicit learning history.
            emptyList()
        }

        val model = BackupFileModel(
            backupFormatVersion = formatVersion,
            databaseVersion = databaseVersion,
            exportedAt = exportedAt,

            ledgers = root.requiredArray("ledgers").toList { item ->
                LedgerEntity(
                    ledgerId = item.requiredString("ledgerId"),
                    ledgerCode = item.requiredString("ledgerCode"),
                    ledgerName = item.requiredString("ledgerName"),
                    accountType = item.requiredString("accountType"),
                    parentLedgerId = item.nullableString("parentLedgerId"),
                    isActive = item.getBoolean("isActive"),
                    accountSubType = item.optString("accountSubType", "GENERAL"),
                    normalBalance = item.optString("normalBalance", ""),
                    cashFlowCategory = item.optString("cashFlowCategory", "AUTO")
                )
            },

            vouchers = root.requiredArray("vouchers").toList { item ->
                VoucherEntity(
                    voucherId = item.requiredString("voucherId"),
                    voucherNumber = item.requiredString("voucherNumber"),
                    voucherType = item.requiredString("voucherType"),
                    voucherDate = item.getLong("voucherDate"),
                    narration = item.requiredString("narration"),
                    externalReference = item.optString("externalReference")
                        .takeIf { it.isNotBlank() && it != "null" }
                        ?.trim()
                        ?.replace(" ", "")
                        ?.uppercase(Locale.ROOT),
                    referenceDate = if (item.isNull("referenceDate")) null else item.optLong("referenceDate"),
                    referenceNumber = item.optString("referenceNumber").takeIf { it.isNotBlank() && it != "null" },
                    voucherMode = item.optString("voucherMode", "ACCOUNTING"),
                    bookName = item.optString("bookName").takeIf { it.isNotBlank() && it != "null" },
                    preparedBy = item.optString("preparedBy").takeIf { it.isNotBlank() && it != "null" },
                    approvedBy = item.optString("approvedBy").takeIf { it.isNotBlank() && it != "null" }
                )
            },

            journalEntries = root.requiredArray("journalEntries").toList { item ->
                JournalEntryEntity(
                    entryId = item.requiredString("entryId"),
                    voucherId = item.requiredString("voucherId"),
                    postingDate = item.getLong("postingDate"),
                    financialYearId = item.nullableString("financialYearId"),
                    postingSequence = item.nullableLong("postingSequence"),
                    reversalOfVoucherId = item.nullableString("reversalOfVoucherId"),
                    correctsVoucherId = item.nullableString("correctsVoucherId"),
                    sourceType = item.nullableString("sourceType")
                        ?: when (voucherTypeById[item.requiredString("voucherId")].orEmpty()
                            .uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")) {
                            "OPENINGBALANCE" -> "OPENING_BALANCE"
                            "YEARENDCLOSE" -> "YEAR_END_CLOSE"
                            else -> "VOUCHER"
                        }
                )
            },

            journalLines = root.requiredArray("journalLines").toList { item ->
                JournalLineEntity(
                    lineId = item.requiredString("lineId"),
                    entryId = item.requiredString("entryId"),
                    ledgerId = item.requiredString("ledgerId"),
                    debitAmountPaise = item.getLong("debitAmountPaise"),
                    creditAmountPaise = item.getLong("creditAmountPaise"),
                    billReferenceType = item.optString("billReferenceType").takeIf { it.isNotBlank() && it != "null" },
                    billReference = item.optString("billReference").takeIf { it.isNotBlank() && it != "null" },
                    costCentre = item.optString("costCentre").takeIf { it.isNotBlank() && it != "null" }
                )
            },

            draftTransactions = draftTransactions,
            bankStatementTransactions = bankStatementTransactions,
            bankAccounts = bankAccounts,
            assets = assets,
            budgets = budgets,
            familyMembers = familyMembers,
            expenseAllocations = expenseAllocations,
            merchantCategoryRules = merchantCategoryRules,
            personalLoanAccounts = personalLoanAccounts,
            financialYears = financialYears,
            financialSchedules = financialSchedules,
            creditCardStatements = creditCardStatements,
            creditCardPaymentAllocations = creditCardPaymentAllocations,
            transactionLearningFeedback = transactionLearningFeedback
        )

        validateModel(model)
        return model
    }

    private fun validateModel(model: BackupFileModel) {
        require(model.backupFormatVersion in 1..CURRENT_BACKUP_FORMAT_VERSION) {
            "Unsupported backup format version."
        }

        require(model.databaseVersion in 1..CURRENT_DATABASE_VERSION) {
            "Unsupported database version."
        }

        require(model.exportedAt > 0L) {
            "Invalid backup creation date."
        }

        requireUniqueIds(model.ledgers.map { it.ledgerId }, "ledger")
        requireUniqueIds(model.vouchers.map { it.voucherId }, "voucher")
        val normalizedVoucherReferences = model.vouchers.mapNotNull { voucher ->
            voucher.externalReference?.trim()?.replace(" ", "")?.uppercase(Locale.ROOT)
                ?.takeIf { it.length >= 6 }
        }
        requireUniqueIds(normalizedVoucherReferences, "voucher transaction reference")
        requireUniqueIds(model.journalEntries.map { it.entryId }, "journal entry")
        requireUniqueIds(model.journalLines.map { it.lineId }, "journal line")
        requireUniqueIds(model.financialYears.map { it.financialYearId }, "financial year")
        requireUniqueIds(model.draftTransactions.map { it.draftId }, "draft transaction")
        requireUniqueIds(
            model.bankStatementTransactions.map { it.statementRowId },
            "bank statement transaction"
        )
        requireUniqueIds(model.bankAccounts.map { it.accountId }, "bank account")
        requireUniqueIds(model.assets.map { it.assetId }, "asset")
        requireUniqueIds(model.budgets.map { it.budgetId }, "budget")
        requireUniqueIds(model.familyMembers.map { it.memberId }, "family member")
        requireUniqueIds(model.expenseAllocations.map { it.allocationId }, "expense allocation")
        requireUniqueIds(model.merchantCategoryRules.map { it.ruleId }, "merchant category rule")
        requireUniqueIds(model.personalLoanAccounts.map { it.loanId }, "personal loan account")
        requireUniqueIds(model.financialSchedules.map { it.scheduleId }, "financial schedule")
        requireUniqueIds(model.creditCardStatements.map { it.statementId }, "credit-card statement")
        requireUniqueIds(model.creditCardPaymentAllocations.map { it.allocationId }, "credit-card payment allocation")
        requireUniqueIds(model.transactionLearningFeedback.map { it.feedbackId }, "transaction learning feedback")

        val ledgerIds = model.ledgers.map { it.ledgerId }.toSet()
        val voucherIds = model.vouchers.map { it.voucherId }.toSet()
        val entryIds = model.journalEntries.map { it.entryId }.toSet()
        val draftIds = model.draftTransactions.map { it.draftId }.toSet()
        val financialYearIds = model.financialYears.map { it.financialYearId }.toSet()
        val statementIds = model.creditCardStatements.map { it.statementId }.toSet()

        require(model.financialYears.map { it.label }.distinct().size == model.financialYears.size) {
            "The backup contains duplicate financial year labels."
        }
        model.financialYears.forEach { year ->
            require(year.label.isNotBlank() && year.startDate < year.endDate) {
                "A financial year has an invalid label or date range."
            }
            require(year.status in setOf("OPEN", "CLOSING", "CLOSED")) {
                "A financial year has an invalid status."
            }
            require(year.previousFinancialYearId == null || year.previousFinancialYearId in financialYearIds) {
                "A financial year refers to a missing previous financial year."
            }
            require(year.closingEntryId == null || year.closingEntryId in entryIds) {
                "A financial year refers to a missing closing journal entry."
            }
            require(year.openingEntryId == null || year.openingEntryId in entryIds) {
                "A financial year refers to a missing opening journal entry."
            }
        }
        model.journalEntries.forEach { entry ->
            require(entry.financialYearId == null || entry.financialYearId in financialYearIds) {
                "A journal entry refers to a missing financial year."
            }
        }
        model.journalEntries.forEach { entry ->
            require(entry.reversalOfVoucherId == null || entry.reversalOfVoucherId in voucherIds) {
                "A reversal journal entry refers to a missing original voucher."
            }
            require(entry.correctsVoucherId == null || entry.correctsVoucherId in voucherIds) {
                "A corrected journal entry refers to a missing original voucher."
            }
        }

        model.personalLoanAccounts.forEach { loan ->
            require(loan.partyName.isNotBlank()) { "A personal loan has an empty party name." }
            require(loan.loanDirection in setOf("GIVEN", "TAKEN")) { "A personal loan has an invalid direction." }
            require(loan.principalPaise > 0L && loan.outstandingPaise >= 0L &&
                loan.outstandingPaise <= loan.principalPaise
            ) { "A personal loan has invalid principal or outstanding values." }
            require(loan.startDate > 0L) { "A personal loan has an invalid start date." }
            require(loan.linkedLedgerId == null || loan.linkedLedgerId in ledgerIds) {
                "A personal loan refers to a missing ledger."
            }
        }

        model.financialSchedules.forEach { schedule ->
            require(schedule.scheduleType in setOf("RECURRING", "EMI", "CREDIT_CARD")) {
                "A financial schedule has an invalid type."
            }
            require(schedule.title.isNotBlank() && schedule.amountPaise > 0L) {
                "A financial schedule must have a title and a positive amount."
            }
            require(schedule.direction in setOf("INCOME", "EXPENSE", "PAYMENT")) {
                "A financial schedule has an invalid direction."
            }
            require(schedule.frequency in setOf("WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY", "ONE_TIME")) {
                "A financial schedule has an invalid frequency."
            }
            require(schedule.nextDueDate > 0L && (schedule.endDate == null || schedule.endDate >= schedule.nextDueDate)) {
                "A financial schedule has an invalid date range."
            }
            require(schedule.linkedLedgerId == null || schedule.linkedLedgerId in ledgerIds) {
                "A financial schedule refers to a missing linked ledger."
            }
            require(schedule.categoryLedgerId == null || schedule.categoryLedgerId in ledgerIds) {
                "A financial schedule refers to a missing category ledger."
            }
            require(schedule.bankLedgerId == null || schedule.bankLedgerId in ledgerIds) {
                "A financial schedule refers to a missing bank ledger."
            }
            require(schedule.principalOutstandingPaise == null || schedule.principalOutstandingPaise >= 0L) {
                "A financial schedule has a negative outstanding principal."
            }
            require(schedule.annualInterestRateBps == null || schedule.annualInterestRateBps in 0..10000) {
                "A financial schedule has an invalid interest rate."
            }
            require(schedule.statementDay == null || schedule.statementDay in 1..31) {
                "A financial schedule has an invalid statement day."
            }
            require(schedule.dueDay == null || schedule.dueDay in 1..31) {
                "A financial schedule has an invalid due day."
            }
            require(
                schedule.minimumDuePaise == null ||
                    (schedule.scheduleType == "CREDIT_CARD" &&
                        schedule.minimumDuePaise in 0L..schedule.amountPaise)
            ) {
                "A credit-card minimum due must be between zero and the statement total."
            }
            require(schedule.scheduleType != "CREDIT_CARD" || schedule.dueDay != null) {
                "A credit-card schedule must include its due day."
            }
        }

        val cardStatementKeys = model.creditCardStatements.map { it.cardLedgerId + "|" + it.statementDate }
        require(cardStatementKeys.size == cardStatementKeys.toSet().size) {
            "The backup contains duplicate credit-card statement cycles."
        }
        model.creditCardStatements.forEach { statement ->
            val cardLedger = model.ledgers.firstOrNull { it.ledgerId == statement.cardLedgerId }
            require(cardLedger != null && cardLedger.accountType.equals("LIABILITY", ignoreCase = true)) {
                "A credit-card statement refers to a missing or non-liability ledger."
            }
            require(statement.statementDate > 0L && statement.dueDate >= statement.statementDate) {
                "A credit-card statement has an invalid statement or due date."
            }
            require(statement.totalDuePaise > 0L) {
                "A credit-card statement must have a positive total due."
            }
            require(statement.minimumDuePaise == null ||
                statement.minimumDuePaise in 0L..statement.totalDuePaise
            ) {
                "A credit-card statement has an invalid minimum due."
            }
        }
        val allocationKeys = model.creditCardPaymentAllocations.filter { it.isActive }.map { it.statementId + "|" + it.voucherId }
        require(allocationKeys.size == allocationKeys.toSet().size) {
            "The backup contains duplicate payment allocations for the same statement and voucher."
        }
        model.creditCardPaymentAllocations.forEach { allocation ->
            require(allocation.statementId in statementIds && allocation.voucherId in voucherIds) {
                "A credit-card payment allocation refers to a missing statement or voucher."
            }
            require(allocation.allocatedAmountPaise > 0L) {
                "A credit-card payment allocation must be positive."
            }
            require(
                if (allocation.isActive) allocation.removedAt == null
                else allocation.removedAt != null && allocation.removedAt >= allocation.createdAt
            ) {
                "A credit-card allocation has inconsistent active/removal audit metadata."
            }
            require(allocation.createdAt > 0L) {
                "A credit-card allocation has an invalid creation date."
            }
        }
        val allocatedByStatement = model.creditCardPaymentAllocations.filter { it.isActive }.groupBy { it.statementId }
        model.creditCardStatements.forEach { statement ->
            val allocated = allocatedByStatement[statement.statementId].orEmpty()
                .fold(0L) { total, allocation -> Math.addExact(total, allocation.allocatedAmountPaise) }
            require(allocated <= statement.totalDuePaise) {
                "Credit-card payment allocations exceed the statement total."
            }
        }

        val statementById = model.creditCardStatements.associateBy { it.statementId }
        val voucherById = model.vouchers.associateBy { it.voucherId }
        val entriesByVoucher = model.journalEntries.groupBy { it.voucherId }
        val reversedVoucherIds = model.journalEntries.mapNotNull { it.reversalOfVoucherId }.toSet()
        val activeAllocationsByVoucherAndLedger = model.creditCardPaymentAllocations
            .filter { it.isActive }
            .groupBy { allocation ->
                statementById.getValue(allocation.statementId).cardLedgerId to allocation.voucherId
            }
        activeAllocationsByVoucherAndLedger.forEach { (key, allocations) ->
            val cardLedgerId = key.first
            val voucherId = key.second
            val voucher = voucherById[voucherId]
            require(voucher != null && voucher.voucherType.equals("PAYMENT", ignoreCase = true) && voucherId !in reversedVoucherIds) {
                "A card payment allocation must refer to a payment voucher."
            }
            val entryIdsForVoucher = entriesByVoucher[voucherId].orEmpty().map { it.entryId }.toSet()
            val paymentCapacity = model.journalLines.asSequence()
                .filter { it.entryId in entryIdsForVoucher && it.ledgerId == cardLedgerId }
                .fold(0L) { total, line -> Math.addExact(total, line.debitAmountPaise) }
            val allocated = allocations.fold(0L) { total, allocation ->
                Math.addExact(total, allocation.allocatedAmountPaise)
            }
            require(paymentCapacity > 0L && allocated <= paymentCapacity) {
                "Card payment allocations exceed the posted payment amount for the selected card ledger."
            }
        }

        val merchantRuleKeys = model.merchantCategoryRules.map {
            it.merchantKey.trim().lowercase() + "|" + it.direction.trim().uppercase() + "|" + it.purpose.trim().uppercase()
        }
        require(merchantRuleKeys.size == merchantRuleKeys.toSet().size) {
            "The backup contains duplicate merchant category rules."
        }

        model.ledgers.forEach { ledger ->
            require(ledger.ledgerId.isNotBlank()) {
                "A ledger has an empty ID."
            }
            require(ledger.cashFlowCategory.trim().uppercase() in setOf(
                "AUTO", "OPERATING", "INVESTING", "FINANCING", "UNCLASSIFIED"
            )) {
                "A ledger has an invalid cash-flow classification."
            }

            require(
                ledger.parentLedgerId == null ||
                    ledger.parentLedgerId in ledgerIds
            ) {
                "A ledger refers to a missing parent ledger."
            }

            require(ledger.parentLedgerId != ledger.ledgerId) {
                "A ledger cannot be its own parent."
            }
        }

        model.bankAccounts.forEach { account ->
            require(account.bankName.isNotBlank()) {
                "A bank account has an empty bank name."
            }
            require(account.accountLast4.matches(Regex("\\d{4}"))) {
                "A bank account must contain exactly four account digits."
            }
            require(
                account.ledgerId == null || account.ledgerId in ledgerIds
            ) {
                "A bank account refers to a missing ledger."
            }
        }

        model.assets.forEach { asset ->
            require(asset.assetName.isNotBlank()) {
                "An asset has an empty name."
            }
            require(asset.assetCategory.isNotBlank()) {
                "An asset has an empty category."
            }
            require(asset.purchaseCostPaise >= 0L && asset.currentValuePaise >= 0L) {
                "An asset contains a negative value."
            }
            require(asset.purchaseDate > 0L) {
                "An asset has an invalid purchase date."
            }
            require(asset.linkedLedgerId == null || asset.linkedLedgerId in ledgerIds) {
                "An asset refers to a missing ledger."
            }
        }

        model.budgets.forEach { budget ->
            require(budget.budgetName.isNotBlank()) {
                "A budget has an empty name."
            }
            require(budget.categoryLedgerId in ledgerIds) {
                "A budget refers to a missing category ledger."
            }
            require(budget.periodStart > 0L && budget.periodEnd >= budget.periodStart) {
                "A budget has an invalid date range."
            }
            require(budget.limitPaise > 0L) {
                "A budget limit must be greater than zero."
            }
            require(budget.alertPercent in 1..100) {
                "A budget alert percentage must be between 1 and 100."
            }
        }

        model.familyMembers.forEach { member ->
            require(member.displayName.isNotBlank()) {
                "A family member has an empty name."
            }
            require(member.relationship.isNotBlank()) {
                "A family member has an empty relationship."
            }
        }

        model.merchantCategoryRules.forEach { rule ->
            require(rule.merchantKey.isNotBlank()) {
                "A merchant category rule has an empty merchant key."
            }
            require(rule.merchantDisplayName.isNotBlank()) {
                "A merchant category rule has an empty display name."
            }
            require(rule.direction in setOf("DEBIT", "CREDIT")) {
                "A merchant category rule has an invalid transaction direction."
            }
            require(rule.categoryLedgerId in ledgerIds) {
                "A merchant category rule refers to a missing category ledger."
            }
        }

        val familyMemberIds = model.familyMembers.map { it.memberId }.toSet()
        model.expenseAllocations.forEach { allocation ->
            require(allocation.voucherId in voucherIds) {
                "An expense allocation refers to a missing voucher."
            }
            require(allocation.memberId in familyMemberIds) {
                "An expense allocation refers to a missing family member."
            }
            require(allocation.allocatedAmountPaise > 0L) {
                "An expense allocation must have a positive amount."
            }
            require(allocation.allocationType in setOf("INDIVIDUAL", "SHARED")) {
                "An expense allocation has an invalid allocation type."
            }
        }

        model.vouchers.forEach { voucher ->
            require(voucher.voucherId.isNotBlank()) {
                "A voucher has an empty ID."
            }
        }

        model.journalEntries.forEach { entry ->
            require(entry.voucherId in voucherIds) {
                "A journal entry refers to a missing voucher."
            }
        }

        model.journalLines.forEach { line ->
            require(line.entryId in entryIds) {
                "A journal line refers to a missing journal entry."
            }

            require(line.ledgerId in ledgerIds) {
                "A journal line refers to a missing ledger."
            }

            require(line.debitAmountPaise >= 0L) {
                "A journal line contains a negative debit."
            }

            require(line.creditAmountPaise >= 0L) {
                "A journal line contains a negative credit."
            }

            require(
                (line.debitAmountPaise > 0L) !=
                    (line.creditAmountPaise > 0L)
            ) {
                "A journal line must contain exactly one positive debit or credit amount."
            }
        }

        val linesByEntry = model.journalLines.groupBy { it.entryId }
        model.journalEntries.forEach { entry ->
            val entryLines = linesByEntry[entry.entryId].orEmpty()
            require(entryLines.isNotEmpty()) {
                "A journal entry has no journal lines."
            }
            val debitTotal = entryLines.fold(0L) { total, line ->
                Math.addExact(total, line.debitAmountPaise)
            }
            val creditTotal = entryLines.fold(0L) { total, line ->
                Math.addExact(total, line.creditAmountPaise)
            }
            require(debitTotal == creditTotal) {
                "A journal entry is not balanced. Debit and credit totals must match."
            }
        }

        val expenseLedgerIds = model.ledgers
            .filter { it.accountType.trim().uppercase() in setOf("EXPENSE", "EXPENSES") }
            .map { it.ledgerId }
            .toSet()
        val entryIdsByVoucher = model.journalEntries.groupBy { it.voucherId }
        val expenseTotalsByVoucher = model.vouchers.associate { voucher ->
            val voucherEntryIds = entryIdsByVoucher[voucher.voucherId]
                .orEmpty()
                .map { it.entryId }
                .toSet()
            val netExpense = model.journalLines.asSequence()
                .filter { it.entryId in voucherEntryIds && it.ledgerId in expenseLedgerIds }
                .fold(0L) { total, line ->
                    Math.addExact(
                        total,
                        Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    )
                }
            voucher.voucherId to netExpense
        }
        // Inactive allocations remain as audit history after reversal/correction.
        model.expenseAllocations.filter { it.isActive }
            .groupBy { it.voucherId }.forEach { (voucherId, records) ->
            FamilyExpenseAllocationValidator.validate(
                expenseAmountPaise = expenseTotalsByVoucher[voucherId] ?: 0L,
                shares = records.map { record ->
                    FamilyExpenseShare(
                        memberId = record.memberId,
                        amountPaise = record.allocatedAmountPaise
                    )
                }
            )
        }

        model.draftTransactions.forEach { draft ->
            require(draft.amountPaise >= 0L) {
                "A draft transaction contains a negative amount."
            }

            require(draft.confidenceScore in 0..100) {
                "A draft transaction has an invalid confidence score."
            }

            require(
                draft.duplicateOfDraftId == null ||
                    draft.duplicateOfDraftId in draftIds
            ) {
                "A draft refers to a missing duplicate transaction."
            }

            require(
                draft.postedVoucherId == null ||
                    draft.postedVoucherId in voucherIds
            ) {
                "A draft refers to a missing posted voucher."
            }
        }

        model.bankStatementTransactions.forEach { row ->
            require(row.importBatchId.isNotBlank()) {
                "A bank statement transaction has an empty batch ID."
            }

            require(row.sourceFileName.isNotBlank()) {
                "A bank statement transaction has an empty source file name."
            }

            require(row.amountPaise > 0L) {
                "A bank statement transaction must have a positive amount."
            }

            require(row.direction == "DEBIT" || row.direction == "CREDIT") {
                "A bank statement transaction has an invalid direction."
            }

            require(row.sourceRowNumber > 0) {
                "A bank statement transaction has an invalid source row number."
            }

            require(row.sourceFingerprint.isNotBlank()) {
                "A bank statement transaction has an empty fingerprint."
            }

            require(
                row.bankLedgerId == null ||
                    row.bankLedgerId in ledgerIds
            ) {
                "A bank statement transaction refers to a missing bank ledger."
            }

            require(
                row.matchedJournalEntryId == null ||
                    row.matchedJournalEntryId in entryIds
            ) {
                "A bank statement transaction refers to a missing journal entry."
            }

            require(
                row.status in setOf(
                    "IMPORTED",
                    "MATCHED",
                    "POSSIBLE_DUPLICATE",
                    "IGNORED"
                )
            ) {
                "A bank statement transaction has an invalid status."
            }
        }
    }

    private fun requireUniqueIds(ids: List<String>, recordName: String) {
        require(ids.all { it.isNotBlank() }) {
            "A $recordName has an empty ID."
        }

        require(ids.size == ids.toSet().size) {
            "The backup contains duplicate $recordName IDs."
        }
    }

    private fun JSONObject.putNullable(
        key: String,
        value: String?
    ) {
        put(key, value ?: JSONObject.NULL)
    }

    private fun JSONObject.requiredString(key: String): String {
        require(has(key) && !isNull(key)) {
            "Missing required field: $key."
        }

        return getString(key)
    }

    private fun JSONObject.nullableString(key: String): String? {
        if (!has(key) || isNull(key)) {
            return null
        }

        return getString(key)
    }

    private fun JSONObject.nullableInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return getInt(key)
    }

    private fun JSONObject.nullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) {
            return null
        }

        return getLong(key)
    }

    private fun JSONObject.requiredArray(key: String): JSONArray {
        require(has(key) && !isNull(key)) {
            "Missing required backup section: $key."
        }

        return getJSONArray(key)
    }

    private fun <T> JSONArray.toList(
        converter: (JSONObject) -> T
    ): List<T> {
        return (0 until length()).map { index ->
            val item = getJSONObject(index)
            converter(item)
        }
    }
}
