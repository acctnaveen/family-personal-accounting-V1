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

## Planned tables / entities
- Individual ledger ownership and family settlement records
- Recurring transaction templates and execution history
- Recurring loan/EMI schedules, amortisation allocation and repayment history (the basic loan register is implemented; schedule matching and principal/interest split workflow remain planned)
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
- Store SMS event classification and confirmed purpose on the draft; person-to-person UPI must not be presumed to be a loan.
- Personal loan register outstanding changes only on confirmed principal-only repayment/recovery posting when the corresponding ledger and party are linked.
- Room migrations 8→9 and 9→10 are forward-only; never enable destructive migration.
- Family allocations must refer to an existing voucher and family member; their total must equal the expense amount being allocated.
- Asset-register values are informational; post asset purchases/opening values through accounting vouchers to affect the balance sheet.
- Budget actuals are calculated from posted journal lines for the selected category and budget date range.
