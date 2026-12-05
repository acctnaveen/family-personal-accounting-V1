# Product Direction — Quality-First Rebuild Programme (5 December 2026)

## Owner-approved development policy

The owner has explicitly confirmed that the application is currently used for testing and that preservation of existing vouchers, ledgers, opening balances, SMS records, backups, or database compatibility is not a mandatory constraint during this development phase. The owner authorizes broad changes, including replacing accounting logic, redesigning the Room schema, changing navigation and UI, removing obsolete code, and resetting test data where genuinely necessary to deliver a substantially better product.

This authorization changes the product priority; it is not an instruction to destroy data indiscriminately. Engineering decisions must be evidence-led:
- Prefer a clean, coherent architecture over preserving weak legacy implementation.
- Do not retain incorrect accounting logic merely for backward compatibility.
- A database reset or destructive migration may be used only when a documented redesign requires it and the test/release workflow makes the impact explicit.
- Keep a reproducible test dataset and automated regression coverage so resets never become a substitute for proper engineering.
- Never claim that a change, build, test, device check, or release is complete without evidence.

## Product boundary

Build a polished Android application for personal and family accounting only. Business sales, purchases, inventory, GST, payroll, supplier/customer management and business invoicing remain out of scope.

## Product outcome

The app should make accurate personal accounting understandable and low-friction for a non-accountant while retaining a professional accounting mode. Users should be able to enter or review a transaction quickly, understand the debit/credit effect, find every ledger and opening balance, trace reports to vouchers, and reconcile cash/bank/loan/card balances.

## Target architecture

1. Presentation: Material 3 Compose screens, reusable components, ViewModel-owned state, accessibility and loading/error/empty states. Screens must not own accounting calculations or issue broad database reads directly.
2. Application: ViewModels/use cases orchestrating user actions, imports, confirmation and report requests.
3. Domain: Pure Kotlin accounting rules, money arithmetic, voucher validation/posting, reconciliation, financial-year handling, classification and report calculators.
4. Data: Room entities/DAOs, repositories, migrations, indexes and backup codecs. All posting must cross one validated transactional boundary.
5. Automation: Import → parse → classify → duplicate detection → match → suggestions → preview → user confirmation → post → reconcile. No ambiguous or informational event is silently posted.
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
- Simple and Professional modes may change presentation density, not accounting capability or data access.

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
