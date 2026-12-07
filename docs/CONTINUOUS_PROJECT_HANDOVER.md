# Continuous Project Handover — Family & Personal Accounting

Last updated: 7 December 2026
Repository: https://github.com/acctnaveen/family-personal-accounting-V1
Primary branch: `main`
Master source of truth: `docs/MASTER_IMPLEMENTATION_TRACKER.md`
Product direction: `docs/PRODUCT_DIRECTION_2026-12-05.md`

## Why this file exists

This is the durable restart point for future sessions. Read this file and the master tracker first, then inspect live GitHub state. The owner should not need to restate the app requirements or repeat prior decisions.

## Owner's product intent and working expectations

- Build a polished, reliable Android app for personal and family accounting only.
- Keep everyday flows simple while preserving professional double-entry accounting, ledgers, vouchers and reports.
- The app should be fast, modern, uncluttered, consistent, offline-first and mostly automatic where evidence is clear.
- Automatic suggestions must explain why they were made and remain reviewable until the user confirms.
- Current testing data is disposable: the app is not on Play Store, so reset/rebuild the test database and redesign schemas whenever justified. Do not spend effort preserving legacy test records. Before first public release, freeze a clean schema baseline; after release, preserve real user data with tested migrations and backup/restore.
- No business sales/purchases, inventory, GST, payroll, supplier/customer management or business invoicing.
- Take initiative, inspect the repository, execute work and keep GitHub as the durable project memory. Do not stop after making a plan.
- Use one integration PR for the remaining rebuild work as the owner requested. Do not open parallel implementation PRs. Keep the integration PR draft until the full scope and CI are verified.
- Do not claim background connectivity or physical-device testing without evidence.

## Fixed product and accounting rules

1. Every posted journal entry has at least two valid lines, exactly one positive Dr/Cr side per line, equal non-zero totals and atomic posting.
2. Use integer paise and checked arithmetic.
3. Own-account transfers are not income/expense; loan principal is not income/expense; interest/fees are separate; card purchase and settlement must not double-count expenses.
4. SMS/statement reminders, failures, balance alerts and ambiguous events are never silently posted.
5. Show original evidence and the exact Dr ledger, Cr ledger, amount and voucher type before posting.
6. Corrections/reversals preserve the original voucher and are explicit.
7. PIN/biometric is an app-access gate, not database encryption. Backup encryption is a separate control.
8. Current pre-release test data may be reset. Before public launch, freeze the production schema; from the first public version onward, upgrades must preserve real user data through tested migrations and backup/restore.

## Owner-required report/history contract

Every posted transaction history and transaction-level report drill-down must use exactly:

`Date | Voucher No. | Particulars | Dr | Cr | Running Balance`

This applies to Voucher History, Opening Balance History, Day Book, Ledger Book, Ledger Statement, Cash Book, Bank Book, Expense Analysis transaction details and transaction drill-downs from reports. Running balances are calculated from integrity-validated posted journal lines in chronological posting order, per ledger, then displayed in the selected screen order.

Every report and history destination must offer Excel (.xlsx) export. Summary reports (P&L, Balance Sheet, Trial Balance, Cash Flow, budgets, family/merchant summaries, assets, loans and reconciliation) retain meaningful summary columns and totals; their transaction-level details use the six-column contract. Excel numeric cells and exported totals must match the displayed filtered calculations. Never invent voucher numbers or running balances for summary-only rows.

## Current verified GitHub checkpoint — 7 December 2026

