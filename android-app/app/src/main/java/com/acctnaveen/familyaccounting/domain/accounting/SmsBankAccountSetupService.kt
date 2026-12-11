package com.acctnaveen.familyaccounting.domain.accounting

import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import java.util.Locale
import java.util.UUID

data class SmsBankAccountSetupResult(
    val account: BankAccountEntity,
    val ledger: LedgerEntity,
    val createdAccount: Boolean,
    val createdLedger: Boolean
)

class SmsBankAccountSetupService {

    suspend fun createOrLink(
        database: AppDatabase,
        bankName: String,
        accountLast4: String
    ): SmsBankAccountSetupResult {
        val cleanBankName = BankIdentityNormalizer.canonicalize(bankName)
        val cleanLast4 = accountLast4.filter(Char::isDigit)
        require(cleanBankName.isNotBlank()) { "Bank name could not be identified from this SMS." }
        require(cleanLast4.length == 4) { "Enter the last four digits of the bank account." }

        return database.withTransaction {
            ChartOfAccountsSeeder.ensureSeeded(database.ledgerDao())

            val bankDao = database.bankAccountDao()
            val ledgerDao = database.ledgerDao()
            val normalizedMatches = bankDao.getAllForLookup().filter {
                it.accountLast4 == cleanLast4 &&
                    BankIdentityNormalizer.canonicalize(it.bankName) == cleanBankName
            }
            require(normalizedMatches.size <= 1) {
                "More than one existing $cleanBankName account ends in $cleanLast4. Resolve the duplicate bank records before linking SMS."
            }
            val existingAccount = normalizedMatches.singleOrNull()
                ?: bankDao.findByBankAndLast4(cleanBankName, cleanLast4)
            var account = existingAccount
            var createdAccount = false
            var createdLedger = false

            if (account == null) {
                val newAccount = BankAccountEntity(
                    accountId = UUID.randomUUID().toString(),
                    bankName = cleanBankName,
                    accountLast4 = cleanLast4
                )
                bankDao.insertIfNotExists(newAccount)
                account = bankDao.findByBankAndLast4(cleanBankName, cleanLast4)
                    ?: throw IllegalStateException("Unable to create the bank account.")
                createdAccount = account.accountId == newAccount.accountId
            }

            var linkedLedger = account.ledgerId?.let { ledgerDao.getById(it) }
            if (linkedLedger == null || !linkedLedger.isActive ||
                linkedLedger.accountType.uppercase(Locale.ROOT) != "ASSET"
            ) {
                val savingsParent = ledgerDao.getById("coa_1020")
                    ?: throw IllegalStateException("Savings Bank Accounts group is missing.")
                val allLedgers = ledgerDao.getAll()
                val nextCode = (allLedgers.asSequence()
                    .filter { it.parentLedgerId == savingsParent.ledgerId }
                    .mapNotNull { it.ledgerCode.toIntOrNull() }
                    .maxOrNull() ?: 102000) + 1
                val newLedger = LedgerEntity(
                    ledgerId = UUID.randomUUID().toString(),
                    ledgerCode = nextCode.toString(),
                    ledgerName = "$cleanBankName Savings XXXX$cleanLast4",
                    accountType = "ASSET",
                    parentLedgerId = savingsParent.ledgerId,
                    isActive = true,
                    accountSubType = "BANK",
                    cashFlowCategory = "OPERATING"
                )
                ledgerDao.insert(newLedger)
                bankDao.linkLedger(account.accountId, newLedger.ledgerId)
                account = bankDao.getById(account.accountId)
                    ?: throw IllegalStateException("Bank account was created but could not be reloaded.")
                linkedLedger = newLedger
                createdLedger = true
            } else if (account.ledgerId.isNullOrBlank()) {
                throw IllegalStateException("Bank account ledger link is missing.")
            }

            SmsBankAccountSetupResult(
                account = account,
                ledger = requireNotNull(linkedLedger),
                createdAccount = createdAccount,
                createdLedger = createdLedger
            )
        }
    }
}
