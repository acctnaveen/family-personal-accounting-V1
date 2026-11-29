# Database Design

## Implemented Room tables (database version 4)
- `ledgers` — chart of accounts and account hierarchy
- `vouchers` — receipt, payment, contra and journal voucher headers
- `journal_entries` — posted accounting entries
- `journal_lines` — debit/credit lines in paise
- `draft_transactions` — SMS/imported transactions awaiting review
- `bank_statement_transactions` — imported statement rows and match status
- `bank_accounts` — bank name, last four digits, linked ledger and balance metadata

## Planned tables / entities
- Family profile and family members
- Budgets and budget periods
- Recurring transactions and reminders
- Loans, EMI schedules and repayment history
- Credit-card accounts, statements and payments
- Assets and investments
- Audit events for edits, reversals and approvals

## Data integrity rules
- Use stable IDs and explicit relations.
- Never store full bank account numbers; retain only the last four digits where needed.
- Store monetary amounts as integer paise.
- A posted journal entry must balance (debit equals credit).
- Use Room transactions for posting, import batches and backup restore.
- Backup/restore must include every implemented Room table.
- Keep imported source rows/drafts separate from posted accounting entries.
