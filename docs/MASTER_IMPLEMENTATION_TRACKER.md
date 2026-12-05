# Master Implementation Tracker — Family & Personal Accounting

Last reviewed: 5 December 2026 (updated after PRs #84–#92; PR #95 audit in progress)  
Repository: acctnaveen/family-personal-accounting-V1  
Source of truth: this tracker + PRODUCT_DIRECTION_2026-12-05.md

This is the durable checklist for the owner-approved quality-first rebuild. A checkbox is marked complete only when implementation is merged to `main`, relevant automated tests pass, and acceptance evidence is recorded. A green CI run alone does not certify device UX or accounting correctness.

## Product boundary — fixed

- [x] Personal and family accounting only.
- [x] No business sales, purchases, inventory, GST, payroll, supplier/customer management or business invoicing.
- [x] User has authorized broad redesign, replacement of weak logic, Room schema changes and reset of test data when genuinely necessary.
- [x] Existing test data is not a preservation constraint; destructive changes still require an explicit engineering reason and reproducible fixtures.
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
- [ ] Verify opening-balance correction history end-to-end and prove no duplicate opening entries can be posted.
- [ ] Verify voucher numbering is unique under concurrent posting.
- [x] Resolve voucher-number year using the same Asia/Kolkata timezone as Indian financial-year logic (PR #88).
- [x] Add a deterministic golden family-accounting fixture covering opening balance, Payment, Receipt, Contra, refund, loan principal/interest, card purchase/settlement and asset acquisition.
- [x] Independently validate every included golden journal and assert that the fixture Trial Balance and Balance Sheet reconcile.
- [ ] Extend the golden fixture to Journal, correction, reversal, asset disposal and additional edge cases.

## B. Chart of Accounts, ledgers and opening balances — P0/P1

- [ ] Review account groups, account types, parent/child hierarchy and normal Dr/Cr balance rules.
- [ ] Prevent posting to inactive/group ledgers and unsafe deletion of used ledgers.
- [ ] Make Create Ledger and search usable inline without losing voucher progress.
- [x] Make Opening Balances and posted-balance corrections directly discoverable from Accounts → Opening Balances (PR #70).
- [ ] Add an opening-balance visibility/correction shortcut from individual ledger detail.
- [ ] Support initial opening balance entry by ledger, date and Dr/Cr side.
- [ ] Support correction through explicit adjustment/reversal, never silent overwrite of posted history.
- [ ] Show opening, period Dr, period Cr and closing balance consistently.
- [ ] Verify normal-side presentation for assets, liabilities, equity, income and expenses.

## C. Financial reports — P0/P1

- [x] Ledger Book calculator and Date / Particulars / Dr / Cr / Running Balance layout merged in PR #59.
- [x] Ledger Statement calculator and running-balance layout merged in PR #60.
- [ ] Day Book, Cash Book and Bank Book: date range, deterministic order, opening/period/closing totals and ledger drill-down.
- [ ] Trial Balance: cumulative as-of date, debit/credit totals and visible imbalance warning.
- [x] Profit & Loss: selected period only; refunds/credits reduce the correct expense; transfers/principal are not income/expense; year-end closing transfers are excluded from P&L but retained in Day Book, Trial Balance and Balance Sheet.
- [ ] Balance Sheet: cumulative as-of date; assets = liabilities + equity including accumulated profit.
- [ ] Cash Flow: classify operating/investing/financing movements; exclude non-cash and own-account transfers appropriately.
- [ ] Expense analysis: merchant attribution, category filtering, refunds and payment-vs-expense distinction.
- [x] Financial statement reports, budget actuals and family spending use integrity-validated posted GL entries (PRs #62, #65, #85 and #86).
- [x] Expense Analysis now uses integrity-validated posted GL lines, bounded date queries, reversal-aware net expense/payment movements and quarantine warnings (PR #89).
- [x] Merchant Spending now uses validated posted GL, confirmed SMS payee attribution, refund netting and original-payee inheritance for linked reversals/corrections; draft lookup is date-bounded (PR #92).
- [ ] Migrate Profit & Loss drill-down, ReportDrillDownDialog and remaining report drill-downs to validated GL reads; do not use raw voucher/SMS collections. PR #95 implements P&L and shared drilldown validated snapshots; await CI and merge.
- [ ] Every report row drills down to voucher and journal lines; P&L drill-down uses period ledger rows and excludes technical year-end closing entries.
- [x] Ledger Book supports CSV, PDF and Excel export from its report calculation (PR #84).
- [ ] Verify export parity for every other report; exports must reuse the exact screen calculation output and totals.
- [x] Financial reports use date-bounded journal-entry queries and load only vouchers referenced by validated entries; further pagination/aggregation remains to be assessed.
- [ ] Verify empty state, no-data state, large history and date-boundary behavior.

## D. SMS, UPI and transaction intelligence — P0/P1

- [x] SMS permission is optional; first-run setup explains each permission and can be skipped, while manual entry and statement import remain usable without SMS access.
- [ ] Permission education, allow/skip/retry and Android settings recovery.
- [ ] Import historical inbox by selected date range and show original full SMS before review.
- [ ] Classify financial transaction vs reminder, failed transaction, balance alert, mandate, marketing and non-financial message.
- [ ] Never silently post an ambiguous or informational SMS.
- [x] Completed automatic-debit SMS is retained for review; future due/scheduled reminders remain non-postable (PR #67).
- [x] Suggest cross-channel bank/UPI SMS duplicates; retain original messages and require explicit confirmation, with undo back to Pending Review (PR #69).
- [ ] Detect and resolve duplicates spanning bank SMS and imported bank-statement rows with linked evidence.
- [ ] Merchant/category rules are explicit, editable, directional and future-facing.
- [ ] Confidence suggestions show why a ledger/purpose was suggested; user confirms before posting.
- [ ] Bulk actions require confirmation and only combine compatible transaction types.
- [ ] Contra matcher conservatively matches both own accounts and posts exactly one transfer.
- [ ] Refund/reversal SMS must match the original transaction or enter a dedicated review workflow.
- [ ] Test sender variations, amount formats, dates, references, partial account numbers, false positives and duplicate clusters.

- [ ] Replace OpeningBalanceScreen's broad voucher/entry/line reads with a targeted opening-ledger query; retain transactional service validation.

## E. Bank accounts, statements and reconciliation — P1

- [ ] Bank account setup creates/reuses a correct bank ledger and maps last-four digits safely.
- [ ] Import CSV/statement with preview, column mapping, validation and batch audit trail.
- [ ] Re-import identifies duplicates without silently discarding rows.
- [x] Matching is explainable and supports manual unmatch; unmatching removes only the statement link and never changes or reverses the voucher (PR #79).
- [ ] Reconciliation shows statement balance, book balance, unmatched deposits/withdrawals and difference.
- [x] Reconciled items cannot be suggested for matching again; already-matched journal entries are excluded from all unmatched statement-row suggestions (PR #75).
- [x] Bank reconciliation selector shows active bank leaf ledgers under Savings/Current Bank groups or explicitly linked bank accounts; excludes cash and other assets (PR #81).
- [x] Users can unmatch a statement row without changing or reversing its posted voucher (PR #79).
- [ ] Bank balance dashboard uses posted ledger balances and labels imported/statement balances distinctly. Main-source audit found DashboardScreen currently calculates bank balances and recent activity from broad raw journal reads; next P0 is a validated, bounded Dashboard repository.
- [x] Credit-card outstanding summary now uses a transactionally consistent, integrity-validated posted-GL snapshot and surfaces quarantined-entry count (PR #76).
- [ ] Balance gap assistant explains likely causes without auto-adjusting books.

## F. Loans, credit cards, assets and commitments — P1

- [ ] Loan register: lender/person, liability/receivable ledger, principal outstanding, disbursement and recovery.
- [ ] EMI split: principal reduces liability; interest/charges go to expense; total equals bank movement.
- [ ] Multiple loans sharing one liability ledger require explicit loan/party selection.
- [ ] Credit card purchase posts expense/asset against card liability, not bank.
- [ ] Card bill settlement reduces card liability and bank; does not duplicate purchase expense.
- [x] Credit-card reminder schedules capture statement cycle day, next due date, total statement amount and optional minimum due; schedules never post payments automatically (PR #80).
- [ ] Add statement-by-statement history, link posted payment vouchers, allocate partial payments and reconcile remaining statement due.
- [ ] Personal asset register: acquisition, funding ledger, disposal and valuation history where appropriate.
- [ ] Budgets and recurring commitments are distinct from recurring-pattern analytics.
- [ ] Family members, expense allocations, contributions and settlements have explicit accounting treatment.

## G. App navigation, screens and usability — P1

- [ ] Audit every Home, Activity, Accounts, Reports and Settings destination against actual functionality.
- [ ] No dead, duplicate, misleading or generic report links.
- [ ] Clear quick actions for Expense, Income, Transfer, Loan, Card and Journal.
- [ ] Voucher history supports search, filters, detail, correction and reversal.
- [ ] SMS review, duplicates, pending items and errors are easy to find.
- [ ] Consistent design system, labels, number formatting, currency, spacing and hierarchy.
- [ ] Simple/Professional mode changes density only, never capability or access.
- [ ] Loading, empty, validation, success and failure states on every critical flow.
- [ ] Small-screen, landscape, large text, TalkBack and light/dark mode checks.
- [ ] No direct broad Room reads or accounting calculations inside Compose screens.

## H. Data architecture, migration and performance — P0/P1

- [ ] Repository/use-case/ViewModel boundaries for every feature.
- [ ] Room schema and migrations match current entities; remove stale documentation.
- [ ] Migration tests use representative fixtures from every supported starting version.
- [ ] Schema snapshots and foreign-key/index/unique constraints are verified.
- [ ] All money remains integer paise; overflow and rounding are tested.
- [ ] Add bounded queries and indexes based on measured query plans and history size.
- [ ] Avoid N+1 reads and full-table loads for filtered reports.
- [ ] Decide and document whether a clean test-database reset or schema redesign is actually needed.
- [ ] Keep golden fixture seed/reset tooling separate from production user data.

## I. Backup, security and privacy — P1

- [ ] Backup contains all required accounting and configuration data with schema/version metadata.
- [ ] Encrypted backup: correct password, wrong password, corruption, tampering and interrupted restore tests.
- [ ] Restore is transactional or recoverable; failed restore must not leave partial data.
- [ ] Verify backup/restore across app upgrades and schema changes.
- [ ] Explain PIN/biometric lock accurately; do not represent app lock as live database encryption.
- [ ] Protect sensitive data in logs, notifications and exported files.
- [ ] Review permissions, privacy policy and Play Data Safety declarations.
- [ ] Provide a visible integrity/audit screen with actionable findings.

## J. Delivery and release quality — P0

- [ ] Unit tests and Room/Robolectric tests pass on latest main.
- [x] Debug APK builds and is downloadable from GitHub Actions (main run #1105 artifact verified).
- [x] Signed release APK and Play Store AAB build and artifact verification pass (main run #1040 release artifact verified).
- [x] Latest main after PR #88 passed run #1135; debug APK, Room schema, signed release APK and Play Store AAB artifacts were uploaded.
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
- [x] PR #91 — Detailed Trial Balance uses ledger-code data from the shared financial report snapshot rather than querying Room directly from the screen; CI passed and merged.
- [x] PR #92 — Merchant Spending validated-GL repository/calculator refactor, date-bounded SMS payee lookup, refund netting and linked reversal/correction attribution; CI run #1159 passed and merged.
- [x] PR #87 — closed as superseded by PR #89 after its earlier implementation failed CI.

## Working rules

1. Do not mark a section complete merely because a screen or class exists.
2. Each PR must state scope, accounting impact, tests and user-visible outcome.
3. Never merge a failing or unverified accounting change.
4. If a requirement is blocked, record the blocker and a concrete next action here.
5. Update this tracker when a PR merges or acceptance evidence changes.
