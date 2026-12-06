# Accounting Reliability Completion — Consolidated PR

This branch is the single integration PR for the remaining quality, accounting, reporting, automation, performance and release-readiness work identified in the 5 December 2026 source audit.

## Product invariants

- Personal and family accounting only. No business sales, purchases, inventory, GST, payroll or supplier/customer workflows.
- Every transaction history and report drill-down uses exactly: Date | Voucher No. | Particulars | Dr | Cr | Running Balance.
- Every report/history exports to XLSX. Transaction histories export the six standard columns; summary reports export their displayed report-specific columns.
- Posting is double-entry, atomic, idempotent and review-first for imported events. No silent SMS/UPI/statement posting.
- Do not claim device acceptance from CI. Keep automated implementation status separate from populated-book and physical-device evidence.

## Changes started in this PR

- [x] Raise Room schema version from 17 to 18.
- [x] Add non-destructive indexes on journal_lines.entryId and journal_lines.ledgerId for voucher-detail and ledger-history access.
- [x] Register migration 17→18 in DatabaseProvider.
- [x] Synchronize backup metadata and codec compatibility ceiling with Room schema 18; keep older backup versions readable.
- [x] Extend migration coverage so every supported starting version 1–17 upgrades to version 18 and preserves the seeded ledger/voucher/journal rows.
- [x] Assert both new indexes exist after migration.
- [x] Add concurrency regression coverage for repeated bank statement imports and simultaneous opening-balance corrections.
- [x] Run PR sync validation: GitHub Actions run #1333 passed unit/Robolectric tests, debug APK build and Room schema artifact upload; run #1334 passed duplicate/refund safety tests; run #1335 passed both import-order SMS/statement review tests.
- [x] Add database version 19 migration for nullable voucher externalReference and an indexed lookup; preserve legacy voucher rows and backup compatibility.
- [x] Enforce one voucher per normalized external reference with a unique index and backup duplicate-reference validation.
- [x] Auto-link imported statement rows to matching posted vouchers in either import order; a statement row can match only one journal entry per bank ledger.
- [x] GitHub Actions run #1338 passed the bidirectional statement-to-voucher auto-link tests, unit/Robolectric suite and Debug APK build.
- [x] GitHub Actions run #1341 passed refund-original suggestion tests after aligning parser money direction; a real Room 17→19 migration validation test is being added next.
- [x] Add conservative exact-reference matching in both import orders: statement imports flag existing SMS drafts; SMS imports display a statement-row review hint when the statement arrived first. Amount-mismatch cases are not automatically flagged.
- [x] Make SMS/UPI duplicate suggestions one-to-one so one bank SMS cannot be paired to multiple UPI drafts.
- [x] Run Android unit/Robolectric tests and debug APK build on this PR (commit `f1a5a9f95998b7f222ee14567c0f2c383a867b16`; GitHub Actions run #1304 completed successfully).
- [x] Add explicit Excel worksheet row-limit guards to standard history and ledger-statement exports, with a regression test proving oversized history is rejected before writing any workbook bytes (CI validation pending).
- [x] Add a concurrent opening-balance correction regression test: two simultaneous attempts against one original voucher must produce exactly one reversal/replacement pair (CI validation pending).
- [x] Add a concurrent bank-statement import regression test: repeated simultaneous imports of the same movements must preserve one imported copy and flag the other batch as possible duplicates (CI validation pending).

## Remaining implementation work tracked in this same PR

### P0 — Accounting correctness and posting safety
- [ ] Complete global cross-source idempotency for SMS, UPI, imported statements, manual entry and retries, with stable source-event keys and linked duplicate evidence. [x] Voucher externalReference now guards SMS/manual Quick Entry and specialized SMS posting; [x] statement rows auto-link to an existing voucher only when reference, bank ledger, amount, direction and date agree; [ ] sources without a bank/UPI reference still need conservative manual review.
- [ ] Complete refund/reversal linking to the original movement. [x] Unmatched events remain review-only and cannot post as income; [x] high-confidence original-purchase suggestions are now shown using merchant, bank/account, amount, direction and date; [ ] explicit user confirmation/link and correct refund journal posting remain.
- [ ] Opening-balance correction/reversal concurrency tests and populated-book history acceptance.
- [ ] Expand golden fixture: Journal, correction, reversal, asset disposal, year-end edge cases and multiple-ledger cases.
- [ ] Reconcile all voucher posting sources and all Dr/Cr totals against independently hand-calculated fixtures.

### Reported blocker — Excel export closes the app before the Save dialog (installed build 1.0.1286)
- [ ] Establish the exact on-device crash cause from the captured stack trace; do not treat a synchronous launch exception guard as a root-cause fix.
- [x] Add app-private crash diagnostics that record uncaught exceptions, device/Android version, and Excel document-picker launch/return stages without recording financial, SMS, ledger, or voucher data.
- [x] Add a Settings > App Diagnostics screen so the user can copy technical crash details without Android Studio, USB debugging, or Logcat.
- [x] Add a Robolectric test for technical event and stack-trace capture.
- [x] Add tests that exercise the Android ContentResolver file-output path for ledger statement and standard history XLSX exports.
- [ ] Reproduce the crash on the user's phone, retrieve the captured stack trace, and fix the actual failing component.
- [ ] Verify exported files are non-empty, valid Office Open XML packages and preserve the exact six-column history layout.
- [ ] Save and open the exported XLSX files on a physical Android phone. CI tests alone do not prove compatibility with the device file picker or spreadsheet app.
### Main-branch export baseline audit (2026-12-05)

- [x] Compared `main` at `959c1d67e9f7313fb2c93623ccf21ac28ca76ca7` with PR #112 head.
- [x] Confirmed the main-branch `FinancialReportExportService` writes XLSX, CSV and PDF directly through `ContentResolver.openOutputStream(uri)` in each export method; there is no shared destination writer or post-write non-empty check.
- [x] Confirmed main-branch save-picker launch calls are not consistently guarded and picker cancellation/launch failures are not uniformly surfaced. The ledger export action directly launches PDF/Excel/CSV pickers; shared history/report actions only handle the returned URI and do not report cancellation consistently.
- [ ] Exact root cause of the user's device export failure remains unconfirmed until the new diagnostic-enabled APK reproduces it on the same phone and records the failing stage/stack trace. The main-branch code audit identifies weak failure visibility and stream handling, but does not prove which of these caused the observed failure.

- [x] Route every report/history XLSX, ledger XLSX/CSV/PDF and financial-report XLSX/PDF export through one Android Storage Access Framework writer; open destinations in truncate/write mode, close the document stream before success, and reject zero-byte output.
- [x] Add zero-row/header-only and two-row export tests for standard transaction history and report-summary workbooks; retain one-row ContentResolver/XLSX package tests.
- [x] Add save-picker cancellation and launch-failure feedback/technical diagnostics across shared export actions.
- [ ] Audit every report export entry point on a physical Android device; verify saved files can be opened in a spreadsheet/PDF app and that all visible screen rows are present.

### P0 — Reports and export parity
- [ ] Audit every report drill-down; all transaction rows use the exact six-column contract.
- [ ] Ensure each XLSX export consumes the same calculated screen rows/totals, not a separately recomputed dataset.
- [ ] Add report-by-report row/total parity tests, numeric-cell assertions, date-boundary and empty-state tests.
- [x] Confirm all current report export buttons route through the shared StandardHistoryExcelExportActions, ReportTableExcelExportActions, LedgerStatementExportActions or ReportExportActions components; extend this inventory when new export buttons are added.
- [ ] Validate large-history behavior and PDF/Excel limits with actionable user-facing errors.
- [ ] Independently reconcile Trial Balance, Balance Sheet, P&L accumulated profit, Cash Flow and ledger running balances.

### P1 — Bank and credit-card reconciliation
- [ ] Verify multiple populated bank statements against hand-calculated book balances and matched/unmatched movements.
- [ ] Verify real credit-card statements, statement cycles, due/minimum due, payment allocations and variance.
- [ ] Preserve statement evidence and never adjust books automatically to force a match.

### P1 — Database, performance and architecture
- [ ] Profile query plans and add only evidence-based indexes; assess unique constraints and foreign keys after auditing legacy orphan/duplicate data.
- [ ] Add committed Room schema snapshots and richer migration fixtures for all financial modules.
- [ ] Replace unbounded report/dashboard reads with bounded SQL, pagination/aggregation and measured query plans.
- [ ] Remove N+1 reads and move DAO access/calculation out of Compose screens into ViewModels/use cases/repositories.
- [ ] Add integrity diagnostics for orphan journal lines, missing voucher/entry links, duplicate voucher numbers and invalid ledger references without silently deleting historical data.

### P1 — Transaction intelligence and family features
- [ ] Test SMS sender variations, amount/date/reference formats, partial account numbers, false positives and duplicate clusters.
- [ ] Complete asset acquisition/funding/disposal/valuation lifecycle.
- [ ] Complete editable recurring commitment templates and confirmed-payment matching.
- [ ] Implement family contributions, member balances and settlement accounting.

### P1 — UX, security and release readiness
- [ ] Audit every Home, Activity, Accounts, Reports and Settings destination; remove dead/misleading links.
- [ ] Simplify Quick Entry for Expense, Income, Transfer, Loan, Card and Journal while retaining explicit confirmation.
- [ ] Verify voucher detail after every posting source, including SMS, loan, card, opening balance, correction, reversal and year-end close.
- [ ] Verify loading/empty/error/success states, filters, search, small screens, landscape, large text, TalkBack and light/dark mode.
- [ ] Review sensitive logs/notifications/exports, permission rationale, privacy policy and Play Data Safety declarations.
- [ ] Verify signing identity, package ID, versioning, install-over and fresh install.
- [ ] Run on-device backup/restore and critical end-to-end journeys.

## Acceptance gates

This PR must not be merged as “complete” until:
1. All automated tests and Android build jobs pass.
2. Every P0 implementation and test above is complete.
3. Populated bank and credit-card statement reconciliations have recorded evidence.
4. Screen/export parity is verified for every report.
5. Physical Android owner acceptance is recorded separately; CI is not a substitute.
6. Any remaining device-only acceptance is explicitly listed as a release gate rather than falsely marked complete.

## Data policy

The current pre-release test data is disposable, as explicitly approved by the owner. This does not permit silent data loss in normal app flows. From the first public release onward, tested migrations and backup/restore are mandatory. No destructive migration is introduced by this PR's index-only 17→18 migration.
