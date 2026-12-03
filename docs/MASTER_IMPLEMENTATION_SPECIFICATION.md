# Complete Personal Accounting Upgrade

## Product boundary

This application is exclusively for personal and family finance. Do not add business sales, purchases, inventory, GST, supplier/customer management, payroll, or business invoicing.

## Delivery objective

Deliver one integrated, production-quality Android application upgrade while preserving the existing Room database, posted accounting history, ledger IDs/codes, opening balances, vouchers, SMS drafts, bank records, loan records, family allocations, and backups.

"One go" means one coordinated programme and integrated release, not one unreviewable commit. Work must be split into controlled commits/PRs with a stable main branch and verified CI.

## Confirmed baseline at start of this upgrade

- Repository: acctnaveen/family-personal-accounting-V1
- Baseline main commit: 294a32d399d51b7e8d421f4728540a6737dbef6c
- Room database version: 10
- Existing five main navigation destinations: Home, Activity, Manage, Reports, Settings.
- Existing VoucherPostingService validates voucher metadata, journal-line ownership, balanced/non-zero debit and credit totals, and active postable ledgers before posting.
- Existing report rules document: docs/FINANCIAL_REPORT_ENGINE_RULES.md. Posted journal lines are the source of truth for financial reports.
- Existing report catalogue has multiple report names routed to shared report destinations; each report's calculations and navigation must be audited before claiming it complete.
- Existing app lock is a salted PBKDF2 PIN access gate. It is not encryption of the live Room database.
- Existing encrypted backup and restore implementation must be tested on-device, including wrong passwords, corrupted files, interrupted restore, and legacy backup compatibility.
- Existing CI workflow runs unit tests and builds a debug APK; release signing is configured in the workflow. A passing CI build is not proof of all real-device accounting workflows.

## Non-negotiable safety rules

1. Never delete, reset, recreate, or destructively migrate the user's database to resolve a defect.
2. Never rewrite a posted voucher in place. Correct posted entries through linked reversal and replacement.
3. Never silently post low-confidence SMS or bank classifications.
4. Keep imported SMS and statement records distinct from posted accounting vouchers.
5. Use integer paise and checked arithmetic for money calculations; do not use floating point for accounting.
6. Use the existing posting service or a single validated posting boundary for every source of transactions.
7. Reports, charts, drill-downs and exports must use the same report calculation output.
8. Keep business-accounting functionality out of scope.
9. Do not merge untested changes to main.
10. Do not claim device testing, Play Store approval, or release readiness without evidence.

## Workstream A — Full repository and accounting audit

Inspect all modules, Kotlin source, Gradle configuration, manifest, Room entities/DAOs/migrations, schema snapshots, navigation, screens, services, tests and CI.

Deliver:
- Complete source inventory and module ownership.
- Existing-feature matrix: complete, partial, disconnected, duplicated, missing.
- Voucher/accounting integrity findings with exact file/line references.
- Report-by-report route and calculation audit.
- SMS and bank pipeline call graph.
- Database migration chain and schema snapshot coverage.
- Security and backup threat/restore review.
- Build, permission and Play policy gap list.

Do not infer that a service is unused from a single search result. Confirm call sites across the repository before classifying it.

## Workstream B — Accounting foundation

Audit and test:
- Chart of Accounts hierarchy, account types, normal balances and postable leaf rules.
- Opening balances, balance dates, correction preview, reversal and replacement.
- Payment, receipt, contra, journal, expense, income, loan, credit-card and asset vouchers.
- Ledger status and account-type compatibility.
- Voucher numbering, idempotency and duplicate protection.
- Integer-paise calculations and overflow rejection.
- Date boundaries and Indian financial year handling.
- Loan principal and interest split.
- Credit-card purchases versus card bill settlements.
- Refund and reversal treatment.

Accounting invariants:
- Each posted voucher has at least two valid lines.
- Every line belongs to the voucher's journal entry.
- Each line has exactly one positive Dr/Cr side.
- Total debit equals total credit and is non-zero.
- Posting ledgers are active, postable leaf ledgers.
- Own-account transfers do not affect income/expense.
- Card bill settlement does not create a second expense.
- Loan receipts are liabilities, not income.
- Reports use posted journal lines, not drafts or statement imports.

## Workstream C — UI and navigation redesign

Retain five primary destinations unless the full navigation audit demonstrates a clear improvement:
1. Home
2. Activity
3. Accounts
4. Reports
5. Settings

Required UX:
- Consistent Material 3 design system, typography, spacing, semantic colours, cards, forms, buttons, dialogs and empty/loading/error states.
- Light/dark themes and accessible touch targets/text scaling.
- Clear quick actions for expense, income, transfer and more.
- Search across ledgers, vouchers, transactions and reports.
- Opening balance reachable from Accounts and a ledger detail screen.
- Clear posted/pending/duplicate/rejected transaction states.
- Visible debit/credit lines and narration.
- Each report opens its own correct screen and filters.
- Consistent date filters, currency formatting and navigation/back behaviour.
- Simple and Professional modes may change density/advanced visibility but must not hide or remove access to any data or essential action.

