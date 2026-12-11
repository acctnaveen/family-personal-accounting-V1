# Comprehensive Accounting Integrity Remediation

This work is intentionally tracked in one pull request so the accounting rules, persistence model, reports, UI workflows and regression coverage can be reviewed together.

## Baseline
- Main commit: fd3bfd81b26b6983a4d621ca372e8dcffcc39944
- Room schema: 27
- Target: one coordinated PR; do not merge until CI and accounting regression tests pass.

## Completed in this PR branch
- [x] Cash Flow baseline classification reads persisted `journal_entries.sourceType` as authoritative.
- [x] An ordinary `VOUCHER` entry is not hidden by an editable voucher type such as `OPENING BALANCE`.
- [x] P&L excludes persisted Opening Balance and Year-End Close source entries, rather than trusting editable voucher labels.
- [x] Regression tests cover source metadata overriding misleading voucher labels.

## Required work before this PR is considered complete

### Accounting source and posting integrity
- [x] Apply persisted source classification to Cash Flow, P&L, bank reconciliation, bank matching, opening-balance register/correction and financial-year close paths.
- [ ] Verify manual and automatic opening balances, financial-year carry-forward, year-end close, correction and reversal.
- [ ] Audit all voucher creation paths and enforce idempotency across SMS, statement import, manual entry and restore.

### Reversal and correction side effects
- [x] In the same Room transaction, restore/reapply loan-register effects for tracked loan repayments/recoveries and EMI principal.
- [x] Release bank statement matches for reversed/corrected journal entries.
- [x] Deactivate/relink credit-card and family allocations while retaining audit history.
- [x] Preserve SMS draft linkage and backup/restore semantics with explicit loan-effect metadata.
- [x] Port the existing side-effect work into this branch and add a new Room 25->26 migration; the old 23->24 migration was not reused.

### Chart of Accounts and classification
- [ ] Remove remaining legacy ledger-name/code inference for custom ledgers after their explicit subtype review; new/edit ledgers now expose Account Subtype and Cash Flow Classification, and the standard COA/SMS bank setup seeds explicit values.
- [x] Add safe Room 26->27 migration/defaulting for explicit cash-flow category and retain AUTO for ambiguous legacy ledgers. Visible review of GENERAL account subtypes remains open.
- [ ] Validate parent/child account-type consistency and prevent posting to inactive/non-postable parents.

### Database and data store
- [ ] Add database-enforced relationships and uniqueness only after auditing existing orphan/duplicate rows.
- [x] Add posting-date, voucher-id, ledger-entry and voucher-number indexes through Room 24->25 migration. Statement-matching index review remains open.
- [x] Extend migration chain tests through Room 27 and add side-effect metadata and cash-flow-category backup round-trip tests. Populated-device restore acceptance remains open.
- [ ] Add pre-restore validation and recovery-backup acceptance.

### Reports and exports
- [ ] Reconcile Trial Balance, P&L, Balance Sheet, Cash Flow, Day Book, Ledger, Money Outflow and bank/card reports against one validated posted-GL snapshot. Cash Flow and P&L source metadata alignment is implemented; full report certification remains.
- [ ] Assert screen rows, drill-down rows and XLSX rows/totals are identical for the same filter.
- [ ] Verify opening/closing balances, financial-year boundaries, reversal entries, negative asset balances and future-dated postings.

### UI, architecture and security
- [ ] Move database/repository orchestration out of Compose screens into ViewModels/use cases.
- [ ] Add Compose UI tests for small screens, keyboard, navigation, date filters, loading/error states and report drill-downs.
- [ ] Test PIN/biometric and backup restore on physical devices.
- [ ] Document that backup encryption is not live Room database encryption; assess SQLCipher and key recovery separately.
- [ ] Complete SMS permission and Google Play policy review; manual entry and CSV import must remain available without SMS access.

## Acceptance gates
1. Full unit and Room migration test suite passed on PR head e8b96946 (CI run #1801); rerun after any further code changes.
2. Golden accounting fixtures prove every journal is balanced and all reports reconcile.
3. Source-type regression cases prove labels cannot override persisted origin.
4. Screen/export parity tests pass for every supported report.
5. Debug APK and Room schema artifacts were produced in CI; signed Release APK/AAB verification remains a release-branch gate.
6. Physical-device acceptance is recorded separately; CI success alone is not device acceptance.

## Important limitation
A code/CI audit cannot certify a user's populated database. Final acceptance requires running database integrity checks and comparing actual books, bank statements and exports on the user's device.
