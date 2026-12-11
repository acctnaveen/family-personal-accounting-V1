package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.dao.LedgerDao
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Starter chart for Indian household and personal accounting.
 * Seeded by ledger code, so rerunning the seeder never duplicates a ledger.
 * Existing user-created ledgers are never renamed or re-parented.
 */
object ChartOfAccountsSeeder {
    private val seedMutex = Mutex()

    data class Definition(
        val code: String,
        val name: String,
        val type: String,
        val parentCode: String? = null
    )

    val defaultChart: List<Definition> = listOf(
        Definition("1000", "ASSETS", "ASSET"),
        Definition("1001", "Current and Liquid Assets", "ASSET", "1000"),
        Definition("1002", "Investments and Deposits", "ASSET", "1000"),
        Definition("1003", "Property and Personal Assets", "ASSET", "1000"),
        Definition("1010", "Cash in Hand", "ASSET", "1001"),
        Definition("1020", "Savings Bank Accounts", "ASSET", "1001"),
        Definition("1030", "Current Bank Accounts", "ASSET", "1001"),
        Definition("1040", "UPI and Wallet Balances", "ASSET", "1001"),
        Definition("1050", "Fixed Deposits and RD", "ASSET", "1002"),
        Definition("1060", "Mutual Funds", "ASSET", "1002"),
        Definition("1070", "Shares and Securities", "ASSET", "1002"),
        Definition("1080", "Gold and Jewellery", "ASSET", "1003"),
        Definition("1090", "Land and Property", "ASSET", "1003"),
        Definition("1100", "Vehicles", "ASSET", "1003"),
        Definition("1110", "Security Deposits", "ASSET", "1001"),
        Definition("1120", "Money Receivable", "ASSET", "1001"),
        Definition("1130", "Other Assets", "ASSET", "1003"),

        Definition("2000", "LIABILITIES", "LIABILITY"),
        Definition("2001", "Current Liabilities", "LIABILITY", "2000"),
        Definition("2002", "Long-term Loans", "LIABILITY", "2000"),
        Definition("2010", "Credit Card Outstanding", "LIABILITY", "2001"),
        Definition("2020", "Home Loan", "LIABILITY", "2002"),
        Definition("2030", "Vehicle Loan", "LIABILITY", "2002"),
        Definition("2040", "Personal Loan", "LIABILITY", "2002"),
        Definition("2050", "Education Loan", "LIABILITY", "2002"),
        Definition("2060", "Money Borrowed", "LIABILITY", "2001"),
        Definition("2070", "Bills and Utilities Payable", "LIABILITY", "2001"),
        Definition("2080", "Other Liabilities", "LIABILITY", "2001"),

        Definition("3000", "EQUITY AND CAPITAL", "EQUITY"),
        Definition("3010", "Personal Capital", "EQUITY", "3000"),
        Definition("3020", "Opening Balance Equity", "EQUITY", "3000"),
        Definition("3030", "Retained Surplus", "EQUITY", "3000"),

        Definition("4000", "INCOME", "INCOME"),
        Definition("4001", "Employment Income", "INCOME", "4000"),
        Definition("4002", "Professional Income", "INCOME", "4000"),
        Definition("4003", "Property and Investment Income", "INCOME", "4000"),
        Definition("4004", "Other and Miscellaneous Income", "INCOME", "4000"),
        Definition("4010", "Salary", "INCOME", "4001"),
        Definition("4020", "Bonus and Incentives", "INCOME", "4001"),
        Definition("4030", "Professional and Freelance Income", "INCOME", "4002"),
        Definition("4040", "Rental Income", "INCOME", "4003"),
        Definition("4050", "Interest Received", "INCOME", "4003"),
        Definition("4060", "Dividend Received", "INCOME", "4003"),
        Definition("4070", "Cashback and Rewards", "INCOME", "4004"),
        Definition("4080", "Gifts Received", "INCOME", "4004"),
        Definition("4090", "Other Income", "INCOME", "4004"),

        Definition("5000", "EXPENSES", "EXPENSE"),
        Definition("5001", "Home and Utilities", "EXPENSE", "5000"),
        Definition("5002", "Transport and Vehicle", "EXPENSE", "5000"),
        Definition("5003", "Health and Education", "EXPENSE", "5000"),
        Definition("5004", "Lifestyle and Family", "EXPENSE", "5000"),
        Definition("5005", "Financial and Other Expenses", "EXPENSE", "5000"),
        Definition("5010", "Groceries and Daily Needs", "EXPENSE", "5001"),
        Definition("5020", "House Rent", "EXPENSE", "5001"),
        Definition("5030", "Electricity", "EXPENSE", "5001"),
        Definition("5040", "Water and Gas", "EXPENSE", "5001"),
        Definition("5050", "Mobile and Internet", "EXPENSE", "5001"),
        Definition("5060", "Fuel and Transport", "EXPENSE", "5002"),
        Definition("5070", "Vehicle Maintenance", "EXPENSE", "5002"),
        Definition("5080", "Medical and Healthcare", "EXPENSE", "5003"),
        Definition("5090", "Health and Life Insurance", "EXPENSE", "5003"),
        Definition("5100", "Education and School Fees", "EXPENSE", "5003"),
        Definition("5110", "Household and Repairs", "EXPENSE", "5001"),
        Definition("5120", "Dining and Food Delivery", "EXPENSE", "5004"),
        Definition("5130", "Shopping and Clothing", "EXPENSE", "5004"),
        Definition("5140", "Personal Care", "EXPENSE", "5004"),
        Definition("5150", "Subscriptions and Apps", "EXPENSE", "5004"),
        Definition("5160", "Entertainment", "EXPENSE", "5004"),
        Definition("5170", "Travel and Holidays", "EXPENSE", "5004"),
        Definition("5180", "Family Support", "EXPENSE", "5004"),
        Definition("5190", "Bank Charges", "EXPENSE", "5005"),
        Definition("5200", "Loan Interest", "EXPENSE", "5005"),
        Definition("5210", "Taxes and Government Fees", "EXPENSE", "5005"),
        Definition("5220", "Gifts and Donations", "EXPENSE", "5004"),
        Definition("5230", "Miscellaneous Expenses", "EXPENSE", "5005")
    )

