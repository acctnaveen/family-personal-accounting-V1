
package com.acctnaveen.familyaccounting.data.backup

import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardStatementEntity
import com.acctnaveen.familyaccounting.data.local.entity.AssetEntity
import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import com.acctnaveen.familyaccounting.data.local.entity.TransactionLearningFeedbackEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupJsonCodecTest {

    private fun sampleBankRows(): List<BankStatementTransactionEntity> {
        return listOf(
            BankStatementTransactionEntity(
                statementRowId = "ROW-001",
                importBatchId = "BATCH-001",
                sourceFileName = "bank_statement.csv",
                bankLedgerId = "LEDGER-001",
                transactionDate = 1735689600000L,
                narration = "UPI payment",
                direction = "DEBIT",
                amountPaise = 125000L,
                transactionReference = "UTR-001",
                balancePaise = null,
                sourceRowNumber = 2,
                sourceFingerprint = "FINGERPRINT-001",
                status = "IMPORTED",
                matchedJournalEntryId = null,
                createdAt = 1735689600000L
            ),
            BankStatementTransactionEntity(
                statementRowId = "ROW-002",
                importBatchId = "BATCH-001",
                sourceFileName = "bank_statement.csv",
                bankLedgerId = "LEDGER-001",
                transactionDate = 1735776000000L,
                narration = "Salary credit",
                direction = "CREDIT",
                amountPaise = 5000000L,
                transactionReference = "UTR-002",
                balancePaise = 7500000L,
                sourceRowNumber = 3,
                sourceFingerprint = "FINGERPRINT-002",
                status = "MATCHED",
                matchedJournalEntryId = null,
                createdAt = 1735776000000L
            )
        )
    }

    private fun sampleModel(): BackupFileModel {
        return BackupFileModel(
            backupFormatVersion = 1,
            databaseVersion = 19,
            exportedAt = 1735776000000L,
            ledgers = listOf(
                LedgerEntity(
                    ledgerId = "LEDGER-001",
                    ledgerCode = "BANK001",
                    ledgerName = "Bank Account",
                    accountType = "ASSET"
                ),
                LedgerEntity(
                    ledgerId = "EXPENSE-001",
                    ledgerCode = "EXP001",
                    ledgerName = "Groceries",
                    accountType = "EXPENSE"
                ),
                LedgerEntity(
                    ledgerId = "CARD-001",
                    ledgerCode = "CC001",
                    ledgerName = "HDFC Credit Card",
                    accountType = "LIABILITY"
                )
            ),
            vouchers = listOf(
                VoucherEntity(
                    voucherId = "VOUCHER-001",
                    voucherNumber = "EXP-001",
                    voucherType = "PAYMENT",
                    voucherDate = 1735776000000L,
                    narration = "Family grocery expense",
                    externalReference = "UTR-1234567890",
                    referenceDate = 1735689600000L,
                    referenceNumber = "INV-102",
                    voucherMode = "INVOICE_SINGLE",
                    bookName = "Naveen Family",
                    preparedBy = "Naveen",
                    approvedBy = "Family Review"
                ),
                VoucherEntity(
                    voucherId = "VOUCHER-CARD-PAY",
                    voucherNumber = "PV-2025-00001",
                    voucherType = "PAYMENT",
                    voucherDate = 1735776000000L,
                    narration = "Credit card bill payment"
                )
            ),
            journalEntries = listOf(
                JournalEntryEntity(
                    entryId = "ENTRY-001",
                    voucherId = "VOUCHER-001",
                    postingDate = 1735776000000L,
                    financialYearId = "FY-2024",
                    postingSequence = 1L,
                    // Source metadata must survive even when a voucher label is misleading.
                    sourceType = "OPENING_BALANCE"
                ),
                JournalEntryEntity(
                    entryId = "ENTRY-CARD-PAY",
                    voucherId = "VOUCHER-CARD-PAY",
                    postingDate = 1735776000000L,
                    financialYearId = "FY-2024",
                    postingSequence = 2L
                )
            ),
            draftTransactions = listOf(
                DraftTransactionEntity(
                    draftId = "DRAFT-P2P",
                    sourceType = "SMS",
                    sourceFingerprint = "P2P-FINGERPRINT",
                    transactionDate = 1735776000000L,
                    amountPaise = 500000L,
                    direction = "DEBIT",
                    merchantOrParty = "Rahul",
                    narration = "UPI transfer",
                    eventKind = "ACTUAL_DEBIT",
                    suggestedPurpose = "UNKNOWN",
                    counterpartyType = "PERSON",
                    requiresPurposeConfirmation = true,
                    confirmedPurpose = "LOAN_GIVEN",
                    classificationReason = "Person-to-person UPI purpose confirmed by user."
                )
            ),
            financialYears = listOf(
                FinancialYearEntity(
                    financialYearId = "FY-2024",
                    label = "FY 2024-25",
                    startDate = 1711929600000L,
                    endDate = 1743465599999L,
                    status = "OPEN",
                    createdAt = 1735776000000L
                )
            ),
            journalLines = listOf(
                JournalLineEntity(
                    lineId = "LINE-001",
                    entryId = "ENTRY-001",
                    ledgerId = "EXPENSE-001",
                    debitAmountPaise = 50000L,
                    creditAmountPaise = 0L,
                    billReferenceType = "AGST_REF",
                    billReference = "INV-102",
                    costCentre = "Household"
                ),
                JournalLineEntity(
                    lineId = "LINE-002",
                    entryId = "ENTRY-001",
                    ledgerId = "LEDGER-001",
                    debitAmountPaise = 0L,
                    creditAmountPaise = 50000L
                ),
                JournalLineEntity(
                    lineId = "LINE-CARD-001",
                    entryId = "ENTRY-CARD-PAY",
                    ledgerId = "CARD-001",
                    debitAmountPaise = 500000L,
                    creditAmountPaise = 0L
                ),
                JournalLineEntity(
                    lineId = "LINE-CARD-002",
                    entryId = "ENTRY-CARD-PAY",
                    ledgerId = "LEDGER-001",
                    debitAmountPaise = 0L,
                    creditAmountPaise = 500000L
                )
            ),
            familyMembers = listOf(
                FamilyMemberEntity(
                    memberId = "MEMBER-HOUSEHOLD",
                    displayName = "Household",
                    relationship = "Shared household",
                    isHousehold = true
                ),
                FamilyMemberEntity(
                    memberId = "MEMBER-1",
                    displayName = "Primary member",
                    relationship = "Self"
                )
            ),
            expenseAllocations = listOf(
                ExpenseAllocationEntity(
                    allocationId = "ALLOC-001",
                    voucherId = "VOUCHER-001",
                    memberId = "MEMBER-HOUSEHOLD",
                    allocatedAmountPaise = 50000L,
                    allocationType = "SHARED"
                )
            ),
            bankStatementTransactions = sampleBankRows(),
            bankAccounts = listOf(
                BankAccountEntity(
                    accountId = "BANK-001",
                    bankName = "HDFC Bank",
                    accountLast4 = "1234",
                    ledgerId = "LEDGER-001",
                    openingBalancePaise = 250000L,
                    openingBalanceDate = 1735689600000L,
                    lastSmsBalancePaise = 375000L,
                    lastSmsBalanceDate = 1735776000000L
                )
            ),
            assets = listOf(
                AssetEntity(
                    assetId = "ASSET-001",
                    assetName = "Family Car",
                    assetCategory = "Vehicle",
                    linkedLedgerId = "LEDGER-001",
                    purchaseDate = 1735689600000L,
                    purchaseCostPaise = 85000000L,
                    currentValuePaise = 62000000L,
                    notes = "Personal use"
                )
            ),
            budgets = listOf(
                BudgetEntity(
                    budgetId = "BUDGET-001",
                    budgetName = "Monthly groceries",
                    categoryLedgerId = "EXPENSE-001",
                    periodStart = 1735689600000L,
                    periodEnd = 1738367999999L,
                    limitPaise = 2500000L,
                    alertPercent = 80
                )
            ),
            personalLoanAccounts = listOf(
                PersonalLoanAccountEntity(
                    loanId = "LOAN-001",
                    partyName = "Rahul",
                    loanDirection = "GIVEN",
                    principalPaise = 5000000L,
                    outstandingPaise = 3500000L,
                    annualInterestRatePercent = "0",
                    startDate = 1735776000000L,
                    nextDueDate = 1738368000000L,
                    emiAmountPaise = 500000L,
                    linkedLedgerId = "LEDGER-001",
                    notes = "Personal loan"
                )
            ),
            merchantCategoryRules = listOf(
                MerchantCategoryRuleEntity(
                    ruleId = "RULE-001",
                    merchantKey = "swiggy",
                    merchantDisplayName = "Swiggy",
                    direction = "DEBIT",
                    categoryLedgerId = "EXPENSE-001",
                    purpose = "EXPENSE"
                ),
                MerchantCategoryRuleEntity(
                    ruleId = "RULE-002",
                    merchantKey = "swiggy",
                    merchantDisplayName = "Swiggy",
                    direction = "DEBIT",
                    categoryLedgerId = "EXPENSE-001",
                    purpose = "LOAN_GIVEN"
                )
            ),
            financialSchedules = listOf(
                FinancialScheduleEntity(
                    scheduleId = "SCHEDULE-001",
                    scheduleType = "RECURRING",
                    title = "Monthly electricity bill",
                    amountPaise = 250000L,
                    direction = "EXPENSE",
                    frequency = "MONTHLY",
                    nextDueDate = 1738368000000L,
                    linkedLedgerId = "LEDGER-001",
                    categoryLedgerId = "EXPENSE-001",
                    bankLedgerId = "LEDGER-001",
                    notes = "Household bill reminder",
                    createdAt = 1735776000000L,
                    updatedAt = 1735776000000L
                ),
                FinancialScheduleEntity(
                    scheduleId = "SCHEDULE-CARD-001",
                    scheduleType = "CREDIT_CARD",
                    title = "HDFC credit card",
                    amountPaise = 2500000L,
                    direction = "PAYMENT",
                    frequency = "MONTHLY",
                    nextDueDate = 1738368000000L,
                    statementDay = 20,
                    dueDay = 5,
                    minimumDuePaise = 250000L,
                    notes = "Statement cycle and minimum due",
                    createdAt = 1735776000000L,
                    updatedAt = 1735776000000L
                )
            ),
            creditCardStatements = listOf(
                CreditCardStatementEntity(
                    statementId = "CARD-STMT-001",
                    cardLedgerId = "CARD-001",
                    statementDate = 1735689600000L,
                    dueDate = 1737504000000L,
                    totalDuePaise = 2500000L,
                    minimumDuePaise = 250000L,
                    notes = "December statement",
                    createdAt = 1735689600000L,
                    updatedAt = 1735689600000L
                )
            ),
            creditCardPaymentAllocations = listOf(
                CreditCardPaymentAllocationEntity(
                    allocationId = "CARD-ALLOC-001",
                    statementId = "CARD-STMT-001",
                    voucherId = "VOUCHER-CARD-PAY",
                    allocatedAmountPaise = 500000L,
                    createdAt = 1735776000000L
                ),
                CreditCardPaymentAllocationEntity(
                    allocationId = "CARD-ALLOC-002",
                    statementId = "CARD-STMT-001",
                    voucherId = "VOUCHER-CARD-PAY",
                    allocatedAmountPaise = 250000L,
                    isActive = false,
                    removedAt = 1735862400000L,
                    createdAt = 1735776000000L
                )
            )
        )
    }

    @Test
    fun backupRoundTrip_preservesBankStatementTransactions() {
        val original = sampleModel()

        val json = BackupJsonCodec.toJson(original)
        val restored = BackupJsonCodec.fromJson(json)

        assertEquals(original.ledgers, restored.ledgers)
        assertEquals(original.vouchers, restored.vouchers)
        assertEquals(original.financialYears, restored.financialYears)
        assertEquals(original.financialSchedules, restored.financialSchedules)
        assertEquals(original.creditCardStatements, restored.creditCardStatements)
        assertEquals(original.creditCardPaymentAllocations, restored.creditCardPaymentAllocations)
        assertEquals(original.journalEntries, restored.journalEntries)
        assertEquals(original.journalLines, restored.journalLines)
        assertEquals(original.draftTransactions, restored.draftTransactions)
        assertEquals(original.personalLoanAccounts, restored.personalLoanAccounts)
        assertEquals(original.bankAccounts, restored.bankAccounts)
        assertEquals(original.assets, restored.assets)
        assertEquals(original.budgets, restored.budgets)
        assertEquals(original.familyMembers, restored.familyMembers)
        assertEquals(original.expenseAllocations, restored.expenseAllocations)
        assertEquals(original.merchantCategoryRules, restored.merchantCategoryRules)
        assertEquals(
            original.bankStatementTransactions,
            restored.bankStatementTransactions
        )
        assertNull(restored.bankStatementTransactions[0].balancePaise)
        assertEquals(
            7500000L,
            restored.bankStatementTransactions[1].balancePaise
        )
    }

    @Test
    fun legacyBackupWithoutJournalSourceTypeInfersOpeningBalanceFromVoucherType() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.put("databaseVersion", 23)
        json.getJSONArray("vouchers").getJSONObject(0).put("voucherType", "OPENING BALANCE")
        json.getJSONArray("journalEntries").getJSONObject(0).remove("sourceType")

        val restored = BackupJsonCodec.fromJson(json.toString())

        assertEquals("OPENING_BALANCE", restored.journalEntries.first().sourceType)
    }

    @Test
    fun legacyVersionSixteenBackupWithoutCardStatementSectionsRemainsReadable() {
        val legacyJson = JSONObject(BackupJsonCodec.toJson(sampleModel())).apply {
            put("databaseVersion", 16)
            remove("creditCardStatements")
            remove("creditCardPaymentAllocations")
        }

        val restored = BackupJsonCodec.fromJson(legacyJson.toString())

        assertTrue(restored.creditCardStatements.isEmpty())
        assertTrue(restored.creditCardPaymentAllocations.isEmpty())
    }

    @Test
    fun rejectsCardPaymentAllocationsGreaterThanStatementTotal() {
        val original = sampleModel()
        val invalid = original.copy(
            creditCardPaymentAllocations = listOf(
                original.creditCardPaymentAllocations.first().copy(
                    allocatedAmountPaise = original.creditCardStatements.single().totalDuePaise + 1L
                )
            )
        )

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.toJson(invalid)
        }
    }

    @Test
    fun rejectsCreditCardMinimumDueGreaterThanStatementTotal() {
        val original = sampleModel()
        val invalid = original.copy(
            financialSchedules = original.financialSchedules.map { schedule ->
                if (schedule.scheduleType == "CREDIT_CARD") {
                    schedule.copy(minimumDuePaise = schedule.amountPaise + 1L)
                } else {
                    schedule
                }
            }
        )

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.toJson(invalid)
        }
    }

    @Test
    fun rejectsCreditCardStatementDayOutsideRange() {
        val original = sampleModel()
        val invalid = original.copy(
            financialSchedules = original.financialSchedules.map { schedule ->
                if (schedule.scheduleType == "CREDIT_CARD") {
                    schedule.copy(statementDay = 32)
                } else {
                    schedule
                }
            }
        )

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.toJson(invalid)
        }
    }

    @Test
    fun versionFifteenBackupWithoutMinimumDueFieldRemainsCompatible() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.put("databaseVersion", 15)
        val schedules = json.getJSONArray("financialSchedules")
        for (index in 0 until schedules.length()) {
            val schedule = schedules.getJSONObject(index)
            schedule.remove("minimumDuePaise")
            if (schedule.optString("scheduleType") == "CREDIT_CARD") {
                schedule.put("statementDay", JSONObject.NULL)
            }
        }

        val restored = BackupJsonCodec.fromJson(json.toString())

        val restoredCardSchedule = restored.financialSchedules.single { it.scheduleType == "CREDIT_CARD" }
        assertNull(restoredCardSchedule.minimumDuePaise)
        assertNull(restoredCardSchedule.statementDay)
    }

    @Test
    fun versionOneBackupWithoutNewSections_isAccepted() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))

        json.put("databaseVersion", 1)
        json.remove("draftTransactions")
        json.remove("bankStatementTransactions")
        json.remove("bankAccounts")
        json.remove("budgets")
        json.remove("familyMembers")
        json.remove("expenseAllocations")

        val restored = BackupJsonCodec.fromJson(json.toString())

        assertEquals(1, restored.databaseVersion)
        assertEquals(emptyList<BankStatementTransactionEntity>(),
            restored.bankStatementTransactions)
        assertEquals(emptyList<com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity>(),
            restored.draftTransactions)
    }

    @Test
    fun versionTwoBackupWithoutBankStatementSection_isAccepted() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))

        json.put("databaseVersion", 2)
        json.remove("bankStatementTransactions")
        json.remove("bankAccounts")

        val restored = BackupJsonCodec.fromJson(json.toString())

        assertEquals(2, restored.databaseVersion)
        assertEquals(
            emptyList<BankStatementTransactionEntity>(),
            restored.bankStatementTransactions
        )
    }

    @Test
    fun versionTwoBackupWithoutDraftTransactions_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))

        json.put("databaseVersion", 2)
        json.remove("bankStatementTransactions")
        json.remove("draftTransactions")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun versionThreeBackupWithoutBankStatementSection_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.put("databaseVersion", 3)

        json.remove("bankStatementTransactions")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun versionThreeBackupWithoutBankAccounts_isAccepted() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.put("databaseVersion", 3)
        json.remove("bankAccounts")

        val restored = BackupJsonCodec.fromJson(json.toString())

        assertEquals(emptyList<BankAccountEntity>(), restored.bankAccounts)
    }

    @Test
    fun versionFourBackupWithoutBankAccounts_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.remove("bankAccounts")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun versionFourBackupWithoutAssets_isAccepted() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.put("databaseVersion", 4)
        json.remove("assets")
        json.remove("budgets")
        json.remove("familyMembers")
        json.remove("expenseAllocations")

        val restored = BackupJsonCodec.fromJson(json.toString())

        assertEquals(emptyList<AssetEntity>(), restored.assets)
    }

    @Test
    fun versionFiveBackupWithoutAssets_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.remove("assets")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun versionFiveBackupWithoutBudgets_isAccepted() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.put("databaseVersion", 5)
        json.remove("budgets")

        val restored = BackupJsonCodec.fromJson(json.toString())

        assertEquals(emptyList<BudgetEntity>(), restored.budgets)
    }

    @Test
    fun versionSixBackupWithoutBudgets_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.remove("budgets")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun versionSixBackupWithoutFamilySections_isAccepted() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.put("databaseVersion", 6)
        json.remove("familyMembers")
        json.remove("expenseAllocations")

        val restored = BackupJsonCodec.fromJson(json.toString())

        assertEquals(emptyList<FamilyMemberEntity>(), restored.familyMembers)
        assertEquals(emptyList<ExpenseAllocationEntity>(), restored.expenseAllocations)
    }

    @Test
    fun versionSevenBackupWithoutFamilyMembers_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.remove("familyMembers")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun versionSevenBackupWithoutExpenseAllocations_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.remove("expenseAllocations")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun versionSevenBackupWithoutMerchantRules_isAccepted() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.put("databaseVersion", 7)
        json.remove("merchantCategoryRules")

        val restored = BackupJsonCodec.fromJson(json.toString())

        assertEquals(emptyList<MerchantCategoryRuleEntity>(), restored.merchantCategoryRules)
    }

    @Test
    fun versionEightBackupWithoutMerchantRules_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.remove("merchantCategoryRules")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun merchantCategoryRuleWithMissingLedger_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.getJSONArray("merchantCategoryRules")
            .getJSONObject(0)
            .put("categoryLedgerId", "MISSING-LEDGER")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun expenseAllocationThatDoesNotMatchVoucherExpense_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.getJSONArray("expenseAllocations")
            .getJSONObject(0)
            .put("allocatedAmountPaise", 40000L)

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun expenseAllocationWithMissingFamilyMember_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.getJSONArray("expenseAllocations")
            .getJSONObject(0)
            .put("memberId", "MISSING-MEMBER")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun duplicateBudgetIds_areRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        val budgets = json.getJSONArray("budgets")
        budgets.put(JSONObject(budgets.getJSONObject(0).toString()))

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun duplicateAssetIds_areRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        val assets = json.getJSONArray("assets")
        assets.put(assets.getJSONObject(0).let { JSONObject(it.toString()).put("assetId", "ASSET-001") })

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun duplicateBankStatementRowIds_areRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        val rows = json.getJSONArray("bankStatementTransactions")

        rows.getJSONObject(1).put("statementRowId", "ROW-001")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun invalidBankStatementDirection_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        val rows = json.getJSONArray("bankStatementTransactions")

        rows.getJSONObject(0).put("direction", "UNKNOWN")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun bankStatementTransactionWithZeroAmount_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        val rows = json.getJSONArray("bankStatementTransactions")

        rows.getJSONObject(0).put("amountPaise", 0L)

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun bankStatementTransactionWithMissingLedger_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        val rows = json.getJSONArray("bankStatementTransactions")

        rows.getJSONObject(0).put("bankLedgerId", "MISSING-LEDGER")

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun zeroValueJournalLine_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.getJSONArray("journalLines")
            .getJSONObject(0)
            .put("debitAmountPaise", 0L)
            .put("creditAmountPaise", 0L)

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun journalEntryWithBothDebitAndCreditOnOneLine_isRejected() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.getJSONArray("journalLines")
            .getJSONObject(0)
            .put("creditAmountPaise", 1L)

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }

    @Test
    fun unbalancedJournalEntry_isRejectedBeforeRestore() {
        val json = JSONObject(BackupJsonCodec.toJson(sampleModel()))
        json.getJSONArray("journalLines")
            .getJSONObject(1)
            .put("creditAmountPaise", 49_999L)

        assertThrows(IllegalArgumentException::class.java) {
            BackupJsonCodec.fromJson(json.toString())
        }
    }
    @Test
    fun backupRejectsDuplicateNormalizedVoucherExternalReferences() {
        val model = sampleModel()
        val duplicatedVouchers = model.vouchers.mapIndexed { index, voucher ->
            if (index == 1) voucher.copy(externalReference = " utr-1234567890 ")
            else voucher
        }

        val failure = runCatching {
            BackupJsonCodec.toJson(model.copy(vouchers = duplicatedVouchers))
        }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("duplicate", ignoreCase = true))
    }


    @Test
    fun cashFlowCategoryIsPreservedInBackupRoundTrip() {
        val original = sampleModel()
        val ledger = original.ledgers.first().copy(cashFlowCategory = "INVESTING")
        val model = original.copy(ledgers = listOf(ledger) + original.ledgers.drop(1))

        val restored = BackupJsonCodec.fromJson(BackupJsonCodec.toJson(model))

        assertEquals("INVESTING", restored.ledgers.first().cashFlowCategory)
    }

    @Test
    fun inactiveFamilyAllocationHistoryCanBeBackedUpAfterVoucherReversal() {
        val base = sampleModel()
        val inactiveAllocation = base.expenseAllocations.single().copy(
            isActive = false,
            removedAt = 1735862400000L
        )
        val reversedVoucherModel = base.copy(expenseAllocations = listOf(inactiveAllocation))

        val restored = BackupJsonCodec.fromJson(BackupJsonCodec.toJson(reversedVoucherModel))

        assertEquals(inactiveAllocation, restored.expenseAllocations.single())
    }

    @Test
    fun loanRegisterEffectMetadataRoundTrips() {
        val draft = sampleModel().draftTransactions.single().copy(
            postedVoucherId = "VOUCHER-001",
            loanRegisterEffectChecked = true,
            loanRegisterEffectApplied = true,
            loanRegisterEffectLoanId = "LOAN-001",
            loanRegisterEffectAmountPaise = 125_000L,
            loanRegisterPreviousStatus = "OVERDUE"
        )
        val original = sampleModel().copy(draftTransactions = listOf(draft))

        val restored = BackupJsonCodec.fromJson(BackupJsonCodec.toJson(original))

        assertEquals(draft, restored.draftTransactions.single())
    }

    @Test
    fun explicitLearningFeedbackIsPreservedInBackupRoundTrip() {
        val feedback = TransactionLearningFeedbackEntity(
            feedbackId = "FEEDBACK-1",
            draftId = "SMS-1",
            voucherId = "VOUCHER-1",
            merchantKey = "coffee corner",
            merchantDisplayName = "Coffee Corner POS",
            direction = "DEBIT",
            purpose = "PERSONAL_EXPENSE",
            originalSuggestedLedgerId = "LEDGER-OLD",
            selectedLedgerId = "LEDGER-NEW",
            outcome = "CORRECTED",
            sourceType = "SMS_REVIEW",
            createdAt = 1735862400000L
        )
        val original = sampleModel().copy(transactionLearningFeedback = listOf(feedback))
        val restored = BackupJsonCodec.fromJson(BackupJsonCodec.toJson(original))
        assertEquals(listOf(feedback), restored.transactionLearningFeedback)
    }


}
