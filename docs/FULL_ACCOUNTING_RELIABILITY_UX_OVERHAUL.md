# Full Accounting Reliability and UX Overhaul

## Objective

Deliver one coordinated release for the personal/family accounting application. Preserve all existing user data and existing-install upgrade compatibility. Do not add business sales, purchase, inventory, GST or invoicing workflows.

## Non-negotiable release gates

- No destructive database reset, destructive migration, or uninstall requirement.
- Every posted journal entry must balance independently.
- Every voucher correction must preserve a traceable audit history.
- Trial Balance, Balance Sheet, Profit & Loss, ledger statements and exports must reconcile to the same source snapshot.
- No ambiguous SMS/UPI item may be auto-posted.
- Restore must provide a recovery path before replacing live records.
- Existing Room migration chain must pass against populated historical databases.
- Debug APK and signed release APK/AAB must build before release.
- All changes are to be merged to main only after required CI and review gates pass.

## Workstreams and acceptance criteria

### A. Accounting integrity

- [x] Add per-journal-entry debit/credit equality diagnostics to FinancialReportCalculator.
- [x] Detect empty journal entries.
- [x] Detect duplicate journal-line identifiers in report input.
- [x] Add regression tests where two unbalanced entries offset at Trial Balance level.
- [ ] Add posting-service integration tests for every voucher type.
- [ ] Add explicit originalVoucherId/reversalVoucherId/replacementVoucherId relationships with a safe Room migration and backup-format compatibility.
- [ ] Make reversal/correction idempotent under concurrent taps/retries.
- [ ] Add invariant checks for duplicate voucher numbers and orphaned journal records at database/service boundaries.

### B. Opening balances

- [ ] Add a register for every OPENING_BALANCE voucher, not only the latest voucher.
- [ ] Allow selecting a specific opening batch for review/correction.
- [ ] Preserve original, reversal and replacement references.
- [ ] Validate all selected ledgers and balancing ledger inside one database transaction.
- [ ] Test multiple batches, repeat submission, partial failure and concurrent submission.
- [ ] Keep already-posted ledgers out of new-batch selection while allowing the designated balancing equity ledger.

### C. Reports and accounting presentation

- [ ] Add explicit parent/group ledger roll-up as a separate report hierarchy; never double-count group and leaf balances.
- [ ] Verify normal-balance display for all account types and abnormal balances.
- [ ] Add Cash Book, Bank Book, Net Worth, Opening Balance Register, Credit Card Statement and Family Settlement reports.
- [ ] Reconcile PDF/CSV exports to on-screen report totals.
- [ ] Add deterministic golden-data tests for Trial Balance, Balance Sheet, P&L, Day Book, ledger running balances and Cash Flow.
- [ ] Display integrity exceptions with voucher-level drill-down.

### D. Banking and reconciliation

- [ ] Add integration tests for manual bank creation, ledger linking, statement import, repeated import, matching and unmatched rows.
- [ ] Verify duplicate fingerprints across multiple bank accounts and statement files.
- [ ] Ensure SMS-estimated balances are never presented as authoritative book balances.
- [ ] Ensure bank transfers create one contra voucher and credit-card settlements are not counted as new expenses.

### E. SMS and automation

- [ ] Use one review inbox for SMS, UPI, CSV and manual transactions.
- [ ] Preserve original source message and source fingerprint.
- [ ] Enforce duplicate and reminder detection across sources.
- [ ] Require user confirmation for uncertain ledger, merchant, loan and contra suggestions.
- [ ] Add regression tests for principal/interest split, credit-card settlement, refund and transfer scenarios.

### F. Database, backup and performance

- [ ] Add a recovery backup before restore, with explicit preview and confirmation.
- [ ] Verify backup schema/version and referential integrity before changing live records.
- [ ] Verify restored counts and accounting invariants after restore.
- [ ] Enable committed Room schema snapshots and populated migration tests.
- [ ] Add targeted indexed queries and pagination for long ledger histories.
- [ ] Avoid loading unbounded journal history into UI composables.
- [ ] Evaluate live database encryption separately from app PIN/biometric lock; document key recovery implications before enabling it.

### G. Mobile UX and accessibility

- [ ] Keep the five main destinations: Home, Activity, Accounts, Reports and Settings.
- [ ] Redesign inner screens consistently with clear hierarchy, search, filters and accessible touch targets.
- [ ] Make Opening Balances easy to find from Accounts.
- [ ] Distinguish draft, review, posted, matched, duplicate and reversed states.
- [ ] Standardise Dr, Cr, opening balance, running balance and closing balance labels.
- [ ] Verify small-screen, large-font, dark-mode, loading, empty and error states.
- [ ] Ensure every visible action performs its stated action.

### H. Security and release

- [ ] Verify PIN/biometric lock on process death, app backgrounding and device restart.
- [ ] Review SMS permissions and Play Store declaration requirements.
- [ ] Remove sensitive message content from logs.
- [ ] Test update installation over the existing app without clearing data.
- [ ] Produce and verify signed APK/AAB and attach release artifacts.

## Completion policy

This checklist is not a declaration that all items are complete. Each item must be checked only after implementation and automated or manual evidence exists. Do not merge this overhaul while any release-critical item remains unverified.
