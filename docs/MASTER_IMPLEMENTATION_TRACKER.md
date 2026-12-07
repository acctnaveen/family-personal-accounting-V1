# Master Implementation Tracker — Family & Personal Accounting

Last reviewed: 7 December 2026 (PR #117 final-overhaul implementation and exact-head CI review)  
Repository: acctnaveen/family-personal-accounting-V1  
Source of truth: this tracker + PRODUCT_DIRECTION_2026-12-05.md. Final owner policy: current pre-release test data is disposable; production data preservation becomes mandatory from the first public release onward.

This is the durable checklist for the owner-approved quality-first rebuild. An implementation checkbox is marked complete only when the code is merged to `main` and relevant automated tests pass. Separate acceptance checkboxes remain open until accounting evidence or physical-device validation is recorded; a green CI run alone does not certify device UX or accounting correctness.

This tracker distinguishes **feature implementation** from **acceptance evidence**. A checked implementation item means the code is present on `main`; separate unchecked acceptance items remain open until verified against populated books and/or a physical Android device. Do not re-add implemented modules as new work.

## Latest integration checkpoint — 7 December 2026

- Main HEAD at the start of the final-overhaul branch: `8577cf99831e1be8bf836c1e237cc70b1784d36d`.
- PR #116 is merged to main; it contains SMS mandate recognition, exact India transaction time and purpose-aware merchant rule updates.
- Current single integration PR: [#117](https://github.com/acctnaveen/family-personal-accounting-V1/pull/117), branch `feat/personal-accounting-final-overhaul`. Main remains unchanged.
- Code head `3df39e5cc0ff8ef97f278ed3d0d642399d4b1302` passed exact-head Actions run #47834474751: manifest/resources validation, all `testDebugUnitTest` tests and `assembleDebug`. CI artifacts: debug APK `16066497847`, Room schema `16066587504`. Release signing/AAB was skipped.
- Scope remains personal/family only. No business accounting modules are approved.
- Implementation now passes corrected amount/party/narration through normal, manual, card-purchase and EMI posting; explicit manual Dr/Cr mapping remains authoritative across ledger groups; reminders/failed/informational SMS remain blocked.
- Historical posted entries remain reportable after a ledger is deactivated; inactive ledgers remain blocked for new posting. Day Book and P&L detail rows identify the ledger whose running balance is shown.
- P&L totals/ledger balances now come from the canonical FinancialReportRepository/FinancialReportCalculator; voucher details reconcile with a visible warning if snapshots differ; detail table and export use the six-column history format.
- Recurring schedules now expose linked bank/category/loan/card ledgers. SMS Review offers explainable schedule matches and advances a selected schedule only after successful voucher posting; no schedule match posts automatically.
- The UI uses one unified professional workspace, shared theme/components and consistent navigation; legacy Simple/Pro branches are removed. Key screens were refreshed, but individual nested components still need physical-device review.
- Exact-head code CI is green; physical-device and populated-book acceptance remain open. A documentation-only update followed the validated code head and requires a fresh PR-head status check.
- Detailed findings and gates: `docs/PERSONAL_ACCOUNTING_FINAL_OVERHAUL_AUDIT_2026-12-07.md`.

## Product boundary — fixed

- [x] Personal and family accounting only.
- [x] No business sales, purchases, inventory, GST, payroll, supplier/customer management or business invoicing.
- [x] Owner's final decision: this app is pre-Play-Store testing only; existing test data does not need preservation. Database reset/schema redesign is allowed wherever it improves the final design. After first public release, real user data must be preserved through tested migrations and backup/restore.
- [x] Owner-required history layout fixed: Date | Voucher No. | Particulars | Dr | Cr | Running Balance. Transaction histories and report drill-downs must use this one layout; summary statements retain their necessary summary columns and drill into this layout.
- [x] Every report and history must offer Excel (.xlsx) export. Transaction histories export the six standard columns; summary reports export their displayed report-specific columns.
- [ ] Final owner acceptance on a physical Android phone.

## A. Accounting foundation — P0

- [x] One canonical, transactional posting boundary for posted vouchers in manual, SMS/draft, card, EMI, Contra, opening-balance, correction, reversal and financial-year-close workflows.
- [x] Source-audit all creation paths: Quick Entry and manual loan use `VoucherPostingService`; SMS, Contra, EMI and card flows use `postVoucherInTransaction`; opening balances use `postVoucher`; correction/reversal and financial-year close use the same canonical boundary inside their enclosing Room transactions.
- [x] Canonical posting boundary validates voucher, entry and line identifiers; dates; voucher number; balanced lines; active postable leaf ledgers.
- [x] Enforce at least two lines per posted entry; exactly one positive Dr/Cr side per line; equal non-zero totals; checked arithmetic.
- [x] Enforce atomic rollback on failed voucher inserts and linked SMS/loan/draft side-effects; closed-FY rollback regression test added.
- [ ] Enforce idempotency and duplicate prevention across every import/source path.
- [x] Prevent posting into closed financial years; verify Indian FY resolution and posting order for canonical posting flows.
- [x] Verify corrections and reversals preserve the original voucher and cannot be repeated; system year-end close vouchers cannot be manually corrected/reversed.
- [x] Build a balanced opening-balance journal and calculate the equity balancing difference through the tested OpeningBalanceJournalBuilder (PR #61).
- [x] Implement targeted duplicate-opening-balance lookup inside the posting transaction; avoid full voucher/entry/line scans (PR #97).
- [ ] Complete end-to-end acceptance of opening-balance correction/reversal history and prove no duplicate opening entries under concurrent attempts.
- [x] Verify voucher numbering is unique under concurrent posting; concurrent different-draft and same-draft tests prove distinct sequential numbers and exactly one voucher for duplicate concurrent attempts (PR #102, CI run #1193).
- [x] Resolve voucher-number year using the same Asia/Kolkata timezone as Indian financial-year logic (PR #88).
- [x] Add a deterministic golden family-accounting fixture covering opening balance, Payment, Receipt, Contra, refund, loan principal/interest, card purchase/settlement and asset acquisition.
- [x] Independently validate every included golden journal and assert that the fixture Trial Balance and Balance Sheet reconcile.
- [ ] Extend the golden fixture to Journal, correction, reversal, asset disposal and additional edge cases.

## B. Chart of Accounts, ledgers and opening balances — P0/P1

- [x] Account groups, account types, parent/child hierarchy and normal Dr/Cr balance rules are implemented in AccountingRules/LedgerHierarchyValidator; normal balance and purpose validation have unit tests, and PR #108 validates full descendant depth.
- [x] Canonical posting prevents posting to inactive or non-postable/group ledgers.
- [x] Used ledgers are deactivated rather than hard-deleted; historical posted entries remain valid and visible after deactivation. New posting to inactive ledgers is blocked. Regression coverage added in PR #117.
- [x] Create Ledger and searchable ledger selection are available inline in Quick Entry; newly created ledgers are added to the in-progress selection without clearing voucher data.
- [x] Make Opening Balances and posted-balance corrections directly discoverable from Accounts → Opening Balances (PR #70).
- [x] Ledger Statement provides a direct opening-balance shortcut; it preselects the ledger and filters correction history to matching opening-balance batches (PR #103).
- [x] Initial opening balance entry by ledger, opening date and Dr/Cr side is implemented through Accounts → Opening Balances.
- [x] Posted opening-balance correction uses preview + explicit confirmation, then linked reversal and replacement; original voucher remains in history.
- [ ] Complete populated-device correction-history acceptance.
- [x] Ledger Book / Ledger Statement provide opening, period debit, period credit and running/closing balance calculations; verify normal-side display across all account types remains open.
- [x] Chart of Accounts shows the normal side by account type; ledger statements show signed Dr/Cr running balances, and AccountingRules normal-side derivation has regression tests.

## C. Financial reports — P0/P1

- [x] Ledger Book calculator and Date / Particulars / Dr / Cr / Running Balance layout merged in PR #59.
- [x] Ledger Statement calculator and running-balance layout merged in PR #60.
- [x] Day Book is available in Financial Reports; Cash Book and Bank Book use Ledger Book with date filters and opening/running/closing balances.
- [ ] Complete hand-calculated totals, large-history and row-level drill-down acceptance for all three.
- [x] Detailed Trial Balance uses the shared financial-report repository, cumulative as-of date, debit/credit totals and balance status.
- [ ] Complete independent hand-calculated and populated-device acceptance.
- [x] Profit & Loss: selected period only; refunds/credits reduce the correct expense; transfers/principal are not income/expense; year-end closing transfers are excluded from P&L but retained in Day Book, Trial Balance and Balance Sheet.
- [ ] PR #117: align detailed P&L totals/ledger rows with the canonical FinancialReportCalculator and use standard six-column voucher detail/export with a reconciliation warning; implementation is in the open PR and pending merge.
- [x] Balance Sheet is implemented in the shared Financial Reports calculation.
- [ ] Complete independent accumulated-profit and as-of-date reconciliation.
- [x] Cash Flow Statement and operating/investing/financing classification are implemented; compound-voucher gross inflow/outflow handling has regression coverage.
- [ ] Complete account-specific classification and real-book reconciliation.
- [x] Expense Analysis uses validated posted GL lines, bounded date queries, reversal-aware movements and integrity warnings (PR #89).
- [x] Financial statement reports, budget actuals and family spending use integrity-validated posted GL entries (PRs #62, #65, #85 and #86).
- [x] Expense Analysis now uses integrity-validated posted GL lines, bounded date queries, reversal-aware net expense/payment movements and quarantine warnings (PR #89).
- [x] Merchant Spending now calculates amounts from integrity-validated posted GL; SMS is used only to identify confirmed payees (PR #92).
- [x] P&L drill-down uses validated period GL snapshots and excludes technical year-end closing entries (PR #95).
- [ ] Audit remaining report drill-downs individually; do not infer all drill-downs are complete from P&L.
- [x] Apply the owner-required six-column table to every posted transaction history and report drill-down (PR #110 merged to main); post-success receipt and mobile table refinements are tracked separately.
- [x] P&L drill-down is implemented from validated period ledger rows (PR #95).
- [ ] Verify voucher/journal-line drill-down parity for every other report.
- [x] Ledger Book supports CSV, PDF and Excel export from its report calculation (PR #84).
- [ ] Verify export parity for every other report; exports must reuse the exact screen calculation output and totals. PR #110 now adds real ZIP/XML workbook tests for the shared six-column history and generic report-table XLSX writers, including numeric cell typing and exact paise conversion; each remaining report's screen/export row parity still needs audit.
- [x] Add Excel export to report/history destinations; transaction-history workbooks use exactly Date | Voucher No. | Particulars | Dr | Cr | Running Balance (PR #110 merged to main). Report-by-report screen/export parity acceptance remains open.
- [x] Financial reports use date-bounded journal-entry queries and load only vouchers referenced by validated entries; further pagination/aggregation remains to be assessed.
- [ ] Verify empty state, no-data state, large history and date-boundary behavior.

## D. SMS, UPI and transaction intelligence — P0/P1

- [x] SMS permission is optional; first-run setup explains each permission and can be skipped, while manual entry and statement import remain usable without SMS access.
- [x] Permission education, allow/skip/retry and Android settings recovery are implemented in Permission Setup and SMS Import Settings.
- [x] Historical inbox import supports selected start/end dates; review shows original SMS content before approval.
- [x] SMS event classifier distinguishes completed movements from upcoming reminders, failed transactions, refunds/reversals, balance information, mandate information and non-financial events; extend sender corpus testing remains open.
- [x] SMS remains review-first; ambiguous or informational events require review/confirmation and are not silently posted.
- [x] Completed automatic-debit SMS is retained for review; future due/scheduled reminders remain non-postable (PR #67).
- [x] Suggest cross-channel bank/UPI SMS duplicates; retain original messages and require explicit confirmation, with undo back to Pending Review (PR #69).
- [ ] Detect and resolve duplicates spanning bank SMS and imported bank-statement rows with linked evidence.
- [x] Merchant/category rules are editable per merchant and direction, validate active expense/income ledgers, and preselect only for future review; posting still requires user approval.
- [x] Confidence suggestions display confidence percentage and reason text; suggested ledger is verified and user confirms before posting.
- [x] Similar-transaction bulk posting groups same merchant, direction, bank account and category; each row must be valid and selected, and posting requires explicit confirmation.
- [ ] PR #117: pass edited SMS amount, party and narration into regular, manual GL, card-purchase and EMI posting while preserving original raw SMS; implementation is in the open PR and pending merge.
- [ ] PR #117: add explainable saved-schedule matching in SMS Review, optional ledger links for recurring/EMI/card schedules, and schedule advancement only after successful user-confirmed voucher posting; implementation is in the open PR and pending merge.
- [x] Contra matcher suggests opposite-direction, same-amount, different-account pairs; user confirmation posts one Contra voucher and excludes reminders, failed, refund and reversal events.
- [ ] Refund/reversal SMS must match the original transaction or enter a dedicated review workflow.
- [ ] Test sender variations, amount formats, dates, references, partial account numbers, false positives and duplicate clusters.

## E. Bank accounts, statements and reconciliation — P1

- [x] Bank account setup supports bank-account records linked to active asset/bank ledgers and last-four-digit identification.
- [x] Bank statement CSV import supports preview, column mapping, row validation and import batch/source tracking.
- [x] Bank statement re-import detects duplicate fingerprints and retains reviewable duplicate rows/status rather than silently posting them.
- [x] Matching is explainable and supports manual unmatch; unmatching removes only the statement link and never changes or reverses the voucher (PR #79).
- [x] Bank Reconciliation compares statement closing balance with validated posted-GL book balance and reports the difference; PR #99 adds date-bounded unmatched deposit/withdrawal totals and counts from imported statement rows only.
- [ ] Verify totals against multiple populated real statements.
- [x] Reconciled items cannot be suggested for matching again; already-matched journal entries are excluded from all unmatched statement-row suggestions (PR #75).
- [x] Bank reconciliation selector shows active bank leaf ledgers under Savings/Current Bank groups or explicitly linked bank accounts; excludes cash and other assets (PR #81).
- [x] Users can unmatch a statement row without changing or reversing its posted voucher (PR #79).
- [x] Dashboard bank balances, recent activity and comparison book balance now use integrity-validated posted GL lines (PR #96).
- [x] Credit-card outstanding summary now uses a transactionally consistent, integrity-validated posted-GL snapshot and surfaces quarantined-entry count (PR #76).
- [x] Dashboard balance-gap assistant explains exact pending SMS combinations, ambiguous/no-match cases and common causes without auto-adjusting books; user reviews original SMS before posting.

## F. Loans, credit cards, assets and commitments — P1

- [x] Personal loan register and loan ledger workflows are implemented; verify multi-loan/shared-ledger edge cases remain open.
- [x] EMI calculator and confirmed SMS EMI split workflow allocate principal to loan liability and interest/charges to expense; total must reconcile to the bank movement.
- [x] EMI posting requires an unambiguous loan/party when multiple loans share one liability ledger; regression test rejects ambiguous selection without posting.
- [x] Credit-card purchase flow posts expense/asset against card liability, not bank.
- [x] Card bill settlement flow reduces card liability against bank without duplicating the purchase expense; statement-level partial allocation remains open.
- [x] Credit-card reminder schedules capture statement cycle day, next due date, total statement amount and optional minimum due; schedules never post payments automatically (PR #80).
- [x] Add statement-by-statement card history, link posted payment vouchers, allocate partial payments and calculate remaining statement due. PR #110 now also validates bank/cash counterpart, card subtype, reversal state, orphan and cross-card links with regression tests.
- [x] Credit-card statement register now compares statement total with the credit-normal, integrity-validated card-ledger balance through the inclusive India-local statement date; variance is shown in the UI and Excel export with regression coverage for exact match, mismatch and post-cut-off transactions (PR #110).
- [ ] Personal asset register: acquisition, funding ledger, disposal and valuation history where appropriate.
- [x] Category budgets and recurring reminder schedules exist; schedules are reminders only and do not auto-post.
- [ ] Complete editable recurring commitment templates and confirmed payment matching.
- [x] Family member management and posted-expense allocations exist without duplicating accounting entries.
- [ ] Design and implement family contributions, member balances and settlement accounting.

## G. App navigation, screens and usability — P1

- [ ] Audit every Home, Activity, Accounts, Reports and Settings destination against actual functionality.
- [ ] No dead, duplicate, misleading or generic report links.
- [ ] Clear quick actions for Expense, Income, Transfer, Loan, Card and Journal.
- [x] Voucher history includes posted-voucher detail and safe reversal workflow; complete search/filter coverage remains to be accepted.

- [ ] Show the posted voucher detail automatically after every committed posting path in the exact six-column format. Follow-up branch `feat/voucher-posted-detail-and-accounting-hardening` adds an app-shell committed-post observer and shared receipt; validate CI and all manual/SMS/loan/card/opening-balance/correction/reversal/year-close paths.
- [x] Standardize Voucher History, Opening Balance History, Day Book, Ledger Book, Ledger Statement, Expense Analysis and report drill-downs on the shared six-column table (PR #110 merged to main).
- [x] SMS Review exposes pending drafts, original messages, cross-channel bank/UPI duplicate review, undo and Contra suggestions; verify navigation/error-state discoverability.
- [ ] Consistent design system, labels, number formatting, currency, spacing and hierarchy.
- [ ] Simple/Professional mode changes density only, never capability or access.
- [ ] Loading, empty, validation, success and failure states on every critical flow.
- [ ] Small-screen, landscape, large text, TalkBack and light/dark mode checks.
- [ ] No direct broad Room reads or accounting calculations inside Compose screens.

## H. Data architecture, migration and performance — P0/P1

- [ ] Repository/use-case/ViewModel boundaries for every feature.
- [x] Main is Room version 17; PR #110 adds additive migration 16→17 for credit-card statement/allocation tables. Its migration tests upgrade every supported starting version 1–16 to version 17 while preserving core voucher/ledger rows. CI uploads Room schema snapshots; committing versioned schema snapshots is still open.
- [x] Main migration tests cover every supported starting version 1–15 to version 16. PR #110 extends this to every supported starting version 1–16 to version 17 with representative legacy fixtures and core data preservation.
- [ ] Schema snapshots and foreign-key/index/unique constraints are verified.
- [x] Persisted money uses integer paise; posting/report calculators use checked arithmetic and accounting tests cover rounding/overflow paths.
- [ ] Add bounded queries and indexes based on measured query plans and history size.
- [ ] Avoid N+1 reads and full-table loads for filtered reports.
- [x] Current pre-release test database is explicitly disposable; clean reset and schema redesign are allowed before public launch. After first public release, real user data must be preserved through tested migrations and backup/restore.
- [x] Golden accounting scenarios use isolated deterministic fixtures. Before public release, freeze the final schema baseline; after release, test migrations must preserve real user records.

## I. Backup, security and privacy — P1

- [x] BackupFileModel exports persisted accounting/configuration tables with backupFormatVersion and databaseVersion metadata; app PIN/biometric credentials are intentionally not included.
- [x] Encrypted backup codec has correct-password round-trip, wrong-password rejection and tampered-ciphertext rejection tests; legacy plaintext backups remain backward-compatible.
- [x] Restore validates before writing, creates a device-keystore recovery snapshot, and replaces records inside one Room transaction.
- [x] Backup JSON compatibility tests cover earlier backup schema versions and optional fields; continue adding fixtures when future backup formats change.
- [x] PIN and biometric app-access gate is implemented; UI falls back to PIN when biometrics are unavailable and code explicitly documents that this is not database encryption.
- [ ] Protect sensitive data in logs, notifications and exported files.
- [ ] Review permissions, privacy policy and Play Data Safety declarations.
- [x] Settings exposes a read-only Accounting Data Integrity report with actionable counts/findings; automated repair is intentionally not performed.

## J. Delivery and release quality — P0

- [x] Post-PR #99 main CI run #1191 passed unit tests, debug APK, signed release APK/AAB build and artifact verification; run artifacts #15931401420 (debug), #15931381464 (Room schemas), #15931237351 (Play Store release). Add Robolectric/UI coverage where the current suite does not provide it.
- [x] Debug APK builds and is downloadable from GitHub Actions (main run #1105 artifact verified).
- [x] Signed release APK and Play Store AAB build and artifact verification pass (main run #1040 release artifact verified).
- [x] Main after PR #96 passed run #1170; debug APK, Room schema, signed release APK and Play Store AAB artifacts were verified.
- [x] Main after PR #98 documentation update passed run #1186 (debug APK and unit tests); PR workflow skips permanent release signing.
- [x] PR #100 India-date consistency CI run #1188 passed unit tests and debug APK build; main run #1190 was superseded/cancelled by the subsequent main push.
- [x] Main after PR #99 passed run #1191; signed Play Store AAB and release APK artifacts were uploaded and verified.
- [x] Verify latest post-PR #104 main run #1202: all jobs succeeded, including unit tests, debug APK, Room schema, signed release APK, Play Store AAB and release artifact verification.
- [x] PR #107 — bounded Dashboard recent-activity journal query; PR CI run #1206 passed and the change is merged to main.
- [x] PR #108 — ledger hierarchy depth and active-descendant validation; main CI run #1211 passed and the change is merged to main.
- [x] PR #109 — credit-card statement register and partial payment allocation; code was integrated into PR #110 and is now on main through PR #110 merge.
- [x] PR #110 — unified six-column histories, Excel exports, card statement register/partial allocation/reconciliation and additive Room 16→17 migration merged to main as `4b7d9b2fb1a8a2411d6314c5d9e6592c42cc41d2`. Main workflow #1278 passed unit tests, debug APK, Room schema, signed release APK/AAB and artifact verification. Artifacts: debug APK `15939096232`, Room schemas `15938597495`, signed Play Store bundle `15939385529`.
- [ ] Verify versionCode/versionName, signing identity and package ID.
- [ ] Install over the current app and fresh-install on a real Android phone.
- [ ] Run critical manual journeys: opening balance, expense, income, transfer, loan EMI, card purchase/payment, SMS review, bank reconciliation and all key reports.
- [ ] Verify backup then restore on device.
- [ ] Record known limitations and release notes; no unverified claims.
- [ ] Owner acceptance before treating the rebuild as complete.

## Completed integration evidence

- [x] PR #56 — product direction and baseline audit documentation merged.
- [x] PR #59 — Ledger Book calculator/UI and validated posted-line read path merged; PR CI passed.
- [x] PR #60 — Ledger Statement calculator/UI and validated posted-line read path merged; PR CI passed.
- [x] PR #61 — Opening Balance journal builder/service and tests merged; PR CI passed.
- [x] PR #64 — canonical transactional posting boundary for SMS, card, EMI, Contra, correction, reversal and year-end close; CI passed and merged.
- [x] PR #65 — correct year-end P&L reporting and period-based drill-downs; CI passed and merged.
- [x] PR #67 — retain completed automatic-debit SMS for review while keeping future reminders non-postable; CI passed and merged.
- [x] PR #62 — bounded financial-report reads; merged after CI passed.
- [x] PR #69 — review-first bank/UPI cross-channel duplicate suggestions, original-message retention, explicit confirmation and undo; CI passed and merged.
- [x] PR #70 — expose posted opening-balance correction directly under Accounts → Opening Balances; CI passed and merged.
- [x] PR #71 — deterministic golden family-accounting scenario validating journal balance, P&L, Trial Balance, Balance Sheet and Day Book; CI passed and merged.
- [x] PR #74 — new opening-balance vouchers receive sequential `OB-YYYY-` numbers inside the canonical posting transaction; CI passed and merged.
- [x] PR #75 — previously matched bank statement entries are excluded from future matching suggestions; CI passed and merged.
- [x] PR #76 — credit-card outstanding is calculated from validated posted journal lines in a consistent snapshot; integrity warnings are visible; CI passed and merged.
- [x] PR #79 — add safe unmatch workflow for bank statement rows; posted vouchers remain unchanged; CI passed and merged.
- [x] PR #80 — add credit-card statement cycle day and minimum due, Room migration 15→16 and backwards-compatible backup/restore; CI passed and merged.
- [x] PR #81 — restrict bank reconciliation account selection to active bank ledgers; CI passed and merged.
- [x] PR #84 — add CSV, PDF and Excel export to Ledger Book; merged.
- [x] PR #85 — calculate budget actuals from validated posted ledger data; merged.
- [x] PR #86 — use validated posted entries for Family Spending reports; merged.
- [x] PR #88 — use Asia/Kolkata consistently for voucher-number year extraction; CI run #1134 passed and merged.
- [x] PR #89 — move Expense Analysis to validated posted GL data, add reversal-aware calculation and regression tests; CI run #1138 attempt 2 passed and merged.
- [x] PR #90 — update the master tracker through PR #88; this tracker is now reconciled again after PR #97.
- [x] PR #91 — move Detailed Trial Balance reads behind the report repository; merged.
- [x] PR #92 — calculate Merchant Spending amounts from integrity-validated posted ledger data; merged.
- [x] PR #95 — use validated GL snapshots for P&L and report drill-downs; merged after CI passed.
- [x] PR #96 — use validated posted GL for Dashboard and transactionally consistent Bank Reconciliation reads; merged after CI passed.
- [x] PR #97 — validate bank matching, allow distinct bank sides of one Contra entry to reconcile, streamline Opening Balance duplicate lookup, and standardize India-local date boundaries; CI run #1183 passed and merged.
- [x] PR #98 — reconcile the master tracker with features already implemented on main; documentation CI run #1185 passed and merged.
- [x] PR #99 — show date-bounded unmatched bank-statement deposits and withdrawals with counts; PR CI run #1189 passed and main CI run #1191 passed with signed release artifacts.
- [x] PR #100 — standardize Asia/Kolkata date handling across Quick Entry, Quick Loan, Asset Register, schedules, Ledger Statement and Cash/Bank Book; CI run #1188 passed and merged.
- [x] PR #101 — reconcile the master tracker after PRs #98–#100, fix formatting and record existing SMS/loan safeguards; CI run #1196 passed and merged.
- [x] PR #102 — add concurrent voucher-number uniqueness and same-draft idempotency Robolectric tests; CI run #1193 passed and merged.
- [x] PR #103 — add ledger-specific opening-balance navigation and correction-history filtering from Ledger Statement; CI run #1199 passed and merged.
- [x] PR #104 — reconcile the tracker with the ledger-specific opening-balance shortcut and current main validation; main CI run #1202 passed.
- [x] PR #87 — closed as superseded by PR #89 after its earlier implementation failed CI.

## Working rules

1. Do not mark a section complete merely because a screen or class exists.
2. Each PR must state scope, accounting impact, tests and user-visible outcome.
3. Never merge a failing or unverified accounting change.
4. If a requirement is blocked, record the blocker and a concrete next action here.
5. Update this tracker when a PR merges or acceptance evidence changes.


## PR #110 — current acceptance status (2026-12-05)

- Latest code follow-up commit: `31d8682a402a8b956e4823919006a135b9e1e9ed` adds the missing Excel export to the dedicated Profit & Loss Detailed screen. The workbook contains summary, ledger-wise and source-wise rows, with Income, Expense and Net stored as numeric currency cells.
- CI run #1276 passed unit tests, Android debug APK build, Room schema snapshot upload and debug APK artifact upload. Debug APK artifact: `15937939093`; Room schema artifact: `15938183480`.
- Source-level audit covered the report/account screens changed in PR #110. The missing dedicated P&L detailed-screen export was corrected. This is not a claim of physical-device row-for-row verification.
- Still blocked on owner-provided actual credit-card statement plus corresponding ledger export, and physical Android phone evidence for opening the generated workbook and completing critical journeys. Do not mark these acceptance items complete without those inputs/evidence.

## Deep product audit checkpoint — 5 December 2026

- Added `docs/DEEP_PRODUCT_AUDIT_AND_NEXT_PHASE_2026-12-05.md` with source-level findings across voucher posting, reporting, database, architecture, UX, privacy and device acceptance.
- Main workflow #1278 passed, including signed release APK/AAB verification after PR #110.
- Follow-up branch `feat/voucher-posted-detail-and-accounting-hardening` begins the highest-priority owner requirement: automatically open every newly committed voucher using the standard six-column detail, separate detail inspection from reversal, identify the current ledger in Particulars, use India-local manual voucher dates, enforce voucher/posting date consistency, and reduce the history table's minimum width.
- Still open: database foreign keys/unique constraints/indexes/schema snapshots, bounded report/dashboard queries, cross-source idempotency/refund matching, complete asset/recurring/family-settlement accounting, complete ViewModel/repository boundaries, UI/instrumentation tests and physical-device acceptance.
