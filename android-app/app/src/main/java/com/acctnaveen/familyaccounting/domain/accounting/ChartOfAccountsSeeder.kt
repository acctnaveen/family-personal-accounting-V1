package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.dao.LedgerDao
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Starter chart for Indian household and personal accounting.
 * Seeded by ledger code, so running this more than once never duplicates
 * an existing chart entry or overwrites a user's custom ledger.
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
        Definition("1010", "Cash in Hand", "ASSET", "1000"),
        Definition("1020", "Savings Bank Accounts", "ASSET", "1000"),
        Definition("1030", "Current Bank Accounts", "ASSET", "1000"),
        Definition("1040", "UPI and Wallet Balances", "ASSET", "1000"),
        Definition("1050", "Fixed Deposits and RD", "ASSET", "1000"),
        Definition("1060", "Mutual Funds", "ASSET", "1000"),
        Definition("1070", "Shares and Securities", "ASSET", "1000"),
        Definition("1080", "Gold and Jewellery", "ASSET", "1000"),
        Definition("1090", "Land and Property", "ASSET", "1000"),
        Definition("1100", "Vehicles", "ASSET", "1000"),
        Definition("1110", "Security Deposits", "ASSET", "1000"),
        Definition("1120", "Money Receivable", "ASSET", "1000"),
        Definition("1130", "Other Assets", "ASSET", "1000"),

        Definition("2000", "LIABILITIES", "LIABILITY"),
        Definition("2010", "Credit Card Outstanding", "LIABILITY", "2000"),
        Definition("2020", "Home Loan", "LIABILITY", "2000"),
        Definition("2030", "Vehicle Loan", "LIABILITY", "2000"),
        Definition("2040", "Personal Loan", "LIABILITY", "2000"),
        Definition("2050", "Education Loan", "LIABILITY", "2000"),
        Definition("2060", "Money Borrowed", "LIABILITY", "2000"),
        Definition("2070", "Bills and Utilities Payable", "LIABILITY", "2000"),
        Definition("2080", "Other Liabilities", "LIABILITY", "2000"),

        Definition("3000", "EQUITY AND CAPITAL", "EQUITY"),
        Definition("3010", "Personal Capital", "EQUITY", "3000"),
        Definition("3020", "Opening Balance Equity", "EQUITY", "3000"),
        Definition("3030", "Retained Surplus", "EQUITY", "3000"),

        Definition("4000", "INCOME", "INCOME"),
        Definition("4010", "Salary", "INCOME", "4000"),
        Definition("4020", "Bonus and Incentives", "INCOME", "4000"),
        Definition("4030", "Professional and Freelance Income", "INCOME", "4000"),
        Definition("4040", "Rental Income", "INCOME", "4000"),
        Definition("4050", "Interest Received", "INCOME", "4000"),
        Definition("4060", "Dividend Received", "INCOME", "4000"),
        Definition("4070", "Cashback and Rewards", "INCOME", "4000"),
        Definition("4080", "Gifts Received", "INCOME", "4000"),
        Definition("4090", "Other Income", "INCOME", "4000"),

        Definition("5000", "EXPENSES", "EXPENSE"),
        Definition("5010", "Groceries and Daily Needs", "EXPENSE", "5000"),
        Definition("5020", "House Rent", "EXPENSE", "5000"),
        Definition("5030", "Electricity", "EXPENSE", "5000"),
        Definition("5040", "Water and Gas", "EXPENSE", "5000"),
        Definition("5050", "Mobile and Internet", "EXPENSE", "5000"),
        Definition("5060", "Fuel and Transport", "EXPENSE", "5000"),
        Definition("5070", "Vehicle Maintenance", "EXPENSE", "5000"),
        Definition("5080", "Medical and Healthcare", "EXPENSE", "5000"),
        Definition("5090", "Health and Life Insurance", "EXPENSE", "5000"),
        Definition("5100", "Education and School Fees", "EXPENSE", "5000"),
        Definition("5110", "Household and Repairs", "EXPENSE", "5000"),
        Definition("5120", "Dining and Food Delivery", "EXPENSE", "5000"),
        Definition("5130", "Shopping and Clothing", "EXPENSE", "5000"),
        Definition("5140", "Personal Care", "EXPENSE", "5000"),
        Definition("5150", "Subscriptions and Apps", "EXPENSE", "5000"),
        Definition("5160", "Entertainment", "EXPENSE", "5000"),
        Definition("5170", "Travel and Holidays", "EXPENSE", "5000"),
        Definition("5180", "Family Support", "EXPENSE", "5000"),
        Definition("5190", "Bank Charges", "EXPENSE", "5000"),
        Definition("5200", "Loan Interest", "EXPENSE", "5000"),
        Definition("5210", "Taxes and Government Fees", "EXPENSE", "5000"),
        Definition("5220", "Gifts and Donations", "EXPENSE", "5000"),
        Definition("5230", "Miscellaneous Expenses", "EXPENSE", "5000")
    )

    suspend fun ensureSeeded(ledgerDao: LedgerDao) = seedMutex.withLock {
        val existingByCode = ledgerDao.getAll()
            .associateBy { it.ledgerCode.trim().uppercase() }
            .toMutableMap()

        defaultChart.forEach { definition ->
            val code = definition.code
            if (existingByCode.containsKey(code)) return@forEach

            val parentId = definition.parentCode?.let { parentCode ->
                existingByCode[parentCode]?.ledgerId
                    ?: throw IllegalStateException(
                        "Chart parent $parentCode is missing for $code."
                    )
            }

            val ledger = LedgerEntity(
                ledgerId = "coa_$code",
                ledgerCode = code,
                ledgerName = definition.name,
                accountType = definition.type,
                parentLedgerId = parentId,
                isActive = true
            )
            ledgerDao.insert(ledger)
            existingByCode[code] = ledger
        }
    }
}
