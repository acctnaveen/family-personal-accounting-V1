# Continuous Project Handover — Family & Personal Accounting

Last updated: 5 December 2026
Repository: https://github.com/acctnaveen/family-personal-accounting-V1
Primary branch: `main`
Master source of truth: `docs/MASTER_IMPLEMENTATION_TRACKER.md`
Product direction: `docs/PRODUCT_DIRECTION_2026-12-05.md`

## Why this file exists

This file is the restart point for any later ChatGPT session. Read this file and the master tracker first, then inspect live GitHub state. The owner should not need to re-explain product scope, requirements, accepted decisions or the last engineering checkpoint.

## Owner's product intent and working expectations

- Build a high-quality, polished Android app for personal and family accounting, not business accounting.
- Keep the app easy for a non-accountant: clear everyday words, short guided workflows, visible next actions, useful defaults and understandable explanations. Professional accounting detail (Dr/Cr, ledgers, vouchers, reports) must remain available without overwhelming simple users.
- The app should feel reliable, fast, modern, uncluttered and consistent. It should make it easy to add/review transactions, understand where money went, see bank/cash/loan/card balances, trace a report to its source voucher, and correct mistakes safely.
- Main product areas: Home, Activity, Accounts, Reports and Settings. Do not add business sales/purchase, inventory, GST, payroll, supplier/customer or invoicing features.
- User wants the assistant to take initiative, inspect the repository, decide the best engineering sequence, execute coherent batches and avoid repeatedly asking the owner to restate already-recorded requirements.
- Do not stop after producing a plan. Make code/document changes, test, integrate and record the exact next action.
- Use GitHub as the durable project memory. Every substantial session must update this handover and the master tracker with commit/PR/CI status and next steps.
- Do not claim continuous background connectivity. When a session ends, leave a complete handover so another session can resume.

## Product and UX acceptance principles

1. A normal user should be able to record an expense or income with minimal typing; advanced ledger controls are available when needed.
2. Every automatic suggestion explains why it was made and remains a suggestion until the user confirms.
3. Show original SMS/statement evidence before posting; clearly distinguish completed transactions from reminders, failures, balance alerts and marketing.
4. Before posting, show the exact debit ledger, credit ledger, amount and voucher type that will be saved. The preview and persisted posting must use the same posting plan.
5. Never silently create, post, discard, merge or reverse uncertain transactions.
6. Own-account transfers, loan principal and card settlements must not inflate income/expense. Interest/fees and refunds must be classified correctly.
7. Reports must be understandable at summary level and traceable to voucher, journal entry and ledger lines. On-screen totals and exports must share the same calculator.
8. Use clear empty/loading/error/success states, Indian date/currency conventions, searchable ledgers, accessible text and responsive layouts.
9. Keep the app offline-first. Explain optional permissions in plain language and allow skip/later/retry where Android permits.
10. Use clear privacy/security language. PIN/biometric lock is not the same as database encryption.

## Current verified development checkpoint

- Main branch baseline at this continuity checkpoint: `357f1b89e31698906f498f11a240aa5215426e8d`; main CI run #1160 passed, including debug APK and signed APK/AAB build and artifact verification.
- PR #89: merged; Expense Analysis now uses validated posted-ledger calculations with refund/reversal handling and exclusions. CI passed after rerunning a transient dependency/network failure.
- PR #91: merged; Detailed Trial Balance consumes ledger code from the shared financial report snapshot rather than querying the database directly from the screen. CI passed.
- PR #92: merged; Merchant Spending now uses a repository + pure calculator path. It attributes confirmed merchant SMS metadata only to validated posted expense movements, nets confirmed refunds, inherits payee attribution for linked reversals/corrections, excludes transfers/loans/card settlements/unknown purposes, uses Indian FY timezone boundaries, bounds SMS draft lookup by posted entry date range, and reports quarantined invalid journal groups. CI run #1159 (run ID 47499850971) passed.
- PR #92: https://github.com/acctnaveen/family-personal-accounting-V1/pull/92
- PR #92 CI: https://github.com/acctnaveen/family-personal-accounting-V1/actions/runs/47499850971
- PR #94 is the current open documentation/continuity handover PR; its current CI run #1161 passed.
- PR #95 is open and under CI: https://github.com/acctnaveen/family-personal-accounting-V1/pull/95 (run #1163, run ID 47500753201). It refactors Profit & Loss and shared Report Drill Down to use integrity-validated GL snapshots, applies Asia/Kolkata FY boundaries, bounds source metadata queries, and displays integrity warnings. Do not merge until the latest head CI passes.

