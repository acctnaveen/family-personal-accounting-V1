# Implementation Roadmap

Status snapshot: 1 December 2026. The Android project to build is `android-app/` at the repository root. Room database schema version: 10.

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
- V1.7 adds explicit ledger subtypes and normal debit/credit balances with a non-destructive Room migration 9→10.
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
- Bank SMS parsing, duplicate fingerprints and saved review drafts.
- Inbox import, SMS receiver and user-controlled import settings.
- Review screen with original SMS, ledger selection and explicit approve/post or ignore.
- CSV bank-statement import and duplicate checks.
- Bank balance reconciliation.
- Transaction-level match suggestions using amount, direction, date and description.
- Bank-statement matching suggestions are exposed per linked bank account from the Banking tab.
- SMS own-account transfer suggestions compare amount, opposite direction, account identity, date and available bank references; the user must confirm before one Contra voucher is created and linked to both SMS drafts.
- User confirmation required; atomic one-to-one matching prevents reusing a journal entry.
- Pending: real-device CSV variations, ambiguous statement/SMS matches, statement import assignment UX, full bank-specific SMS testing, and validation of bank-balance gap suggestions against real statements. Contra matching still needs automated posting/reversal regression tests and device acceptance.

## Phase 5 — Backup and restore
**Status: Implemented; CI verified, real-device restore test pending**
- JSON backup/restore uses Android document picker and atomic Room transactions.
- Version 8 backup/restore includes learned merchant auto-categorisation rules; older version 1–7 backup files remain readable.
- Room database schema version 10; includes ledgers (including account subtype and normal balance), vouchers, journal entries/lines, SMS drafts, bank statement rows, bank-account metadata, personal assets, budgets, family members, expense allocations, merchant auto-categorisation rules and financial schedules.
- Backup format accepts database versions 1–7 with compatibility checks.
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
- Pending: recurring income/expenses, subscriptions, reminders, persistent loan accounts and EMI payment schedules, credit-card statement cycles/due dates and automatic due-date reminders, investment performance and asset depreciation.

## Phase 8 — Security and audit
**Status: Partially implemented**
- Automatic Android cloud backup disabled for financial data.
- Pending: PIN/biometric app lock, encrypted backup/database, audit history, safe correction/reversal, and data privacy review.

## Phase 9 — Release and quality
**Status: Partially complete**
- Latest previously verified baseline CI run #582 passed unit tests, debug APK build, signed release APK build, Play Store AAB build, APK signature verification and AAB signature verification before the V1.7 commits. The V1.7 branch has not yet passed a new CI/build run.
- Merchant-rule backup round-trip, legacy version-7 compatibility and missing-ledger validation tests added after the previous release build; rerun CI after these changes.
- Release signing configuration and APK/AAB workflow are committed.
- Permanent release signing secrets are now configured and verified by CI; keep the upload keystore and recovery copy offline and private.
- Pending: add Compose navigation/UI regression tests and Room migration tests; current CI covers JVM unit tests and Android compilation, not full device UI behaviour.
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


## V1.2 financial automation work (in progress)

- SMS extraction confidence now weighs explicit amount, direction, reference, merchant, account suffix, bank, date and payment rail.
- SMS merchant grouping normalises punctuation and uses a strict fuzzy threshold only for long merchant names; bank, account suffix and direction must still match.
- Merchant category learning now requires at least two prior posted examples and at least 80% agreement; ambiguous patterns are not auto-suggested.
- Bank match suggestions rank same-day matches above date-tolerant matches; amount and direction remain hard matching gates.
- Generic asset/liability counterpart ledgers are left unclassified in cash-flow reporting unless a caller supplies an explicit classification, avoiding false operating classification.
- Added Room database migration 8→9 and persistent financial schedule records for recurring income/expenses, loan EMI reminders and credit-card due dates.
- Financial schedules are included in backup/restore and legacy backup versions 1–8 remain readable.
- Schedules are reminders/templates only: they do not silently post vouchers or mark payments as paid.
- Remaining verification: migration tests from every prior Room version, device-level notification/reminder behaviour, and end-to-end schedule/voucher workflows.

## Coordinated accounting improvements (V1.7)

- Added explicit account subtype and normal balance fields, migration 9→10, Golden Rules classification, and validation of SMS posting purposes.
- SMS review shows the original SMS first and displays the selected debit/credit ledgers before posting.
- Dashboard shows total linked bank book balances; P&L includes income and expense by ledger with drill-down.
- Added conservative own-account SMS transfer candidates and an explicit confirmation flow. Confirmed pairs are posted as one balanced Contra voucher and both source drafts point to the same voucher.
- Remaining: multi-line loan EMI principal/interest split, complete Dr/Cr visibility review, Contra posting integration tests, broader report/reversal reconciliation tests and a full V1.7 Android CI/release build.

## SMS transaction-purpose posting (V1.6)

SMS Review supports explicit posting purposes for expense, receipt/income, loan principal repayment, loan received, credit-card payment, other payable, and manual GL transactions. The posting service validates ledger compatibility before creating balanced journal entries. Loan instalments containing interest must still be split manually between principal and interest.
