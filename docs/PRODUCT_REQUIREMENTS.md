# Product Requirements — Family & Personal Accounting

## Product goal
Build a polished, offline-first Android application for Indian personal and household accounting. It should help one person or a family understand where money comes from, where it goes, what each bank/cash/wallet account contains, what is owned, and what is owed.

## Product scope
- Personal and family profiles, family members, individual and shared expenses.
- Hierarchical chart of accounts: assets, liabilities, equity, income and expenses.
- Bank, cash, UPI, wallet, credit card, loan, asset and investment ledgers.
- Income, expenses, transfers, refunds, loan receipts/repayments and investment movements.
- Receipt, payment, contra and journal vouchers, with validation and transaction history.
- Budgets, recurring transactions, subscriptions, EMI schedules and reminders.
- Bank SMS and CSV/Excel statement import, duplicate detection and a review queue.
- Transaction-level bank reconciliation with candidate matching and user confirmation.
- Reports: income/expense summary, cash book, bank book, ledger, day book, trial balance, balance sheet and cash flow.
- Personal asset register with purchase cost and estimated current value.
- PDF/Excel/CSV exports and complete JSON backup/restore.
- App lock, biometric/PIN protection, secure local data handling and audit trail for corrections.

## Current implementation snapshot
Implemented: offline Android foundation, grouped Indian personal chart of accounts, ledger creation/editing, income/expense/transfer quick entry, credit-card purchase and bill-payment entries, loan EMI planner, personal loan given/taken register and credit-card outstanding summary, dashboard with recent activity, reports, SMS and bank statement import foundations with purpose-aware SMS event classification, bank balance reconciliation, user-confirmed transaction match suggestions, asset register, category budgets, family member management and expense allocation, JSON backup/restore, and light/dark themes.

Still required: individual member ledger ownership and settlement, recurring transactions and automated reminder-to-debit matching, EMI principal/interest/charges allocation, credit-card statement cycles, due-date tracking and reminders, investment performance, app lock/encryption, richer audit/reversal workflow, merchant/person master learning, cross-source SMS/UPI/statement event matching, and full real-device acceptance testing.

## Core accounting rules
- Use double-entry accounting for posted transactions. Total debit must equal total credit for every journal entry.
- Store money as integer paise; display INR.
- No silent data loss. Backup/restore must preserve every Room table.
- Posting and restore operations must be atomic.
- Never create a journal entry unless it is balanced and references valid active ledgers.
- Never auto-post an unreviewed SMS or statement row.
- A person-to-person UPI debit/credit does not identify its purpose. Require user confirmation before posting an ambiguous transfer; do not assume loan, expense or income.
- Upcoming EMI reminders, failed payments, balance alerts and mandate messages are not completed transactions and must not create payment vouchers.
- Never infer EMI principal/interest/charges from the SMS total alone.
- Never auto-confirm a bank match; require explicit user confirmation.
- Cloud sync is optional future work, not a dependency for core use.

## Non-functional requirements
- Offline-first; normal accounting must work without internet.
- Preserve original imported SMS/statement source data for traceability.
- Provide readable light and dark themes with consistent spacing, accessible contrast and clear navigation.
- Keep financial data private and minimize collection of personal information.