## Immediate next actions

1. Verify PR #95 latest CI run #1163. Fix failures from compiler/test logs; merge only after full CI and release artifact checks pass.
2. Merge PR #94 after its updated documentation CI passes; it is the durable restart/handover source.
3. Main-source audit found a high-priority Dashboard issue: DashboardScreen reads every voucher, journal entry and journal line directly, then calculates bank balances/reconciliation comparisons/recent activity from raw lines. Move this into a bounded, single-snapshot repository using validated posted GL lines; keep pending SMS counts separate from accounting balances. This is the next P0 vertical slice after PR #95.
4. OpeningBalanceScreen still loads all vouchers, entries and lines to determine which ledgers already received opening balances. Replace this with a targeted DAO/repository query and transactional service validation; keep the UI check advisory only.
5. BankReconciliationScreen loads journal entries/lines/vouchers directly. Audit whether all those rows are integrity-validated before they affect book balance; move to a validated repository and add malformed-entry quarantine tests.
6. SmsReviewScreen uses posted SMS drafts plus broad journal-entry/line reads for merchant/category learning. Verify that only confirmed and integrity-validated posted movements train suggestions, and bound the lookup by relevant dates/vouchers.
7. Continue report architecture cleanup for Ledger Book, Day Book, Cash Book, Bank Book and Reports screen; check direct DAO reads, duplicated calculations, unbounded queries and export parity.
8. Complete Chart of Accounts / account-group / normal Dr-Cr rules and opening-balance correction history with tests.
9. Continue SMS and bank-statement workflow: permission education/recovery, historical date-range import, transaction-vs-reminder classification, duplicate evidence across SMS and statement rows, explainable ledger suggestions, exact posting preview, conservative Contra and undo.
10. Finish loan/card statement workflows, asset/family flows and recurring commitments only after accounting treatment is defined.
11. Complete schema snapshots, populated migration tests, backup/restore integrity, privacy/security and performance review.
12. Run full CI and release build; then record physical-device acceptance as a separate owner action. Do not claim a phone install/test was performed unless evidence is supplied.

## Engineering guardrails

- Prefer one coherent branch/PR per vertical slice; avoid merging stale divergent feature branches without a fresh diff and architecture review.
- Keep accounting calculations in pure Kotlin domain calculators and database reads behind repositories/use cases.
- Every posted amount is integer paise; posting remains balanced, atomic and idempotent.
- Never auto-post ambiguous SMS/statement events.
- Preserve accounting evidence and use explicit corrections/reversals; test-data reset is allowed only when a documented engineering reason justifies it, never as a shortcut.
- Do not add a new Room table/schema migration unless a defined user workflow requires it.
- Every report must use validated posted journal lines, explicit date semantics and a shared calculation source for UI/export.
- CI success is necessary but not sufficient for physical-device UX, migration/restore, Play policy or owner acceptance.

## How to resume in a new chat

Start by reading this file and `docs/MASTER_IMPLEMENTATION_TRACKER.md`. Then query GitHub live for:
- main HEAD SHA
- open pull requests
- latest workflow runs and job status
- merged PRs since the last update

Continue at the first unchecked immediate next action. Do not ask the owner to repeat the app requirements unless a genuinely new product decision is required.
