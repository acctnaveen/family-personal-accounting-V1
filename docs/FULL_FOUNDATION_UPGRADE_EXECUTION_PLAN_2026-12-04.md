# Full Foundation Upgrade — Execution Plan
Date: 2026-12-04
Base: main at 9f7dc68f1813d13822efaefc43d8519be2134a12
Branch: upgrade/full-foundation-hardening-2026-12-04

## Operating rules
- Keep the existing Kotlin + Jetpack Compose + Room architecture; no rewrite and no dependency injection framework added just for fashion.
- Personal/family accounting only. Do not add business inventory, sales, purchase, GST or receivables/payables workflows.
- Preserve all existing user data. No destructive migration, destructive fallback, or automatic posting.
- All money remains integer paise. All journal posting remains transactional and double-entry.
- SMS remains review-first. Ignore non-transaction reminders; retain original message only for identified transactions or explicitly opted-in quarantine.
- Implement on this branch, run CI, review migration and restore behavior, then merge only after checks pass.

## Baseline verified
- Room database version 10 with explicit migrations 1→10.
- Existing encrypted backup codec and transactional restore; live Room database is not currently SQLCipher-encrypted.
- Existing voucher reversal, SMS draft review/fingerprint, bank statement import/reconciliation and core financial reports.
- Existing JVM/Robolectric tests and GitHub Actions build.
- Main commit 9f7dc68f1813d13822efaefc43d8519be2134a12 has a successful push workflow run #968 (run 47344364564).
- Release signing and physical-device upgrade testing are not implied by that CI result.

## Phase 1 — Accounting integrity
1. Add a non-destructive database integrity audit for orphan journal entries, orphan journal lines, invalid ledger references, duplicate voucher numbers, invalid debit/credit rows and unbalanced journal entries.
2. Report existing defects before adding constraints; never silently delete or rewrite historical records.
3. Add Room indices for journal entry voucherId and journal line entryId/ledgerId after schema review.
4. Add voucher-number uniqueness only after duplicate audit and a deterministic, user-visible remediation for any collision. Do not make migration fail on legacy duplicates.
5. Add explicit cash/cash-equivalent classification to ledger create/edit UI and migration; use it in cash-flow reports. Existing accounts receive a conservative one-time suggested classification and remain editable.
6. Add migration tests from every supported historical version, populated data preservation tests, journal integrity tests and cash-flow reconciliation tests.

Acceptance: all existing data survives upgrades; no orphan/duplicate rows are hidden; every posted journal balances; cash-flow report reconciles to the selected cash-equivalent ledgers.

## Phase 2 — SMS intelligence
1. Introduce parser version metadata and a privacy-controlled quarantine for unclassified messages; default retention off or short, and never retain unrelated personal SMS indiscriminately.
2. Preserve exact original text for transaction drafts; redact account identifiers beyond last four digits in derived metadata.
3. Add anonymized fixtures for major Indian bank sender formats and parser regression tests.
4. Improve cross-channel deduplication (SMS/UPI/bank statement) with conservative matching and explainable match reasons.
5. Reprocessing must be preview-only and must not create vouchers or mutate posted history.

Acceptance: reminders/card due/EMI alerts do not become vouchers; one real transaction does not create duplicate drafts; replay is opt-in and review-first.

## Phase 3 — Data safety
1. Document and test the threat model before selecting live DB encryption. Evaluate SQLCipher compatibility, Android backup/restore, key lifecycle, app upgrades, and recovery on a clean install.
2. Do not enable SQLCipher without a tested, recoverable migration path from existing plaintext databases.
3. Add scheduled encrypted backup only after the user chooses destination, frequency and retention. Use WorkManager constraints and visible last-success/error state.
4. Add backup integrity metadata/checksum, restore preview, and a pre-restore recovery copy.
5. Test restore against populated databases and legacy backup formats.

Acceptance: interrupted backup/restore cannot leave a partial database; invalid password/corrupt backup leaves current data untouched; recovery copy is available before replacement.

## Phase 4 — Reports
1. Add XLSX export with a supported spreadsheet library and explicit totals/formatting.
2. Add report builder from existing trusted report calculators; do not duplicate accounting logic in UI.
3. Add period comparison and budget-vs-actual with drill-down to ledger and voucher.
4. Keep report outputs in paise internally and format INR only at presentation/export boundaries.

Acceptance: Trial Balance balances; Balance Sheet balances; P&L maps to ledger normal balances; cash-flow reconciles; exports match on-screen totals for the same date range.

## Phase 5 — Automation
1. Recurring transaction templates create drafts, never silently post by default.
2. Reminders are distinct from transaction records.
3. Scheduled encrypted backup follows Phase 3 consent and retention rules.
4. Reusable voucher templates validate active leaf ledgers and balanced totals.
5. Home-screen widget exposes only user-selected totals and respects app lock/privacy settings.

Acceptance: automation is idempotent, cancellable, timezone-safe and cannot create duplicate or unbalanced vouchers.

## Phase 6 — Professional quality
1. Compose UI tests for key flows: opening balances, ledger create/edit, voucher entry, SMS review, reports, backup/restore.
2. Instrumented Room migration and populated restore tests on supported Android API levels.
3. Macrobenchmark and Baseline Profile for cold start, dashboard, ledger list and report rendering.
4. Accessibility: semantics, touch targets, contrast, large font and TalkBack checks.
5. Release signing/upgrade checklist, APK/AAB validation and install-over-existing-version testing.

Acceptance: CI green; no known migration/data-loss defects; signed release artifact verified; physical-device smoke test recorded.

## Delivery and merge policy
This is one coordinated upgrade program but must be delivered in dependency-ordered, reviewable commits. Schema changes precede dependent UI/report changes; encryption follows restore tests; automation follows data-safety controls. Merge to main only after CI and review. Any item requiring Play signing credentials or a physical device is marked pending until actually verified.
