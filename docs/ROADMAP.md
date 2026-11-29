# Implementation Roadmap

Status snapshot: 29 November 2026. The Android project to build is `android-app/` at the repository root. The obsolete nested project copy has been removed.

## Phase 1 — Project foundation
**Status: Complete**
- Kotlin, Jetpack Compose, Material 3 and Room project.
- Main activity, application startup and bottom navigation.
- GitHub Actions debug build and unit-test pipeline.

## Phase 2 — Accounting foundation
**Status: Implemented; deeper verification pending**
- Ledger creation, account types and opening balances.
- Receipt, payment, contra and journal voucher types.
- Double-entry validation and atomic voucher posting.
- Voucher history and transaction screens.
- Continue strengthening edit/reversal controls and accounting edge-case tests.

## Phase 3 — Dashboard and financial reports
**Status: Implemented; accuracy and device review pending**
- Dashboard and financial-year filtering.
- Trial balance, ledger/day-book style reports, profit/loss, balance sheet and cash flow.
- PDF/Excel export services and report export actions.
- Validate every report against hand-calculated sample books before production use.

## Phase 4 — Bank and SMS import
**Status: Partially implemented**
- Bank SMS parsing, duplicate fingerprints and saved review drafts.
- Inbox import, SMS receiver and user-controlled import settings.
- Review screen with original SMS, ledger selection and explicit approve/post or ignore.
- CSV bank-statement import and duplicate checks.
- Current bank reconciliation compares balances only.
- Pending: transaction-level statement-to-voucher matching, ambiguous-match review, stronger import tests and real-device SMS permission/receiver testing.

## Phase 5 — Backup and restore
**Status: Implemented; CI verified, real-device restore test pending**
- JSON backup/restore uses Android document picker and atomic Room transactions.
- Includes ledgers, vouchers, journal entries/lines, SMS drafts, bank statement rows and bank-account metadata/balances.
- Database version 4 backup compatibility; older version 1–3 backups remain supported.
- Pending: verify export/restore on a real device with populated data and confirm counts/balances match.

## Phase 6 — Family accounting
**Status: Not started**
- Family profile and members.
- Individual account ownership and individual balances.
- Shared household expenses and member-wise settlement.

## Phase 7 — Personal finance planning
**Status: Not started**
- Budgets and category-wise limits.
- Recurring income/expenses, subscriptions and reminders.
- Loans, EMI schedules, repayments and credit-card tracking.
- Assets and investment tracking.

## Phase 8 — Security and audit
**Status: Pending**
- PIN/biometric app lock.
- Secure local data and backup handling.
- Audit history and safe correction/reversal of posted entries.
- Review Android backup policy and SMS data privacy.

## Phase 9 — Release and quality
**Status: Partially complete**
- Debug APK and unit tests pass in GitHub Actions.
- Release signing configuration and APK/AAB workflow are committed.
- Pending: add the missing `ANDROID_KEY_PASSWORD` GitHub Actions secret; then verify signed APK/AAB output.
- Pending: real-device install, migration, backup/restore, SMS and accounting acceptance tests.
- Do not uninstall an existing app until its data has been backed up and restore verified.

## Phase 10 — Optional cloud sync
**Status: Future**
- Only after local accounting and backup are stable.
- Evaluate authentication, conflict handling, encrypted sync and PostgreSQL backend.
- Core accounting must continue working fully offline.

## Scope guard
Keep this product for personal and family accounting. Do not introduce sales, purchases, inventory, GST/e-invoicing/e-way bills, suppliers/customers, payroll or business operations.