## Workstream D — Transaction intelligence and automation

Pipeline:
Import -> Parse -> Classify -> Duplicate check -> Match -> Suggest ledgers -> Preview -> User confirmation -> Post -> Reconcile.

Cover:
- SMS parsing and classification of completed debit/credit, reminders, failed payments, refunds, reversals, balance alerts and informational messages.
- Merchant normalisation, aliases and confirmed user rules.
- Bank statement import and source linking.
- Conservative own-account transfer matching.
- Duplicate detection across SMS, UPI and bank statement sources.
- Loan and credit-card purpose handling.
- Confidence explanation and manual correction.
- Bulk review only for homogeneous, user-confirmed transactions.

No reminder, failed transaction or informational message may create a posted voucher. Do not infer loan/expense from ambiguous person-to-person transfers. High confidence may prefill a review; it must not silently post without an explicit user-configured policy and safeguards.

## Workstream E — Personal finance modules

Implement only where the existing model is insufficient:
- Recurring commitments, due dates and payment matching.
- Personal loans given/received, principal, interest, repayments and closure.
- Credit-card accounts, billing cycles, statement balance, due amount and payment history.
- Family allocations, contributions and settlements.
- Personal assets, savings goals, investments and net-worth history.

For each module, define accounting treatment, database schema, migration, UI, service, report and tests before implementation. Do not create speculative unused tables.

## Workstream F — Reports

Audit and complete:
- Trial Balance
- Balance Sheet
- Profit & Loss
- Income & Expenditure
- Cash Flow
- Day Book
- Voucher Register
- Ledger Statement and Group Summary
- Cash Book and Bank Book
- Bank Reconciliation and Unmatched Transactions
- Income and Expense Analysis
- Merchant-wise and Family Member-wise Spending
- Budget vs Actual
- Loan Register, Principal Outstanding, Interest and Repayment History
- Credit-card spending, statement and due/payment history
- Asset Register and Net Worth
- Recurring Payments and Upcoming Commitments
- SMS Pending, Duplicate and Unclassified review reports

Every report needs a defined date basis, filters, totals, drill-down to contributing vouchers, and export. On-screen and exported figures must be generated from the same calculation result. Test Trial Balance equality and Balance Sheet equation.

## Workstream G — Database and data safety

Room is currently version 10. Do not bump the version until an actual schema change is approved.

- Inventory every migration from the earliest supported version to current.
- Confirm schema snapshots are committed and CI verifies them.
- Test every supported upgrade path, not only 8->9->10.
- Preserve historical records and stable IDs.
- Add migrations only for required features.
- Add backup/restore compatibility tests.
- Consider live database encryption only as a separate architecture decision and tested conversion project. Never improvise an in-place encryption conversion.

## Workstream H — Security, privacy and Play Store

- Keep encrypted backup format and add recovery/restore-preview safeguards.
- Add biometric authentication through AndroidX BiometricPrompt where compatible, with safe PIN/device credential fallback.
- Clearly distinguish app lock from database encryption.
- Review SMS/RECEIVE_SMS permissions against current Google Play restricted-permission policy; provide compliant alternatives if eligibility is not established.
- Verify privacy policy, data safety declarations, disclosures, target SDK, signing and release configuration.
- Do not claim Play approval based only on a successful build.

## Workstream I — Code quality and performance

- Keep Compose screens presentation-only.
- Put accounting calculations and validation in domain services.
- Use ViewModels/state holders for screen state and actions.
- Use repositories for data access; avoid duplicated DAO calls in screens.
- Use one posting boundary and one report calculation source.
- Add pagination/efficient queries for large transaction histories.
- Avoid blocking main-thread work and unnecessary recomposition.
- Add accessibility and UI regression tests.
- Remove dead code only after confirming no references, migration dependency or reflection usage.

## Required quality gates for every change

1. Scope and affected-file list documented.
2. Accounting impact and data migration impact reviewed.
3. Unit tests for new/changed domain logic.
4. Database migration tests where schema changes.
5. UI tests for critical workflows where practical.
6. Full GitHub Actions workflow passes.
7. No secrets, credentials or personal financial data committed.
8. PR reviewed against main and merged only after checks pass.

## Release acceptance

- Existing database upgrades without data loss.
- Opening balance can be found and safely corrected.
- All voucher types post balanced entries.
- SMS and bank imports do not create duplicate vouchers.
- Ambiguous transactions require user confirmation.
- Core reports reconcile to posted journal lines.
- Backup/restore round-trip succeeds on a real device.
- PIN/biometric behaviour works through app lifecycle.
- App remains responsive with a large test dataset.
- Permission and privacy declarations are compliant.
- Signed APK/AAB is produced and tested on physical Android devices.

## Execution order

1. Repository audit and safety baseline.
2. Accounting and database correctness fixes.
3. Design system and navigation/UI redesign.
4. Reports and drill-down completion.
5. SMS/bank intelligence integration.
6. Personal finance modules.
7. Security and performance hardening.
8. Full regression, device acceptance and release.

The order may be adjusted when audit findings reveal dependencies. Every workstream must be integrated into the final product; do not leave placeholder screens or disconnected services.
