# Family & Personal Accounting V4 — Complete Implementation Programme

## Product boundary

V4 is an offline-first Indian personal and family accounting application. It is not a business accounting product. Do not add sales, purchases, inventory, GST, business receivables/payables, or business taxation modules.

## Branch and preservation strategy

- V4 development branch: `feature/family-accounting-v4-complete`.
- Starting point: V3 commit `3d0639701242ecbc087976209bfef530bae3b018`.
- Do not modify `main`, merge V3 PR #11, or rewrite existing history as part of V4 development.
- Preserve all existing ledger IDs/codes, voucher IDs, journal entry/line IDs, SMS drafts, statement imports, family records, loan records, asset records and backup data.
- No destructive Room migration, database reset, or uninstall-based upgrade.
- Any schema change must include a forward migration and migration test using populated historical databases.
- Existing accounting balances must continue to be derived from posted journal lines; no independent editable balance cache.

## V4 workstreams and acceptance criteria

### 1. Accounting integrity and opening balances — release blocker

- Add an Opening Balance Register showing voucher number, date, narration, ledger lines, debit/credit totals and status.
- Add edit/correct flow for an already-posted opening balance.
- Show a before/after preview with old debit/credit, new debit/credit and net changes.
- Require explicit confirmation and correction reason.
- Preserve original voucher; atomically post reversal plus corrected replacement.
- Block repeated correction, reversal-of-reversal, inactive/group ledgers and unbalanced lines.
- Keep initial opening balance single-entry guard; correction workflow is the only replacement route.
- Validate opening date and financial-year boundaries.
- Add unit and database integration tests for initial posting, duplicate prevention, invalid ledgers, correction, rollback and report impact.

Current V4 code foundation: `OpeningBalanceCorrectionService` provides a preview and delegates a confirmed correction to the atomic reversal/replacement service. The app UI/register wiring and end-to-end tests remain to be completed. The preview and correction must be treated as separate screens/actions; never imply that a preview alone saves the correction.

### 2. Voucher engine, audit trail and period controls — release blocker

- Use one posting/correction/reversal engine for all voucher entry points.
- Enforce unique voucher numbers and ledger codes in SQLite after a duplicate audit; never silently renumber historical ledgers.
- Persist explicit original/reversal/replacement relationships in a future schema migration (narration text alone is not a permanent relationship).
- Add correction reason, timestamp and source metadata.
- Add optional financial-period lock with confirmation and controlled administrator unlock.
- Validate every journal line against active postable ledgers.
- Keep all posting/correction/reversal writes inside Room transactions.
- Add idempotency keys for imported financial events to prevent repeated posting.

### 3. Chart of Accounts and ledger experience

- Expand/collapse multi-level account groups.
- Show group totals, child ledgers, ledger code, account type, normal balance and postable/non-postable status.
- Search, filter and sort by code/name/type.
- Create a ledger inline from voucher entry with account-type-aware defaults.
- Never allow posting to group ledgers.
- Preserve existing ledger IDs and codes on rename/move.
- Enforce unique codes only after a migration preflight reports existing duplicates and a safe resolution is agreed.

### 4. Unified financial-event intelligence

All input sources must resolve to one canonical financial event before voucher creation:
- Bank SMS and UPI messages.
- CSV/Excel bank statements.
- Manual entries and recurring schedule confirmations.
- Credit-card statements and loan/EMI notifications.

Each event should retain source, source fingerprint, bank/account, amount, direction, transaction date, reference, counterparty, confidence, matching candidates and user decision.

Rules:
- Never auto-post ambiguous or low-confidence events.
- Never treat upcoming EMI, due reminders, failed mandates, balance alerts or promotional messages as completed transactions.
- Never infer transaction purpose solely from a UPI counterparty.
- Match same-account duplicates and SMS/statement representations without duplicating vouchers.
- Own-account transfers create one contra voucher, not income/expense.
- Provide explainable match suggestions and a review queue with bulk actions only for homogeneous, high-confidence entries.
- Keep raw imported source text for traceability, subject to privacy controls and retention settings.

### 5. Intelligent accounting assistant

- Learn merchant/category preferences only from user-approved or corrected postings.
- Suggest ledger, voucher type, family member and narration with confidence and reason.
- Detect duplicate, unusual, out-of-pattern and unusually large transactions.
- Explain book-versus-bank differences using unmatched statement rows, pending drafts, timing differences and missing entries.
- Allow user correction of learned rules and a complete disable/reset option.
- Suggestions never silently post vouchers.

### 6. Recurring transactions and reminders

