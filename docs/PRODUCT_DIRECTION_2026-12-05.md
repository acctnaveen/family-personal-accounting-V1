# Product Direction — Quality-First Rebuild Programme (5 December 2026)

## Owner-approved development policy — controlling rule

The approved direction is to rebuild and correct the entire Family & Personal Accounting application. Existing implementation that is already correct should be retained; weak, incomplete or incorrect parts should be redesigned and replaced in controlled, tested batches.

**Final owner decision: current testing data is disposable and does not need to be preserved.** The application has not launched on the Play Store and is still in testing. We may clear/reset the current test database, replace the schema, remove obsolete test records, and rebuild the data model where this improves the final product. Do not let legacy test data or compatibility with old test builds constrain accounting correctness or architecture.

**Production-data rule for the future:** before the first public release, establish the final stable database baseline. From the first public release onward, every upgrade must preserve real user data through tested Room migrations and reliable backup/restore. This future production obligation does not apply to the current disposable test database.

Engineering rules:
- Preserve sound completed functionality; do not rewrite it without evidence of a defect or a clear architectural benefit.
- Replace incorrect accounting logic rather than carrying it forward.
- Keep changes in reviewable feature branches and PRs; do not commit unfinished work directly to `main`.
- Run relevant unit, migration, integration and build checks; merge only after required checks pass.
- Never claim device acceptance, data safety, accounting correctness or release readiness without the corresponding evidence.
- Maintain a durable tracker/handover so work can resume without asking the owner to repeat requirements.

## Product boundary

Build a polished Android application for personal and family accounting only. Business sales, purchases, inventory, GST, payroll, supplier/customer management and business invoicing remain out of scope.

## Product outcome

The app should make accurate personal accounting understandable and low-friction for a non-accountant while preserving professional double-entry accounting accuracy. Use one unified workspace with progressive disclosure, guided entry and accountant-grade detail; do not split capabilities or navigation into Simple/Professional modes. Users should be able to enter or review a transaction quickly, understand the debit/credit effect, find every ledger and opening balance, trace reports to vouchers, and reconcile cash/bank/loan/card balances.

## Target architecture

1. Presentation: Material 3 Compose screens, reusable components, ViewModel-owned state, accessibility and loading/error/empty states. Screens must not own accounting calculations or issue broad database reads directly.
2. Application: ViewModels/use cases orchestrating user actions, imports, confirmation and report requests.
3. Domain: Pure Kotlin accounting rules, money arithmetic, voucher validation/posting, reconciliation, financial-year handling, classification and report calculators.
4. Data: Room entities/DAOs, repositories, migrations, indexes and backup codecs. All posting must cross one validated transactional boundary.
5. Automation: Import → parse → classify → duplicate detection → match → suggestions (including saved recurring schedules and ledger links) → preview → user confirmation → post → reconcile. A selected schedule advances only after the linked voucher posts successfully. No ambiguous or informational event is silently posted.
6. Quality: Deterministic fixtures, unit tests, migration/schema tests where applicable, UI tests for critical journeys, CI, performance profiling and documented physical-device acceptance.

## Accounting correctness requirements

- Store money as integer paise; use checked arithmetic and explicit rounding policies.
- Every posted journal entry has at least two valid lines; each line has exactly one positive debit or credit; total debit equals total credit and is non-zero.
- Posting uses active postable leaf ledgers and is atomic/idempotent.
- Own-account transfers do not become income or expense.
- Loan principal is liability/asset movement, not income/expense; interest is separately classified.
- Credit-card purchase and card-bill settlement must not double-count expense.
- Refunds, reversals, corrections and opening balances must have explicit accounting treatment.
- Trial Balance must balance; Balance Sheet must satisfy assets = liabilities + equity; P&L period and balance-sheet cumulative date bases must be explicit.
- Every report must drill down to the journal lines and vouchers that produced it; exports and on-screen totals must share one calculation result.

## UX outcomes

- Five primary areas remain Home, Activity, Accounts, Reports and Settings unless usability evidence supports a change.
- Expense, income, transfer, loan, card and journal entry flows must be clear and short.
- Search and create ledgers inline without losing the in-progress voucher.
- Opening balances must be obvious, date-aware and editable through a clear correction workflow.
- Reports must be individually discoverable, not hidden behind a generic combined screen.
- Ledger statements use Date | Voucher No. | Particulars | Dr | Cr | Running Balance, with opening/period/closing totals and export.
- Permission onboarding explains why each permission is needed and allows later grant/skip/retry through Android system settings where applicable. SMS access remains optional; manual entry and statement import remain usable without it.
- Use one consistent workspace, not separate Simple/Professional modes. Keep advanced accounting detail discoverable through progressive disclosure without hiding ledgers, vouchers or reports.

## Owner-required report and history contract

Every posted transaction history and every transaction-level report drill-down must use exactly this column order:

`Date | Voucher No. | Particulars | Dr | Cr | Running Balance`

This applies consistently to Voucher History, Opening Balance History, Day Book, Ledger Book, Ledger Statement, Cash Book, Bank Book, Expense Analysis transaction details, and transaction drill-downs opened from financial statements and other reports. The same six columns must be used in Excel exports for these histories. Running balances must be calculated from integrity-validated posted journal lines in chronological posting order, per ledger, then displayed in the selected screen order.

Every report and history destination must provide an Excel (.xlsx) export. Summary reports such as Profit & Loss, Balance Sheet, Trial Balance, Cash Flow, budgets, family allocations, merchant summaries, assets, loans and reconciliation keep meaningful summary-specific columns and totals; their transaction drill-downs use the six-column ledger contract. Exported numbers must be numeric Excel cells where applicable and must match the visible filtered report calculation. Do not fabricate voucher numbers or running balances for summary-only rows.

## Delivery method

Use small coherent commits and reviewable PRs on top of main. Integrate completed work only after CI passes. Existing feature branches are reference material, not automatic merge candidates. Prefer a unified vertical slice with tests over parallel overlapping feature branches. The final release requires explicit acceptance evidence; CI alone does not prove device UX, permission flows, data correctness or Play policy approval.

## Work programme

1. Baseline architecture, accounting and feature audit.
2. Establish golden accounting fixtures and quality gates.
3. Refactor accounting domain and one transactional posting boundary.
4. Rebuild data/repository boundaries and decide whether schema redesign is needed.
5. Complete voucher entry and ledger/COA/opening balance UX.
6. Complete reports, drill-down, date semantics and exports.
7. Complete SMS/bank import, duplicate matching and permission onboarding.
8. Complete loans, cards, recurring commitments, assets, budgets and family workflows based on defined accounting treatment.
9. Accessibility, performance, security, backup/restore and privacy review.
10. Full regression, device acceptance and release.

## Explicit exclusions

No business accounting features. No automatic posting of ambiguous SMS/bank events. No unsupported promise of AI/cloud automation that cannot run reliably on-device or without a disclosed external service.
