# Deep Product and Engineering Audit — 5 December 2026

Repository: `acctnaveen/family-personal-accounting-V1`  
Audited baseline: `main` after PR #110, merge commit `4b7d9b2fb1a8a2411d6314c5d9e6592c42cc41d2`  
Audit approach: repository tree, product/architecture documents, posting services, Room entities/DAOs/migrations, report repositories, Compose screens, tests and latest main CI. This is a source-level audit; it is not a physical-device or populated-ledger certification.

## Current baseline

- Native Android app: Kotlin, Jetpack Compose, Material 3, Room/SQLite, coroutines/Flow; offline-first.
- Main product scope is personal and family accounting only. Business sales/purchases, inventory, GST, payroll and supplier/customer workflows remain excluded.
- Room database version 17; forward migrations 1→17 are registered.
- Double-entry journals use integer paise; the canonical posting service validates balanced non-zero entries, active postable leaf ledgers, voucher numbers and posting sequence inside a Room transaction.
- Main CI run #1278 completed successfully after PR #110, including unit tests, debug APK, Room schema artifact, signed release APK/AAB and release-artifact verification.
- PR #110 is merged. It standardizes transaction-history/export columns and integrates credit-card statements, payment allocations and statement-date variance.
- The current project has no Play Store launch; test data is disposable. Before first public release, freeze the schema and require tested migrations and backup/restore for real user data.

## Owner-required invariant

Every posted transaction history and every transaction-level drill-down must display and export exactly:

`Date | Voucher No. | Particulars | Dr | Cr | Running Balance`

For a voucher containing several ledgers, every row's Particulars must identify the ledger whose running balance is shown, plus the counterpart/narration. A ledger-specific report calculates balance for that ledger. A multi-ledger voucher detail shows one row per posted journal line and each line's ledger-specific running balance.

## Findings by priority

### P0 — Voucher posting and immediate feedback

1. **Post-success detail was missing.** Quick Entry and Manual Voucher showed a success message and cleared the form; they did not open the posted voucher in the owner's required six-column format.
2. **History row action was misleading.** Tapping a Voucher History row triggered reversal confirmation rather than opening the voucher. Detail inspection and reversal must be separate actions.
3. **Global history balance context was ambiguous.** The global voucher history calculated running balance per ledger, but the Particulars text did not identify the current ledger.
4. **Manual voucher date conversion was inconsistent.** Manual entry used the device system timezone while the product accounting timezone is Asia/Kolkata.
5. **Posting boundary did not require voucherDate and journal postingDate to match.** This could create conflicting dates in voucher views and ledger reports.

The current follow-up branch implements a single app-shell observer for committed journal-entry sequences, a reusable posted-voucher detail receipt, separate history detail/reversal actions, explicit current-ledger particulars, a compact table width, India-timezone manual dates, and a same-date posting invariant. The observer is intentionally after-commit: it watches Room journal-entry invalidations and loads only entries with a posting sequence newer than the app's startup checkpoint. CI and device validation are still required.

### P0/P1 — Accounting completeness and controls

- Canonical posting is a strong foundation, but a full deterministic integration matrix is still needed for Payment, Receipt, Contra, Journal, Quick Entry, SMS/draft, loan principal/interest, card purchase/settlement, refund, opening balance, correction, reversal, asset acquisition/disposal and year-end close.
- Cross-source idempotency is not yet proven end-to-end across SMS, UPI, imported statements and manual entry. Draft fingerprints and matching suggestions exist, but a single persisted financial-event identity/claim boundary would make concurrent imports safer.
- Refund/reversal evidence still needs an explicit link to the original transaction or a dedicated review workflow.
- Opening-balance correction and repeated/concurrent submission need populated-book acceptance.
- Personal asset acquisition, funding, disposal and valuation history remain incomplete.
- Family contributions, member balances and settlement accounting remain incomplete.
- Recurring commitments need editable templates and confirmed payment matching; reminders must never auto-post.

### P1 — Reporting

- PR #110 delivers the shared six-column history component and Excel export foundation.
- The common table previously occupied 1005 dp; this follow-up reduces it to 780 dp, but the horizontal-scroll experience still needs physical-phone verification and may need a compact adaptive presentation.
- Voucher History loads the validated posted-ledger snapshot and has no complete search/date/ledger filter experience yet.
- Report drill-down calculates cumulative balances by loading all validated history through the report end date. This is correct for historical running balances but can become expensive as data grows.
- Financial statements and dashboard balances also process broad validated journal history. Move expensive aggregation to bounded/indexed SQL or a tested report-query layer; avoid full-history work on every recomposition.
- Every report needs a separate row-for-row screen/export parity test using the same filtered calculation result.
- Independently reconcile Trial Balance, Balance Sheet (including accumulated surplus), P&L period basis, Cash Flow, card statements and bank reconciliation against known expected books.
- Add or verify Net Worth, Opening Balance Register and Family Settlement reports where the underlying accounting models are complete. Do not add summary reports that cannot be reconciled to posted journal lines.

