# Database Design

## Implemented Room tables (database version 6)
1. `ledgers` — chart of accounts, account type and parent hierarchy
2. `vouchers` — receipt, payment, contra and journal voucher headers
3. `journal_entries` — posted accounting entries
4. `journal_lines` — debit/credit lines in paise
5. `draft_transactions` — SMS/imported transactions awaiting review
6. `bank_statement_transactions` — imported statement rows and match status
7. `bank_accounts` — bank name, last four digits, linked ledger and balance metadata
8. `assets` — personal asset register, purchase cost, current estimate and optional ledger link
9. `budgets` — category spending limits and date ranges

## Planned tables / entities
- Family profile and family members
- Expense allocations and member-wise settlements
- Recurring transactions and reminders
- Loans, EMI schedules and repayment history
- Credit-card accounts, statements and payments
- Investment holdings and performance history
- Audit events for edits, reversals and approvals

## Data integrity rules
- Use stable IDs and explicit relations.
- Never store full bank account numbers; retain only the last four digits where needed.
- Store monetary amounts as integer paise.
- A posted journal entry must balance (debit equals credit).
- Group ledgers cannot be selected for normal posting.
- Use Room transactions for posting, import batches and backup restore.
- Backup/restore must include every implemented Room table.
- Keep imported source rows/drafts separate from posted accounting entries.
- Asset-register values are informational; post asset purchases/opening values through accounting vouchers to affect the balance sheet.
- Budget actuals are calculated from posted journal lines for the selected category and budget date range.