- Main HEAD at the start of the current work: `8577cf99831e1be8bf836c1e237cc70b1784d36d`; PR #116 is merged and includes UPI/NACH/AutoPay debit recognition, exact India time display and purpose-aware merchant rules.
- Current single integration PR: [#117](https://github.com/acctnaveen/family-personal-accounting-V1/pull/117), branch `feat/personal-accounting-final-overhaul`. Main remains unchanged.
- Code head `3df39e5cc0ff8ef97f278ed3d0d642399d4b1302` passed exact-head Actions run #47834474751: manifest/resource validation, all unit tests and debug APK build. Debug APK artifact `16066497847`; Room schema artifact `16066587504`. Release signing/AAB was skipped.
- PR #117 passes edited SMS amount/party/narration through normal, manual GL, card-purchase and EMI posting. Manual Dr/Cr selection is authoritative across active postable leaf ledgers; non-financial, failed and reminder SMS remain blocked.
- Historical posted entries remain valid and visible after ledger deactivation; inactive ledgers remain blocked for new posting. Day Book and P&L details identify the ledger whose running balance is shown.
- Detailed P&L totals and ledger balances use the canonical report engine; voucher details and Excel export use the six-column history layout with a mismatch warning if independent snapshots do not reconcile.
- Recurring schedules now support optional bank/category/loan/card ledger links. SMS Review suggests schedule matches with reasons; applying a match pre-fills ledgers, and the schedule advances only after successful confirmed posting.
- The UI uses one unified workspace with refreshed shared theme, primary screen headers and navigation. Legacy Simple/Pro branches are removed. Key screens were refreshed; nested screen and device acceptance remains open.
- A documentation-only update followed the validated code head; verify the latest PR-head Actions run after the documentation commits before merge.
- No physical-device, populated real-statement, spreadsheet-app or backup/restore acceptance is claimed.
- Detailed source audit and remaining gates: `docs/PERSONAL_ACCOUNTING_FINAL_OVERHAUL_AUDIT_2026-12-07.md`.
- The PR #110 notes below are historical implementation records, not the current PR status.

## Historical PR #110 implementation baseline (now part of main)

- Shared six-column posted-ledger history table.
- Voucher History now reads integrity-validated posted GL lines, displays the six-column table and preserves safe reversal confirmation.
- Opening Balance History uses validated GL rows, keeps the correction workflow and offers Excel export.
- Ledger Statement and Ledger/Cash/Bank Book screens use the six-column format.
- Day Book screen, PDF and Excel sheet use the six-column format and have a dedicated Excel export.
- Expense Analysis and merchant-payment transaction details use the common history table and Excel export.
- Report drill-downs use the common six-column table, cumulative per-ledger balances and Excel export.
- Excel exports added for Trial Balance, Budgets, Family Spending, Merchant Spending, Recurring Patterns, Bank Reconciliation, Asset Register, Personal Loan Register, Financial Schedules, EMI schedules and Credit Card Outstanding.
- Financial statement workbook includes P&L, Trial Balance, Balance Sheet, Day Book and Cash Flow.
- Ledger Statement CSV/PDF/Excel exports use the standard six columns.
- Numeric Excel columns are written as numeric cells.
- Master tracker and product direction updated with the owner-required format/export contract.
- Obsolete card-style Voucher History and alternate P&L detail dialog were removed from the active implementation.

## Already implemented on main — do not redo

- Canonical transactional posting and balanced double-entry validation.
- Voucher numbering concurrency protection and India financial-year timezone handling.
- Opening balance journal builder, correction/reversal workflow and targeted duplicate-opening lookup.
- General Ledger, Ledger Book, Ledger Statement, Day Book, Cash Book, Bank Book, Trial Balance, Balance Sheet, P&L and Cash Flow calculations.
- Expense Analysis and Merchant Spending from integrity-validated posted GL.
- SMS date-range import, review-first workflow, optional permission recovery, merchant/category suggestions, duplicate SMS review and conservative Contra suggestions.
- Bank statement CSV import, duplicate fingerprinting, match/unmatch and reconciliation summary.
- Personal loan register, EMI calculator/split, credit-card purchase/settlement and due-date reminders.
- Budgets, recurring reminder schedules, family members and expense allocations.
- AccountingRules normal-balance/purpose validation and tests; Chart of Accounts hierarchy and normal-side display.
- Inline searchable ledger creation in Quick Entry; used ledgers are deactivated rather than hard-deleted.
- PIN/biometric app lock; encrypted backup codec; transactional restore with recovery snapshot.
- Room database version 20 on the current main baseline; migration sequence and upgrade tests are present. The final-overhaul branch did not change the Room schema version.

## Historical outstanding worklist from the PR #110 checkpoint — revalidate against current main

1. Cross-channel duplicate detection linking bank SMS with imported bank-statement rows.
2. Refund/reversal SMS matching to the original transaction or a dedicated review path.
3. Idempotency/duplicate prevention proof across every import and posting source.
4. Extend golden accounting fixtures for Journal, correction, reversal and asset disposal; complete independent hand-calculated report reconciliation.
5. Card statement register, posted-payment linking, partial allocation, reversal handling and remaining-due calculation are implemented in PR #110. Still add statement-total versus validated card-ledger balance variance at statement date, then verify combined CI and device acceptance.
6. Asset acquisition/funding/disposal history with appropriate journal treatment.
7. PR #117 adds saved-schedule ledger links, explainable SMS schedule matching and post-success due-date advancement. Still verify recurring-pattern-to-schedule creation and populated-device matching behavior.
8. Family contributions, member balances and settlement accounting.
9. Audit every Home, Activity, Accounts, Reports and Settings destination for dead/duplicate navigation, discoverability and critical states.
10. Accessibility and responsive testing: small screens, landscape, large text, TalkBack and light/dark mode.
11. Reduce direct broad Room reads and accounting calculations in Compose; complete repository/use-case boundaries and measured query/index performance.
12. Sensitive-data logging/export review, privacy policy and Play Data Safety declarations.
13. Populated-device upgrade, backup/restore and all critical manual journeys. These cannot be claimed complete without physical-device evidence.

## Engineering guardrails

- Keep the implementation on the single PR #117 branch unless the owner explicitly changes this instruction. PR #110 is historical; keep PR #117 open until latest-head CI and remaining acceptance checks pass.
- Pre-release test database resets and schema redesign are allowed; current test data has no preservation guarantee. Keep migration/schema tests for the final schema and supported upgrade path. Before first public release, establish the baseline; every later production upgrade must preserve real user data.
- Every report uses integrity-validated posted GL lines and explicit date semantics.
- On-screen totals and exports must share the same calculation result.
- Keep financial calculations in domain/repository layers, not Compose screens.
- Merge only after source review and all CI checks pass. CI success alone does not prove populated-book correctness or phone UX.
- Do not mark physical-device acceptance complete without evidence.

## How to resume

1. Read this file and `docs/MASTER_IMPLEMENTATION_TRACKER.md`.
2. Fetch live PR #117 metadata and its latest CI run/jobs.
3. Continue the first genuinely unchecked item above on `feat/personal-accounting-final-overhaul`; do not create a parallel PR.
4. Update this handover and tracker with the exact commit, PR and CI evidence after substantial work.


## PR #110 follow-up — statement reconciliation and XLSX verification

- Credit-card statement summaries now calculate the validated posted credit-normal card-liability balance through the inclusive Asia/Kolkata statement date. The statement variance is defined as posted ledger balance minus statement total; positive means books are higher, negative means the statement is higher.
- The register UI and statement-register Excel export display ledger balance and variance. A non-zero variance is explicitly flagged; this is a reconciliation warning only and never posts an automatic adjustment.
- Regression coverage includes a fully matching statement, a mismatching statement, and a later-dated card transaction excluded from the earlier statement cut-off.
- The production XLSX serializers are directly exercised by Robolectric tests that inspect the generated ZIP package and parse its XML. Tests cover the six required history columns, India-local date rendering, XML escaping, and real numeric Dr/Cr/running-balance and summary/currency cells.
- Remaining acceptance: verify each report's own exported rows match its visible filtered screen rows; exercise workbook opening in common Android spreadsheet apps and complete populated-device journeys.


### Follow-up CI evidence — statement reconciliation and XLSX tests

- Run #1272 on commit `b1758fef0f65d1e19b77ded9bb1f8cfa31a06df1` first caught a missing `suspend` modifier around ledger metadata loading; the function was corrected.
- Run #1273 then compiled successfully and executed 422 tests, catching two fixture/assertion issues: duplicate journal posting sequence in the future-dated card-purchase fixture and the expected Excel amount scale (`100.00`, not `100`). Both were corrected.
- Run #1274 on commit `2c4b884821f1dc7cfd21269200b7b0b69e5d506f` passed all 422 unit tests, Android debug APK build, Room schema snapshot upload and debug APK artifact upload.
- Run #1274 artifacts: `Family-Accounting-Debug-APK` (artifact `15936564988`) and `Family-Accounting-Room-Schemas` (artifact `15937645013`).
- No physical-device installation, spreadsheet-app opening, populated real-statement reconciliation or full report-by-report screen/export parity has been claimed.


## PR #110 follow-up — P&L export and acceptance checkpoint (2026-12-05)

- Source audit across 18 changed report/account screens found the standalone Profit & Loss Detailed screen did not expose a direct Excel action, although its transaction drill-down dialog already did. Added a dedicated Excel export in commit `31d8682a402a8b956e4823919006a135b9e1e9ed`. It exports the visible report's total summary, ledger-wise rows and source-wise rows, with numeric currency cells for Income, Expense and Net.
- Latest PR-head CI run #1276 completed successfully: unit tests, debug APK build, Room schema upload and APK upload all passed. Run: https://github.com/acctnaveen/family-personal-accounting-V1/actions/runs/47532910117
- Artifacts: debug APK `15937939093`; Room schemas `15938183480`.
- Credit-card automated tests already cover populated ledger activity in a deterministic in-memory Room database, including match, mismatch and post-statement-date exclusion. Actual user statement reconciliation remains unverified because no matching statement and ledger export are available in the project files.
- No remote access to the owner's Android handset is available in this workflow. XLSX opening in a spreadsheet app and phone journeys (install/update, create/post voucher, view ledger/history, export/open XLSX, backup/restore) remain owner-device acceptance items and must not be represented as completed.
- Keep PR #110 draft/open until actual statement and phone acceptance evidence are reviewed.