### P1 — Database and data architecture

- Room version 17 and migration chain 1→17 are present; migration and schema artifacts are produced by CI.
- Core `JournalLineEntity` has no declared Room indices; `JournalEntryEntity` has posting-sequence/FY/correction indices but the main date/voucher access paths need review. Add measured indexes for entryId, ledgerId, postingDate and voucherId where query plans justify them.
- Core voucher/journal entities do not declare Room foreign-key relationships. The read-only integrity auditor detects orphans, but database-level referential constraints should prevent new invalid relationships.
- Voucher number uniqueness is checked inside the posting transaction but is not a declared unique Room index. Add a unique database constraint after an integrity preflight.
- Room schema export is enabled and CI uploads snapshots, but schema snapshots are not currently checked into the repository tree. Commit versioned schema JSON so changes are reviewable.
- Migration tests need richer fixtures from every supported starting version, not only a minimal seed fixture. Include representative vouchers, journal lines, opening balances, bank matches, drafts, loans, schedules, card statements and backup compatibility.
- Keep integer paise and checked arithmetic. Never store a calculated running balance as a second source of truth unless a rebuild/reconciliation strategy exists.
- Add bounded/paginated history queries and measure query plans before large datasets are used.

### P1 — Application architecture and maintainability

- The target documentation describes Presentation → Application → Domain → Data boundaries, but several Compose screens still obtain `DatabaseProvider` and DAOs directly and perform orchestration/calculation inside composables.
- Only a small ViewModel foundation exists; feature state should move to ViewModels/use cases with repository interfaces.
- Create shared posting, report-filter, loading/error/empty and export state models. Avoid multiple screens independently reconstructing the same accounting result.
- Keep one canonical posting boundary and one validated report snapshot/calculation path. No screen should calculate balances from SMS drafts or imported statement rows.

### P1 — App appearance and user workflow

- Five primary destinations—Home, Activity, Accounts, Reports and Settings—are a sound navigation foundation.
- Simple/Professional mode exists, but must be tested to ensure it changes presentation density only.
- Quick Entry is useful for simple expense/income/transfer/card-payment journeys. Manual Journal/Payment/Receipt/Contra entry remains an accounting-oriented form and needs a clearer preview/validation step for non-accountants.
- The current visual system is a basic Material 3 foundation with light/dark palettes and shared components; it is not yet a fully audited design system.
- Standardize date pickers, amount entry, INR formatting, voucher status labels, empty/error states, touch targets, search/filter placement and accessibility semantics.
- Dashboard should prioritize book balances, monthly income/expense/surplus, net worth, pending reviews, reconciliation gaps and recent posted vouchers. Clearly distinguish book balance from SMS/statement-reported balance.
- Voucher detail should be a consistent receipt immediately after every committed post, including posts from SMS review, loan, card, opening balance, correction, reversal and year-end close. The same screen must be reachable later from history and report drill-downs.

### P1 — Security, privacy and release

- PIN/biometric is an app-access gate, not database encryption. Evaluate encrypted database storage separately, with key backup/recovery consequences documented before enabling it.
- Review original SMS content and bank statement data in logs, notifications, backups and exported files; minimize sensitive content exposure.
- SMS permissions require a Play policy review/declaration. Manual entry and statement import must remain fully usable if SMS permission is denied.
- Current source tree contains unit/Robolectric tests but no Android instrumentation/UI test suite. Add critical navigation/posting/export UI tests where practical.
- Physical Android device testing remains mandatory for XLSX opening, screen/export parity, font scaling, TalkBack, small-screen layouts, app lock, backup/restore and real accounting journeys.
- A green workflow and signed AAB do not mean Play Store release acceptance is complete.

## Recommended execution order

1. Complete universal post-success voucher detail and six-column presentation; test every posting path.
2. Build a deterministic end-to-end accounting fixture and reconcile all core voucher types and reports.
3. Harden database constraints, indices, committed schema snapshots and migration/backup fixtures.
4. Refactor broad report/dashboard queries to bounded, indexed repository/use-case operations.
5. Complete cross-source idempotency, refund matching, asset lifecycle, recurring payment confirmation and family settlement.
6. Redesign the visual system and all primary journeys around mobile-first usage; add filters, search and clear action separation.
7. Run Android phone acceptance and release privacy/Play policy checks.

## Explicit limits of this audit

This document does not claim that populated real credit-card statements have been reconciled, that every XLSX file has been opened on a physical phone, that every screen/export pair has been manually compared, or that accessibility/device acceptance is complete. Those require test evidence beyond source inspection and CI.
