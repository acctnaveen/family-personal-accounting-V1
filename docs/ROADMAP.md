# Implementation Roadmap

Status snapshot: 29 November 2026. The Android project to build is `android-app/` at the repository root.

## Phase 1 — Project foundation
**Status: Complete**
- Kotlin, Jetpack Compose, Material 3 and Room project.
- Main activity, application startup and bottom navigation with icons.
- Light/dark theme preference saved locally.
- GitHub Actions debug build and unit-test pipeline.

## Phase 2 — Accounting foundation and chart of accounts
**Status: Implemented; accounting acceptance tests pending**
- Five core account types: assets, liabilities, equity, income and expenses.
- Idempotent starter chart of accounts for Indian personal finance, including bank, cash, UPI, deposits, investments, property, vehicles, loans, salary and household expense categories.
- Parent ledger grouping and group-ledger posting protection.
- Receipt, payment, contra and journal vouchers.
- Double-entry validation and atomic voucher posting.
- Voucher history and account statements.
- Pending: broader real-life accounting scenarios, reversals, period locking and account hierarchy edge-case tests.

## Phase 3 — Dashboard and financial reports
**Status: Implemented; accuracy and device review pending**
- Dashboard shows monthly income, expenses, surplus, assets, liabilities and net worth from posted journal data.
- Indian financial-year and custom date filters.
- Trial balance, ledger/day-book style reports, profit/loss, balance sheet and cash flow.
- PDF/Excel export services and report export actions.
- Pending: verify all report totals against hand-calculated sample books, including opening balances, refunds and transfers.

## Phase 4 — Bank and SMS import / reconciliation
**Status: Partially implemented**
- Bank SMS parsing, duplicate fingerprints and saved review drafts.
- Inbox import, SMS receiver and user-controlled import settings.
- Review screen with original SMS, ledger selection and explicit approve/post or ignore.
- CSV bank-statement import and duplicate checks.
- Bank balance reconciliation.
- Transaction-level match suggestions using amount, direction, date and description.
- User confirmation required; atomic one-to-one matching prevents reusing a journal entry.
- Pending: real-device CSV variations, ambiguous matches, statement import assignment UX and full bank-specific SMS testing.

## Phase 5 — Backup and restore
**Status: Implemented; CI verified, real-device restore test pending**
- JSON backup/restore uses Android document picker and atomic Room transactions.
- Database version 6; includes ledgers, vouchers, journal entries/lines, SMS drafts, bank statement rows, bank-account metadata, personal assets and budgets.
- Backup format accepts database versions 1–6 with compatibility checks.
- Pending: verify export/restore on a real device with populated data and compare counts, balances and asset/budget records.

## Phase 6 — Family accounting
**Status: Not started**
- Family profile and member records.
- Individual account ownership and member-wise balances.
- Shared household expenses, allocation and member-wise settlement.

## Phase 7 — Personal finance planning
**Status: Partially implemented**
- Personal asset register with purchase cost, estimated current value, notes and optional ledger link.
- Category budgets, date periods, spending calculation and configurable alert percentage.
- Pending: recurring income/expenses, subscriptions, reminders, loans, EMI schedules, credit-card statements/payments, investment performance and asset depreciation.

## Phase 8 — Security and audit
**Status: Partially implemented**
- Local light/dark appearance preference.
- Automatic Android cloud backup disabled for financial data.
- Pending: PIN/biometric app lock, encrypted backup/database, audit history, safe correction/reversal, and data privacy review.

## Phase 9 — Release and quality
**Status: Partially complete**
- Latest verified CI debug build and unit tests pass for the completed accounting, backup, asset, budget and matching changes.
- Release signing configuration and APK/AAB workflow are committed.
- Pending: add the missing `ANDROID_KEY_PASSWORD` GitHub Actions secret; then verify signed APK/AAB output.
- Pending: real-device install, migration, backup/restore, SMS, bank matching and accounting acceptance tests.
- Do not uninstall an existing app until its data has been backed up and restore verified.

## Phase 10 — Optional cloud sync
**Status: Future**
- Only after local accounting and backup are stable.
- Evaluate authentication, conflict handling, encrypted sync and PostgreSQL backend.
- Core accounting must continue working fully offline.

## Scope guard
Keep this product for personal and family accounting. Do not introduce sales, purchases, inventory, GST/e-invoicing/e-way bills, suppliers/customers, payroll or business operations.
