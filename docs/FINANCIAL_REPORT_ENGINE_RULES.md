# Chart of Accounts to Financial Reports — Accounting Engine Rules

## 1. Single source of truth

The Chart of Accounts (COA) classifies each posting ledger. Posted voucher journal lines are the only source for report amounts. Never calculate a report from SMS drafts, bank statement rows, dashboard caches, merchant rules, or manually stored balances.

Each journal line resolves by `ledgerId` to one COA ledger. The ledger's `accountType` determines its financial statement; `parentLedgerId` determines its presentation group. Ledger names and numeric codes are labels, not classification logic.

| COA account type | Statement | Normal balance | Report calculation |
|---|---|---|---|
| ASSET | Balance Sheet | Debit | Debit postings less credit postings |
| LIABILITY | Balance Sheet | Credit | Credit postings less debit postings |
| EQUITY | Balance Sheet | Credit | Credit postings less debit postings |
| INCOME | P&L / Income & Expenditure | Credit | Period credits less period debits |
| EXPENSE | P&L / Income & Expenditure | Debit | Period debits less period credits |

Normalize case and known legacy aliases only. An unknown account type must be flagged as a report integrity error; never silently classify it as income, expense, asset or equity.

## 2. Posting and COA rules

- Journal lines must reference an existing, active, postable leaf ledger.
- Parent/group ledgers are headings and roll-up nodes, never posting targets.
- Every posted voucher has at least two lines, non-negative amounts, one positive side per line, and equal non-zero debit and credit totals.
- Amounts are integer paise. Use checked arithmetic; do not use floating point for accounting totals.
- A bank-to-bank/wallet transfer debits the destination asset and credits the source asset. It is neither income nor expense.
- A credit-card purchase debits the relevant expense/asset and credits the card liability. Paying the card debits the card liability and credits the bank; it does not create a second expense.
- Loan receipt debits bank and credits loan liability. EMI debits loan principal liability and loan-interest expense separately, and credits bank.
- Refunds/chargebacks reverse or reduce the original income/expense category; do not create a new unrelated income category.
- Never rewrite a posted voucher to repair a report. Correct it with a linked reversal and replacement, retaining the original audit history.

## 3. Date basis and report formulas

All date filters use journal `postingDate` in epoch milliseconds and are inclusive after conversion to start/end of the selected local day.

### Profit & Loss

For the selected period only:

- Income = sum(credit - debit) for INCOME ledgers.
- Expenses = sum(debit - credit) for EXPENSE ledgers.
- Net result = Income - Expenses.

A positive result is surplus/profit; a negative result is deficit/loss. Opening capital, loan proceeds, transfers, asset purchases and liability repayments are not P&L income/expenses unless an actual income/expense ledger is involved.

### Income & Expenditure

This is the household-friendly presentation of the same period income and expense balances as P&L. It must use the same ledger IDs and formulas, not a second calculation engine. Display income, expenditure and surplus/deficit with simpler labels. Allow drill-down to the same source vouchers.

### Balance Sheet

As at the selected closing date, use all posted entries from inception through that date (not only the selected P&L period):

- Assets = sum(debit - credit) for ASSET ledgers.
- Liabilities = sum(credit - debit) for LIABILITY ledgers.
- Equity = sum(credit - debit) for EQUITY ledgers.
- Accumulated surplus/(deficit) = cumulative income less cumulative expenses through the closing date.
- Liabilities and equity = liabilities + equity + accumulated surplus/(deficit).
- Balance check = Assets equals Liabilities and Equity.
- Preserve signed ASSET balances within Assets: a credit/overdrawn asset remains a negative asset and is not silently moved into liabilities. Do not apply absolute value to statement balances.
- Continue applying the liability ledger's explicit normal-balance rule: a debit-balance credit-normal liability (such as a recoverable advance) may be presented as an asset; debit-normal contra-liabilities reduce liabilities.

The Balance Sheet must carry prior-period results forward even when the P&L screen is filtered to the current month or financial year. Opening balance equity remains equity; do not count it as income.

### Trial Balance

Use cumulative posted balances through the closing date. For each ledger, calculate net debit or net credit and show it on one side only. Total closing debits must equal total closing credits. Show an explicit out-of-balance/integrity warning if they do not.

## 4. COA hierarchy and report grouping

Build a ledger-to-group index from `parentLedgerId`. Calculate report amounts at leaf-ledger level first, then roll them upward through all ancestors for display. A parent group total is the sum of its descendant postable ledgers; never add both a group total and its children into the statement grand total.

The root groups map to statement sections by account type: Assets, Liabilities, Equity, Income and Expenses. Custom child ledgers inherit their statement section from their immutable account type. Existing codes and IDs remain stable. Re-parenting or changing account type for a ledger with history must be blocked or handled through an explicit migration with audit.

## 5. Drill-down contract

Every report row/total must carry its contributing leaf ledger IDs, statement type and date basis. A click opens vouchers/journal entries filtered by those exact ledger IDs and dates. Display the full voucher with all debit and credit lines, including counter-ledgers. Group rows drill down to all descendant leaf ledgers.

- P&L / Income & Expenditure: period entries only.
- Balance Sheet / Trial Balance: cumulative entries through the as-at date.
- Day Book: selected period entries.
- Report export and on-screen values must use the same calculator output.

## 6. Validation before release

- Test salary, bonus, interest received, refunds, household expense, asset purchase, bank transfer, credit-card purchase/payment, loan receipt and EMI split.
- Test opening balances, prior-period surplus/deficit, current-period P&L, and a Balance Sheet filtered to a later date.
- Test custom COA leaf ledgers and nested group roll-ups.
- Test unknown account type, inactive ledger, parent-ledger posting, orphan journal line, unbalanced voucher, duplicate IDs and arithmetic overflow.
- Confirm report drill-down totals reconcile to the displayed report amount.
- Confirm existing local database, ledger IDs/codes, posted vouchers and backup/restore survive upgrade.

## 7. Existing implementation status

The current `FinancialReportCalculator` already uses COA `accountType` to calculate period P&L and cumulative Trial Balance/Balance Sheet, and it carries cumulative income less expenses into Balance Sheet accumulated profit. The repository's COA and drill-down specifications also define the intended ledger linkage. This document formalises those rules and the remaining acceptance requirements; it does not claim that every UI group roll-up or integrity warning is already implemented.