- Support salary, rent, utilities, subscriptions, school fees, insurance and EMI schedules.
- Store frequency, start/end date, expected amount or range, pay-from account, category and reminder lead time.
- Generate reminders and draft suggestions only.
- A reminder is not a completed transaction; posting requires confirmation or a matched bank event.
- Handle skipped, delayed, variable-amount and cancelled occurrences.
- Avoid creating duplicate reminders or vouchers after app restart/import.

### 7. Family-wise accounting and settlements

- Support individual, shared and household expenses.
- Validate that member allocations equal the allocated voucher amount.
- Show paid-by, consumed-by, share, amount owed and amount receivable.
- Provide member-wise income/expense and settlement history.
- Record settlement as a real transfer/receipt/payment with linked member allocation; never merely erase a balance.
- Support inactive members without deleting their historical allocations.
- Add tests for split rounding, partial settlement, refunds and member deactivation.

### 8. Personal financial planning

- Monthly income, expense, savings and cash-flow trends.
- Budget vs actual with user-configurable alerts.
- Loan outstanding, principal repaid, interest paid and next due date.
- Credit-card outstanding, statement cycle, due date, payment and refund matching.
- Asset register with cost, current estimated value and valuation date.
- Liability register and net-worth history.
- Clearly distinguish actual ledger balances from estimates, budgets and projections.
- Do not present investment recommendations or guaranteed future projections.

### 9. Reports and reconciliation

- Trial Balance, Balance Sheet, P&L, Cash Flow, Cash Book, Bank Book, Ledger Statement, Day Book, budget and family reports.
- Every figure drills down to exact voucher and journal lines.
- Trial Balance debit equals credit.
- Balance Sheet assets equal liabilities plus equity.
- Transfers do not inflate income/expense.
- Loan principal does not become an expense; interest does.
- Credit-card bill payment does not create a second expense.
- Refunds link to and reduce the original expense where appropriate.
- Report filters, opening/closing balances and financial-year cut-off must be consistent.
- Add hand-calculated fixture books and compare every report output against expected results.

### 10. Data protection, backup and migrations — release blocker

- Check in Room schema snapshots for every supported version.
- Test all migration paths from supported historical schema versions using populated fixtures.
- Verify all primary keys, voucher history, balances, imported source records and family/loan/asset records after upgrade.
- Backup must include every required table, schema/version metadata and integrity checksum.
- Restore must validate and preview before replacing data; perform atomically and retain a recovery backup.
- Add encrypted backup export/import and clear password recovery warning.
- Add optional PIN/biometric app lock and protect sensitive app content.
- Never log raw SMS, account numbers, backup secrets or sensitive transaction text.

### 11. User experience

- Simple dashboard: total bank/cash, credit-card outstanding, loans, monthly income/expense, savings and net worth.
- Quick Add for income, expense, transfer, loan, credit-card payment and asset.
- Keep voucher entry understandable: original SMS/source visible, suggested purpose, ledger, amount, date and narration.
- Clear Draft / Needs Review / Posted / Matched / Reversed states.
- Search across vouchers, ledgers, merchants and family members.
- Friendly empty states, inline validation, undo for safe draft actions and confirmation for irreversible actions.
- Consistent accessible light/dark theme, loading/error states and responsive layouts.
- PDF/CSV export and shareable report summaries.

### 12. Release and Play Store readiness — release blocker

- JVM tests, Room DAO/integration tests, migration tests and Compose UI tests.
- Physical-device tests for SMS import, permissions, background work, battery restrictions, statement import and restore.
- Upgrade test over a populated copy of the existing V3 database.
- Signed APK and AAB from the exact final commit; verify signatures and version codes.
- Internal Play testing track before production.
- Public privacy policy, Data Safety form and SMS permission declaration/approval if SMS permissions remain.
- If SMS permission use is not approved, remove restricted permissions/receiver before publication and retain manual entry plus statement import.
- Keep signing keystore and recovery copy secure; never commit secrets.

## Delivery gates

1. V4 foundation and code review.
2. Accounting correctness and opening-balance correction tests.
3. Database migration and backup/restore tests.
4. Unified event matching and financial automation tests.
5. Family and recurring workflows.
6. Reports, dashboard and accessibility review.
7. Security, privacy and Play Console review.
8. Populated-database upgrade and physical-device acceptance.
9. Signed APK/AAB from final reviewed commit.

No workstream is considered complete merely because the project compiles. Each must have tests and observable UI behaviour. Do not merge to main or publish while a release blocker remains open.

## Current implementation note

The initial V4 branch includes a dedicated opening-balance correction service foundation and this implementation programme. Remaining workstreams are planned requirements, not claims of implemented features. Maintain this status accurately as commits and tests are added.
