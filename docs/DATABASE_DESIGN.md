# Database Design

## Implemented Room tables (database version 19)

1. `ledgers` — hierarchical personal/family Chart of Accounts, account type, parent group, normal balance and subtype.
2. `vouchers` — receipt, payment, contra, journal, opening-balance, correction, reversal and financial-year voucher headers; optional normalized bank/UPI external reference with a unique index for cross-source idempotency.
3. `journal_entries` — posted accounting entries, financial-year assignment, posting order and correction/reversal links.
4. `journal_lines` — balanced debit/credit lines stored in integer paise.
5. `draft_transactions` — SMS/imported source transactions awaiting review, with event classification, purpose confirmation and duplicate links.
6. `bank_statement_transactions` — imported bank statement rows, duplicate status and journal-entry matching links.
7. `bank_accounts` — bank name, last four digits, linked ledger and reported/opening balance metadata.
8. `assets` — personal asset register, purchase cost, current estimate and optional ledger link.
9. `budgets` — category spending limits and date ranges.
10. `family_members` — family member profile, relationship and active/household flags.
11. `expense_allocations` — posted expense voucher split by family member.
12. `merchant_category_rules` — user-approved merchant-to-ledger categorisation rules.
13. `personal_loan_accounts` — personal loans given/taken, principal outstanding, due dates and linked ledger.
14. `financial_years` — Indian financial-year registry and opening/closing journal links.
15. `financial_schedules` — user-managed recurring income/expense reminders, EMI reminders and credit-card statement due reminders. Card schedules store statement day, due day, total statement amount and optional minimum due amount.

## Planned data models / capabilities

- Credit-card statement history by cycle, including statement period, statement reference, payment allocations to posted vouchers and per-statement outstanding reconciliation. Current schedules capture cycle/due reminders and the card liability ledger reports validated outstanding; they do not yet replace a statement-by-statement register.
- Asset acquisition/disposal/depreciation workflows linked to posted vouchers, with clear distinction between asset-register estimates and balance-sheet values.
- Investment holding lots and performance history, if required for personal investments.
- Detailed audit events for non-voucher edits and administrative actions; voucher corrections and reversals already preserve original posted accounting history.
- Family member settlement and inter-member receivable/payable workflows.

## Data integrity rules

- Use stable IDs and explicit relations.
- Normalize bank/UPI transaction references before posting; a nonblank reference of at least six characters can identify only one voucher. SMS, manual Quick Entry and bank-statement reconciliation use the same reference; statement rows are auto-linked only when reference, bank ledger, amount, direction and date window agree.
- Never store full bank account numbers; retain only the last four digits where needed.
- Store monetary amounts as integer paise; use checked arithmetic and explicit rounding.
- A posted journal entry must contain at least two valid lines, each with exactly one positive debit or credit, and total debits must equal total credits.
- Group and inactive ledgers cannot receive normal postings.
- Use one canonical transactional posting boundary for all posted voucher creation paths.
- Use Room transactions for posting, import batches, family allocation replacement, backup restore and consistent report snapshots.
- Backup/restore must include every implemented Room table and validate references and balanced journal entries before replacing live records.
- Keep imported source rows/drafts separate from posted accounting entries; ambiguous SMS is never auto-posted.
- Person-to-person UPI must not be presumed to be a loan; explicit purpose confirmation is required.
- Personal loan register outstanding changes only on confirmed principal-only repayment/recovery posting when the corresponding ledger and party are linked.
- Opening balances use balanced journals and the Opening Balance Equity ledger for the difference; corrections preserve the original voucher and create an auditable replacement.
- Reconciled bank statement rows retain their matched journal-entry link; unmatching removes only that link and never changes the posted voucher.
- Room migrations are forward-only; never enable destructive migration for user databases.
- Family allocations must refer to an existing voucher and family member; their total must equal the expense amount being allocated.
- Asset-register values are informational until represented by accounting vouchers; changing an estimated current value must not silently post income or alter the Balance Sheet.
- Budget actuals and all financial reports are calculated from validated posted journal lines for the selected category and date range.
- Credit-card balances are calculated from validated posted liability-ledger movements; scheduled statement due amounts are reminders and do not post payments automatically.

## Version 16 migration

- Migration 15→16 adds nullable `minimumDuePaise` to `financial_schedules`.
- Existing schedules and historical backups remain readable; old card schedules retain a null minimum due and may also have no recorded statement-cycle day.
- New credit-card schedules ask for a statement-cycle day (1–31) and can record a minimum due not greater than the total statement amount.
