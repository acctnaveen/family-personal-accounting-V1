# Database Design

## Implemented Room tables (database version 10)
1. \`ledgers\` — hierarchical chart of accounts, account type and parent group
2. \`vouchers\` — receipt, payment, contra and journal voucher headers
3. \`journal_entries\` — posted accounting entries
4. \`journal_lines\` — debit/credit lines in paise
5. \`draft_transactions\` — SMS/imported transactions awaiting review
6. \`bank_statement_transactions\` — imported statement rows and match status
7. \`bank_accounts\` — bank name, last four digits, linked ledger and balance metadata
8. \`assets\` — personal asset register, purchase cost, current estimate and optional ledger link
9. \`budgets\` — category spending limits and date ranges
10. \`family_members\` — family member profile, relationship and active/household flags
11. \`expense_allocations\` — posted expense voucher split by family member
12. \`merchant_category_rules\` — user-approved personal merchant-to-category suggestions
13. \`financial_schedules\` — recurring personal finance templates and reminders (not auto-posted vouchers)

\`ledgers\` also stores \`accountSubType\` and \`normalBalance\`, introduced by the non-destructive migration 9→10.

## Planned tables / entities
- Individual ledger ownership and family settlement records
- Recurring transaction templates and execution history
- Loans, EMI schedules and repayment history
- Credit-card statement cycles, due dates and payment tracking
- Investment holdings and performance history
- Audit events for edits, reversals and approvals

## Data integrity rules
- Use stable IDs and explicit relations.
- Never store full bank account numbers; retain only the last four digits where needed.
- Store monetary amounts as integer paise.
- A posted journal entry must balance (debit equals credit).
- Group ledgers cannot be selected for normal posting.
- Use Room transactions for posting, import batches, family allocation replacement and backup restore.
- Backup/restore must include every implemented Room table.
- Keep imported source rows/drafts separate from posted accounting entries.
- Family allocations must refer to an existing voucher and family member; their total must equal the expense amount being allocated.
- Asset-register values are informational; post asset purchases/opening values through accounting vouchers to affect the balance sheet.
- Budget actuals are calculated from posted journal lines for the selected category and budget date range.


## Version 9 — financial schedules

The `financial_schedules` table stores recurring income/expense templates, loan EMI reminders and credit-card due-date reminders. It uses stable schedule IDs, paise amounts and epoch-millisecond due dates. It is added by the non-destructive Room migration 8→9 and included in JSON backup/restore. Schedules are not accounting vouchers and never post automatically.
