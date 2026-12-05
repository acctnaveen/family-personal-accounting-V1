# Implementation Roadmap

Status snapshot: 5 December 2026. The Android project to build is `android-app/` at the repository root. Main uses Room v16 after PR #80 added optional credit-card minimum-due tracking. The authoritative item-by-item checklist is `docs/MASTER_IMPLEMENTATION_TRACKER.md`; this roadmap is a high-level orientation only.

## Phase 1 — Project foundation
**Status: Build foundation complete; end-to-end device acceptance remains open**
- Kotlin, Jetpack Compose, Material 3 and Room project.
- Main activity, branded top app bar, bottom navigation with icons and dashboard quick-add action.
- Light/dark theme preference saved locally with consistent Material 3 colours and typography.
- GitHub Actions debug build and unit-test pipeline.

## Phase 2 — Accounting foundation and chart of accounts
**Status: Implemented; accounting acceptance tests pending**
- Five core account types: assets, liabilities, equity, income and expenses.
- Idempotent starter chart of accounts for Indian personal finance, including bank, cash, UPI, deposits, investments, property, vehicles, loans, salary and household expense categories.
- Multi-level parent-ledger grouping for current assets, investments, property, current liabilities, long-term loans, income streams and expense categories.
- Ledger editor supports selecting valid parent groups, shows hierarchy, search and account-type filters, and protects groups with children from account-type changes.
- Receipt, payment, contra and journal vouchers.
- Double-entry validation and atomic voucher posting.
- Voucher history and account statements.
- Pending: broader real-life accounting scenarios, reversals, period locking and account hierarchy edge-case tests.

## Phase 3 — Dashboard and financial reports
**Status: Implemented; accuracy and device review pending**
- Dashboard shows monthly income, expenses, surplus, booked assets, liabilities, net worth and recent posted activity.
- Dashboard refreshes when reopened; reports, budgets, voucher history and account selectors also refresh on navigation.
- Asset-register value is shown separately so unposted register estimates are not double-counted in net worth.
- Indian financial-year and custom date filters.
- Trial balance, ledger/day-book style reports, profit/loss, balance sheet and cash flow.
- PDF/Excel export services and report export actions.
- Pending: verify all report totals against hand-calculated sample books, including opening balances, refunds and transfers.

## Phase 4 — Bank and SMS import / reconciliation
**Status: Partially implemented**
- Bank SMS parsing, context-aware transaction amount extraction, duplicate fingerprints and saved review drafts.
- Inbox import, SMS receiver and user-controlled import settings; incoming SMS is now queued through WorkManager for durable background processing.
- Review screen with original SMS, ledger selection and explicit approve/post or ignore.
- Credit-card purchase SMS avoids creating a false bank-account mapping from the card's last four digits.
- Dedicated card purchase posting debits the selected expense and credits the selected card liability; it does not reduce bank balance.
- CSV bank-statement import and duplicate checks.
- Bank balance reconciliation.
- Transaction-level match suggestions using amount, direction, date and description.
- Matching suggestions are exposed per linked bank account from the Banking tab.
- User confirmation required; atomic one-to-one matching prevents reusing a journal entry.
- Pending: real-device CSV variations, ambiguous matches, statement import assignment UX, broader bank-specific SMS corpus testing, and validation of bank-balance gap suggestions against real statements.
- Pending: refund/reversal matching and posting workflow; these remain non-postable until linked to original vouchers.

## Phase 5 — Backup and restore
**Status: Implemented; CI verified, real-device restore test pending**
- JSON backup/restore uses Android document picker and atomic Room transactions.
- Backup/restore includes all implemented Room tables, including financial years, financial schedules, personal loan records and SMS classification fields; the backup file format remains version 1 with backwards-compatible defaults.
- PR #80 extends backups for Room v16 with optional credit-card minimum-due amounts while retaining compatibility with older backups.
- Older backup compatibility remains supported by the codec; verify populated real-device round-trips before release.
- Pending: verify export/restore on a real device with populated data and compare counts, balances and asset/budget records.

## Phase 6 — Family accounting
**Status: Partially implemented**
- Family member creation, editing, archive/restore and household-member classification.
- Allocate a posted expense voucher across family members; total allocations must exactly equal the voucher's expense debit.
- Allocation replacement is atomic and does not duplicate or alter accounting entries.
- Family members and expense allocations are included in version 7 backups.
- Pending: individual ledger ownership, member-wise income/assets/liabilities, family settlement and member-level reports.

## Phase 7 — Personal finance planning
**Status: Partially implemented**
- Personal asset register with purchase cost, estimated current value, notes and optional ledger link.
- Asset register shows total cost basis and estimated valuation gain/loss separately from booked accounting profit.
- Category budgets, date periods, spending calculation and configurable alert percentage.
- Quick entry supports credit-card purchases and bill payments through liability ledgers.
- Loan EMI calculator estimates monthly instalments, total interest and a month-by-month principal/interest amortisation schedule.
- Credit-card liability balances are summarised from posted journal lines in the Loans tab.
- SMS review has a dedicated EMI split workflow: user enters lender-confirmed principal, interest and charges; total must equal the SMS debit; posting updates the linked TAKEN loan register by principal only.
- Credit-card purchase SMS can post Dr Expense / Cr Card Liability; card settlement remains a separate liability reduction.
- Recurring income/expense, EMI and credit-card due-date schedules are implemented as reminders only; they never post vouchers automatically. PR #80 adds statement-cycle day and optional minimum due to card schedules.
- Pending: statement-by-statement credit-card payment allocation/reconciliation, investment performance and asset depreciation/disposal.

## Phase 8 — Security and audit
**Status: Partially implemented**
- Automatic Android cloud backup disabled for financial data.
- SMS import remains opt-in and requires disclosure consent; receiver now schedules durable WorkManager processing.
- PIN/biometric app lock is implemented; it is access control, not live Room database encryption. Encrypted backup is not equivalent to encrypted live database encryption.\n- Pending: expanded audit history, refund/reversal linking and data privacy review.

## Phase 9 — Release and quality
**Status: Partially complete**
- CI now runs unit tests, Android manifest/resource validation, debug APK build, Room schema snapshot upload and (when signing is configured) signed release APK/AAB verification. Use the latest successful run on `main` and its artifacts for installation; a successful pull-request build alone is not a production Play Store acceptance.
- Pending: expand version-specific Room migration fixtures and add Compose navigation/UI regression tests; current CI includes Room migration tests and Android compilation, not full device UI behaviour.
- Pending: complete Google Play SMS-based money-management permission declaration and policy review before production publication.
- Pending: real-device install, migration, backup/restore, SMS, bank matching and accounting acceptance tests.
- Do not uninstall an existing app until its data has been backed up and restore verified.

## Phase 10 — Optional cloud sync
**Status: Future**
- Only after local accounting and backup are stable.
- Evaluate authentication, conflict handling, encrypted sync and PostgreSQL backend.
- Core accounting must continue working fully offline.

## Scope guard
Keep this product for personal and family accounting. Do not introduce sales, purchases, inventory, GST/e-invoicing/e-way bills, suppliers/customers, payroll or business operations.
