# Repository Baseline Audit — 5 December 2026

Repository: acctnaveen/family-personal-accounting-V1  
Audited branch: main  
Audited commit: c025bc0dc42dbe77b9001358d6ef90999be4d243  
Audit type: source inventory and focused architecture review; not a full line-by-line certification.

## Repository/build baseline

- Kotlin Android application, Compose UI, Room persistence, Gradle 8.11.1, Java 17, compile/target SDK 36, min SDK 26.
- Main had successful GitHub Actions builds through run #1095 after the accounting, SMS and reconciliation fixes; the current post-PR #80/#81 main build must also pass before device validation.
- Room database is now version 16 (PR #80 adds optional credit-card minimum-due metadata), not version 10 or 15. Some older committed documentation may still describe version 10/15 and the 3 December baseline; update those documents before using them as current instructions.
- Migration objects 1→2 through 15→16 are present. The migration test exercises starting versions 1–15 to version 16 and checks core ledger/voucher/journal rows plus the new financial-schedule minimum-due column.
- CI run #1007 for PR #55 was still running unit tests at audit time; it must not be described as passed.
- PR #55 is 8 commits ahead of main, 0 behind, and changes five files: Expense Analysis, Ledger Book, inline ledger picker, Reports Hub and Quick Entry.

## Main source inventory

### Core / navigation / security
- Application and activity entry points.
- Five primary navigation destinations: Home, Activity, Accounts, Reports, Settings.
- PIN app-lock store/screen and biometric-related implementation.
- Shared Material 3 finance components and theme.

### Data / persistence
- Room entities and DAOs for ledgers, vouchers, journal entries/lines, SMS drafts, bank statements/accounts, assets, budgets, family members/allocations, merchant rules, personal loans and financial years/schedules.
- Backup codecs, encryption codec, backup repository, financial-year normalizer and restore recovery store.
- Database integrity auditor and migration chain.

### Domain/accounting
- Accounting rules/validator, chart-of-accounts seeder, ledger hierarchy, opening-balance service/correction, voucher posting/correction/reversal, numbering and posting metadata.
- Financial report, cash-flow, bank-balance, reconciliation and financial-year calculators/services.
- SMS parser/classifier/grouping/contra matching/import and transaction intelligence.
- Loan EMI and merchant-category rule services.

### Features
- Home dashboard.
- Accounts: chart/ledger creation, opening balances, banking, bank statement import/matching/reconciliation, assets, family and loans/cards.
- Activity: quick entry, SMS review, voucher history.
- Reports: financial statements, trial balance, spending, merchant, family, budget, recurring patterns, voucher register, ledger statement, reconciliation, assets and loans.
- Settings: app lock, SMS import, backup and preferences.

### Automated tests
- Domain tests for accounting rules, validators, financial reports, cash flow, bank calculations/reconciliation, SMS parsing/classification/grouping, voucher correction/reversal and loan EMI.
- Room DAO, database migration and integrity-auditor tests.
- Backup codec/encryption and app-lock tests.
- Current migration test builds a version-1 fixture and applies migration prefixes to simulate all starting versions. Expand with richer version-specific fixtures and schema snapshot verification.

## Findings requiring implementation or verification

### P0 — Accounting and data correctness
1. Verify all voucher flows use the same transactional VoucherPostingService and cannot bypass active/postable-ledger validation.
2. Add deterministic end-to-end fixtures covering payment, receipt, contra, journal, expense, income, opening balances, correction/reversal, loan principal/interest, card purchase/payment, refund and asset acquisition/disposal.
3. Verify report date semantics, refund/reversal handling, balance-sheet accumulated profit, and reconciliation against independently calculated expected values.
4. Verify idempotency and duplicate handling across SMS, UPI and bank-statement sources.

### P1 — Architecture and performance
1. PR #55 adds report Composables that access DatabaseProvider/DAOs directly and load broad collections (all ledgers, vouchers, journal entries and journal lines). This bypasses the repository/ViewModel boundary and risks repeated full-history reads as data grows. Move queries/calculations behind repositories/use cases and add bounded SQL queries/indexes.
2. PR #55 adds no test files. Add unit tests for expense classification, reversal exclusion, date boundaries, payment-vs-expense totals, ledger-book opening/running/closing balances, account subtype filtering and empty-ledger behaviour.
3. Reconcile Expense Analysis definitions with accounting semantics: a debit to a liability ledger is not automatically a merchant payment; merchant attribution must not rely solely on liability type or narration heuristics.
4. Ensure ledger book ordering is deterministic for legacy rows with null postingSequence and same-date entries. Verify opening balance normal-side presentation for asset, liability, equity, income and expense ledgers.
5. Review Compose screen size/state handling and export parity; do not place large unbounded histories in scrollable composables.

### P1 — User experience
1. Review all navigation destinations and report catalogue against the actual implemented screen. No report label should lead to an unrelated or generic destination without the selected report being focused.
2. Make ledger creation, opening balances, voucher correction, pending SMS, duplicate review, bank reconciliation and backup/restore discoverable.
3. Verify small-screen layout, text scaling, accessibility semantics and light/dark themes.

### P1 — Permissions / privacy
1. SMS permission is sensitive and may be denied. App must remain useful without it; explain the purpose, request in context, support retry and link to app settings when permanently denied.
2. Validate manifest declarations, privacy policy, Data Safety and Play Console eligibility separately from build success.
3. Distinguish PIN/biometric access control from encryption of the live Room database. Test encrypted backup restore, wrong password and corrupted backup.

### P2 — Product completeness
- Credit-card statement-cycle/due-date/payment workflow needs a full audit.
- Recurring-pattern report is not a recurring commitments scheduler.
- Family expense allocations are not necessarily family contributions/settlements.
- Personal assets register is not a full net-worth/valuation history.
- Add these only after defining accounting treatment and user flows.

## PR #55 focused review

Proposed additions:
- Expense Analysis with date and merchant filtering, CSV export, expense vs payment tabs.
- Cash Book, Bank Book and Ledger Book with opening/period/running balances.
- Searchable inline ledger creation in Quick Entry.

Review status:
- Functional scope is useful and aligned with the product.
- Do not merge solely because it is open or mergeable.
- Current CI run #1007 was in progress at audit time.
- The three new screens/components require automated tests and architecture review.
- Verify date filter validation, export parity, reversal treatment, large-data performance, account type restrictions and ledger balance normal-side display.
