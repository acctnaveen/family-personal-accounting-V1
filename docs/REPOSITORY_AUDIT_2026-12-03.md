# Repository Audit — 3 December 2026

## Scope and evidence
This is an initial source-tree and targeted-file audit of the current main baseline, not yet a line-by-line review of every Kotlin file or a real-device test. Evidence is from the main branch tree and targeted source reads at baseline commit 294a32d399d51b7e8d421f4728540a6737dbef6c.

## Confirmed strengths
- Kotlin, Jetpack Compose, Material 3, Navigation Compose, Room and coroutines are already in place.
- Source is separated into core, data, domain/accounting and feature packages.
- The data model already includes ledgers, vouchers, journal entries/lines, SMS drafts, bank statement rows, bank accounts, assets, budgets, family members, expense allocations, merchant rules and personal loan accounts.
- The accounting domain already has validators, posting, reversal/correction, opening-balance services, report calculators, bank import/matching/reconciliation, SMS parsing/classification/grouping and loan EMI calculation.
- Unit tests exist for accounting validation, posting, report calculation, SMS classification/grouping, bank matching/reconciliation, loan EMI, backup codecs and several DAO operations.
- Five primary navigation destinations are already present.
- Encrypted backup and PIN app-lock code are present.
- Financial report rules explicitly establish posted journal lines as the report source of truth.

## Confirmed gaps and risks

### 1. Migration and schema evidence
- Room database version is 10.
- AppDatabase defines migrations for selected version transitions; the complete supported migration path must be mapped before changing the schema.
- The checked-in repository tree did not contain android-app/app/schemas Room schema JSON snapshots, although KSP is configured to write schema output there.
- AppDatabaseMigrationTest currently creates a minimal version-8 test database and manually applies 8->9 and 9->10. It does not demonstrate every supported historical upgrade path or compare complete production schemas.
- Action: establish reproducible Room schema snapshots and migration tests from every supported release baseline. Do not raise Room version in the audit-only PR.

### 2. Reports catalogue
- ReportsHubScreen currently lists report entries and maps multiple entries to shared destinations.
- This does not automatically mean the underlying calculations are wrong, but each report needs an explicit route, date basis, filter contract, drill-down and export acceptance test.
- Action: create a report inventory and verify every report against FinancialReportCalculator and posted journal lines.

### 3. Navigation and UX
- The five-tab structure is already implemented. One tab is currently labelled Manage; the target product terminology is Accounts.
- OpeningBalanceScreen and PostedOpeningBalanceCorrectionScreen already exist. The improvement should focus on making opening balances discoverable from Accounts and ledger detail, not rebuilding the accounting capability.
- DashboardScreen is a large Compose file containing data loading, report calculations and UI concerns. Refactor only after identifying stable behaviour and test coverage.
- Action: audit composable size, repeated UI patterns, loading/error states, navigation routes and state ownership before broad UI edits.

### 4. Transaction intelligence
- TransactionIntelligenceEngine exists as a deterministic suggestion component and its unit test exists.
- SMS classifier, draft import, grouping and posting services also exist.
- A full call graph is still required to establish where TransactionIntelligenceEngine is invoked and whether its suggestions reach the review UI. Do not label it unused until all references and entry points are verified.
- Action: trace import -> classifier -> draft -> review -> posting -> statement matching; integrate suggestions only at a safe review boundary.

### 5. Security and permissions
- AppLockStore uses a salted PBKDF2-HMAC-SHA256 PIN hash and lockout logic. Its own code comment correctly says it is an app-access gate, not live database encryption.
- AndroidManifest.xml declares READ_SMS and RECEIVE_SMS and a broadcast receiver. Google Play restricted SMS permission eligibility and declaration requirements are a release gate; do not assume that target SDK compliance alone makes publication acceptable.
- Encrypted backup code exists, but physical-device round-trip, corrupted backup, wrong password, interruption and legacy restore acceptance remain required.
- Biometric support was not confirmed in the current dependency list; AndroidX Biometric must be evaluated before adding it.

### 6. Existing PR backlog
The repository currently has nine open PRs surfaced by GitHub search: #1, #2, #3, #4, #6, #7, #8, #9 and #15. They are not safe to merge as a batch:
- #1 overlaps Android 16/build and privacy work.
- #2/#3/#4 overlap backup, schedules, reports, bank matching and family features.
- #6/#7/#8/#9 overlap SMS classification, accounting rules, posting, reports and loan work.
- #15 touches opening-balance screens already present in main.
Some PRs are marked draft or non-mergeable. Inspect their diffs against main and selectively port only missing, tested changes. Close stale PRs only after confirming their changes are already integrated or intentionally superseded.

## Initial implementation order
1. Complete the source/call-graph/migration/report audit.
2. Establish migration schema snapshots and historical migration tests.
3. Fix accounting/report correctness findings.
4. Build a consistent UI design system and improve the five existing destinations.
5. Complete per-report routing and drill-down.
6. Connect transaction intelligence to SMS/bank review with explicit confirmation.
7. Complete only the missing personal finance modules.
8. Strengthen biometric, backup, permissions, performance and accessibility.
9. Run complete CI and physical-device acceptance.

## Explicit non-goals
No business sales, purchases, inventory, GST, suppliers/customers, payroll, business invoicing or cloud sync requirement. No destructive database reset. No automatic posting of ambiguous transactions.