    suspend fun ensureSeeded(ledgerDao: LedgerDao) = seedMutex.withLock {
        val existingByCode = ledgerDao.getAll()
            .associateBy { it.ledgerCode.trim().uppercase() }
            .toMutableMap()

        defaultChart.forEach { definition ->
            val existing = existingByCode[definition.code]
            val desiredParentId = definition.parentCode?.let { parentCode ->
                existingByCode[parentCode]?.ledgerId
                    ?: throw IllegalStateException("Chart parent " + parentCode + " is missing for " + definition.code + ".")
            }

            if (existing != null) {
                // Reconcile only immutable app-seeded IDs to the canonical COA.
                // User-created ledgers are never renamed, reclassified or re-parented.
                if (existing.ledgerId == "coa_" + definition.code) {
                    val normalBalance = when (definition.type) {
                        "ASSET", "EXPENSE" -> "DEBIT"
                        "LIABILITY", "EQUITY", "INCOME" -> "CREDIT"
                        else -> ""
                    }
                    val canonical = existing.copy(
                        ledgerName = definition.name,
                        accountType = definition.type,
                        parentLedgerId = desiredParentId,
                        normalBalance = normalBalance,
                        accountSubType = if (existing.accountSubType.equals("GENERAL", true)) {
                            definition.defaultAccountSubType()
                        } else {
                            existing.accountSubType
                        },
                        cashFlowCategory = if (existing.cashFlowCategory.equals("AUTO", true)) {
                            definition.defaultCashFlowCategory()
                        } else {
                            existing.cashFlowCategory
                        }
                    )
                    if (canonical != existing) {
                        ledgerDao.update(canonical)
                        existingByCode[definition.code] = canonical
                    }
                }
                return@forEach
            }

            val ledger = LedgerEntity(
                ledgerId = "coa_" + definition.code,
                ledgerCode = definition.code,
                ledgerName = definition.name,
                accountType = definition.type,
                parentLedgerId = desiredParentId,
                isActive = true,
                accountSubType = definition.defaultAccountSubType(),
                normalBalance = when (definition.type) {
                    "ASSET", "EXPENSE" -> "DEBIT"
                    "LIABILITY", "EQUITY", "INCOME" -> "CREDIT"
                    else -> ""
                },
                cashFlowCategory = definition.defaultCashFlowCategory()
            )
            ledgerDao.insert(ledger)
            existingByCode[definition.code] = ledger
        }
    }

    private fun Definition.defaultAccountSubType(): String = when {
        type == "EQUITY" -> "CAPITAL"
        type == "INCOME" -> "INCOME"
        type == "EXPENSE" -> "EXPENSE"
        code == "1010" -> "CASH"
        code in setOf("1020", "1030") -> "BANK"
        code == "1040" -> "WALLET"
        code == "1120" -> "RECEIVABLE"
        code in setOf("1050", "1060", "1070", "1080", "1090", "1100", "1110", "1130") -> "INVESTMENT"
        code == "2010" -> "CREDIT_CARD"
        code in setOf("2020", "2030", "2040", "2050") -> "LOAN"
        code in setOf("2060", "2070", "2080") -> "PAYABLE"
        else -> "GENERAL"
    }

    private fun Definition.defaultCashFlowCategory(): String = when {
        type == "INCOME" || type == "EXPENSE" -> "OPERATING"
        type == "EQUITY" -> "FINANCING"
        type == "ASSET" && (
            code in setOf("1002", "1003", "1110", "1120") ||
                parentCode in setOf("1002", "1003")
        ) -> "INVESTING"
        type == "ASSET" && (code == "1001" || parentCode == "1001") -> "OPERATING"
        type == "LIABILITY" && (code == "2002" || parentCode == "2002") -> "FINANCING"
        type == "LIABILITY" && (code == "2001" || parentCode == "2001") -> "OPERATING"
        else -> "AUTO"
    }

    private fun Definition.typeRootCode(): String = when (type) {
        "ASSET" -> "1000"
        "LIABILITY" -> "2000"
        "EQUITY" -> "3000"
        "INCOME" -> "4000"
        "EXPENSE" -> "5000"
        else -> error("Unknown account type: " + type)
    }
}
