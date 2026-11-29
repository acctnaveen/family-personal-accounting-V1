# Product Requirements — Family & Personal Accounting

## Product goal
Build an offline-first Android application for Indian personal and household accounting. It should help one person or a family understand where money comes from, where it goes, what each bank/cash/wallet account contains, and what is owed or invested.

## Explicit scope exclusions
This is not business accounting software. Do not add:
- Sales or purchase vouchers / invoicing
- Inventory, stock, or warehouse management
- GST, e-invoicing, or e-way bills
- Suppliers, customers, or trade receivables/payables
- Payroll or business operations

## Core accounting rule
Use double-entry accounting for posted transactions. Total debit must equal total credit for every journal entry. Store money as integer paise; display INR.

## Required modules
1. Personal and family profiles, family members, individual and shared expenses.
2. Accounts and ledgers: bank, cash, UPI, wallet, credit card, loans, assets and investments.
3. Income, expenses, transfers, refunds, loan receipts/repayments and investment movements.
4. Receipt, payment, contra and journal vouchers, with validation and transaction history.
5. Budgets, recurring transactions, subscriptions, EMI schedules and reminders.
6. Import from bank SMS and statements (CSV/Excel), with duplicate detection and a review queue. Never auto-post an unreviewed SMS or statement row.
7. Bank reconciliation with transaction-level matching, manual review and safe adjustment workflows.
8. Reports: income/expense summary, cash book, bank book, ledger, day book, trial balance, balance sheet and cash flow.
9. PDF/Excel/CSV exports and complete JSON backup/restore.
10. App lock, biometric/PIN protection, secure local data handling and an audit trail for corrections.

## Non-functional requirements
- Offline-first; normal accounting must work without internet.
- No silent data loss. Backup/restore must preserve every Room table.
- Keep original imported SMS/statement source data for traceability.
- Posting and restore operations must be atomic.
- Never create a journal entry unless it is balanced and references valid active ledgers.
- Cloud sync is optional future work, not a dependency for core use.
