# General Ledger and Financial-Year Redesign
**Status:** Approved implementation specification  
**Target branch:** `feat/general-ledger-fiscal-year-redesign-2026-12-04`  
**Base:** `main` at `877627ae9073197f9c84a68f8889ce09e474314e`  
**Product:** Family & Personal Accounting (personal/family use only)

## 1. Product and accounting decisions

- One accounting book/company, with multiple Indian financial years (1 April–31 March).
- INR amounts remain stored as integer paise. Never use floating-point values for posting or balances.
- Closing balances carry forward automatically after a validated year-end close.
- Preserve all existing ledgers, vouchers, journal entries, journal lines, SMS drafts, bank/loan/asset records, allocations, rules, and user settings.
- Existing voucher creation, review, posting, reversal, correction, and SMS-import workflows must continue to work.
- The posted journal is the authoritative source for financial statements. Voucher text, SMS drafts, bank registers, and asset/loan registers are supporting metadata/subledgers, not alternative sources of GL amounts.
- No business sales, purchases, inventory, GST business workflows, or business accounting features are in scope.

## 2. Existing foundation and design direction

The app already has the core GL tables: `ledgers`, `vouchers`, `journal_entries`, and `journal_lines`. `VoucherPostingService` persists a voucher and its journal entry/lines transactionally. `AccountingValidator` validates balanced postings and line validity. Reversal and correction services preserve history by posting reversals rather than deleting original accounting entries.

The redesign must strengthen these existing tables and services rather than create a second, competing GL table. Existing journal lines become the canonical posted line-item store used by Day Book, Ledger, Trial Balance, Balance Sheet, P&L, Cash Flow, and supporting analyses.

Current gaps identified during audit:
- No persisted financial-year entity/relationship; FY is currently calculated from dates.
- Journal entry/line metadata is too limited for robust audit, ordering, source traceability, and period control.
- Core accounting relationships are not comprehensively protected by database foreign keys.
- Reversal linkage is inferred from narration in places instead of a permanent reference.
- Voucher-number uniqueness and posting order need database-backed guarantees after legacy-data preflight.
- Report repositories load broad datasets into memory and reports may read inconsistent snapshots.
- Some integrity warnings do not prevent suspect rows from affecting totals.
- Cash-flow classification uses heuristics for some multi-line entries.
- Merchant and family allocations are not consistently attached to the exact expense line.
- Existing opening-balance logic handles initial balances, not annual closing and automatic carry-forward.

## 3. Target data model

### 3.1 Existing tables retained

Keep `ledgers`, `vouchers`, `journal_entries`, and `journal_lines` as the core accounting model. Do not create a parallel `general_ledger_transactions` table containing duplicate accounting values.

### 3.2 New `financial_years` table

Suggested fields:
- `financialYearId` primary key (stable string/UUID).
- `label` (e.g. FY 2026-27).
- `startDate`, `endDate` (inclusive).
- `status` (OPEN, CLOSING, CLOSED).
- `previousFinancialYearId` nullable self-reference.
- `createdAt`, `closedAt` nullable.
- `closingEntryId` nullable reference to the year-end closing entry.
- `openingEntryId` nullable reference to the next year's opening entry.
- `closeVersion`/schema version for idempotent close orchestration.

Constraints: unique year label; unique start/end pair; no overlapping financial-year ranges; one OPEN year at a time unless the product later explicitly supports parallel books (not currently in scope).

### 3.3 Extend `journal_entries`

Add fields after validating exact Kotlin naming conventions:
- `financialYearId` (indexed, FK to financial_years).
- `postingSequence` (monotonically increasing within the accounting book; unique with FY).
- `postedAt` (audit timestamp).
- `sourceType` (VOUCHER, OPENING_BALANCE, YEAR_END_CLOSE, YEAR_OPENING, REVERSAL, SYSTEM_ADJUSTMENT).
- `sourceReferenceId` nullable stable source identifier.
- `entryKind` (NORMAL, OPENING, CLOSING, REVERSAL, ADJUSTMENT).
- `reversalOfEntryId` nullable self-reference.
- `correctsEntryId` nullable self-reference.

Only introduce `postingStatus` if code audit proves it is not redundant. Existing journal rows represent posted accounting; drafts live elsewhere. If retained, legacy rows must not be blindly marked POSTED until migration preflight validates them.

### 3.4 Extend `journal_lines`

Add:
- `lineNumber` (stable order within entry; unique with entryId).
- `lineNarration` nullable (preserve full voucher narration; line narration is additional detail).
- `counterpartyId` nullable.
- `sourceDraftId` nullable only where a traceable SMS/import source exists.
- `cashFlowCategory` nullable explicit override.

Amounts remain `debitAmountPaise` and `creditAmountPaise`; both must be non-negative and exactly one side must be positive for a normal line.

### 3.5 Supporting tables

Add only where existing structures cannot safely carry the required data:
- `counterparties`: normalized party/merchant/person reference for line-level reporting. Reuse existing merchant/family entities where their semantics fit; avoid duplicate master data.
- `posting_audit_events`: immutable events for post, reverse, correct, close, reopen (if ever supported), and migration reconciliation. Store actor/source, event timestamp, entry ID, and compact structured details.
- A sequence/counter table if Room/SQLite cannot safely allocate a transactionally unique posting sequence using the current schema.

Do not duplicate merchant or family master data if existing entities can be referenced safely. Attach family allocation to the actual expense journal line; preserve old voucher-level allocations and migrate only when mapping is unambiguous.

## 4. Database integrity and migration

Current database version observed in audit: Room version 10. Plan a version 11 migration only after checking the exact current schema and Room entity definitions on the implementation branch.

Before schema mutation:
1. Export/verify a backup using the existing encrypted backup path.
2. Capture row counts for all accounting and dependent tables.
3. Capture debit and credit totals in paise, grouped by ledger and posting date.
4. Detect orphan journal entries, orphan journal lines, unknown ledgers, missing voucher links, duplicate voucher numbers, unbalanced entries, invalid amounts, and date/FY anomalies.
5. Save a reconciliation report in migration test fixtures; do not delete or silently repair historical data.
6. Confirm backup restore works before attempting migration.

Migration rules:
- Preserve all existing IDs and original records.
- Map historical journal entries to an FY by posting date where the date falls within a valid Indian FY.
- If a legacy row cannot be mapped safely, retain it and flag it for review; do not fabricate an FY or silently discard it.
- Do not generate historical annual opening vouchers where the original opening position is unknown. That would invent balances and/or double-count historical activity.
- Add foreign keys only after preflight and with safe delete behavior (RESTRICT for posted accounting references). Room table rebuilds may be needed; preserve every column and value.
- Add unique indexes only after duplicate preflight proves the constraint can be satisfied. Do not assume voucherId is one-to-one with journal entries without checking historical data.
- Maintain all existing migration paths and backup compatibility.
- Add/export Room schema snapshots and test every supported migration path to the new version.

Migration acceptance: before/after row counts and debit/credit totals must reconcile exactly, except for explicitly documented metadata columns. No destructive fallback such as destructive migration is permitted.

## 5. Posting-service changes

Primary files:
- `data/local/entity/JournalEntryEntity.kt`
- `data/local/entity/JournalLineEntity.kt`
- `data/local/dao/JournalEntryDao.kt`
- `data/local/dao/JournalLineDao.kt`
- `data/local/dao/LedgerDao.kt`
- `data/local/dao/VoucherDao.kt`
- `data/local/database/AppDatabase.kt`
- `domain/accounting/VoucherPostingService.kt`
- `domain/accounting/AccountingValidator.kt`
- `domain/accounting/VoucherReversalService.kt`
- `domain/accounting/VoucherCorrectionService.kt`

Requirements:
- Keep voucher + journal entry + all lines in one Room transaction.
- Resolve the posting FY from the posting date and reject dates outside configured periods or in a CLOSED FY.
- Allocate posting sequence inside the same transaction; no race between simultaneous posts.
- Enforce exact debit = credit in integer paise; validate positive amounts, one-sided lines, valid ledger references, and minimum line count.
- Persist stable line numbers and source references.
- Reversal must set `reversalOfEntryId`; correction must set `correctsEntryId`. Narration remains human-readable but must not be the relationship key.
- Never edit or delete posted journal history as a correction mechanism. Use reversal + replacement.
- Add a controlled system-posting path for opening/closing entries that uses the same validator and audit event stream.

## 6. Central General Ledger read model

Create one canonical projection, for example `PostedGlLine`, containing:
- financialYearId, FY label, posting date, posting sequence;
- journal entry ID, journal line ID, voucher ID/number/type;
- ledger ID/name/group/normal balance;
- debit/credit paise;
- narration and line narration;
- entry kind, source type/reference, reversal/correction references;
- counterparty/merchant/family allocation and cash-flow classification when available.

Create a single `GeneralLedgerRepository` (or evolve the existing financial report repository) as the read gateway for all accounting reports. It must query posted journal data, not draft SMS text. Prefer SQL filtering and aggregation by FY/date/ledger; do not load all historical data into memory for every report.

Every report request must read from a consistent Room transaction/snapshot. Provide report results with:
- selected FY/date range;
- opening balance;
- period movement;
- closing balance;
- integrity status and excluded-entry count;
- currency/paise conversion only at presentation/export boundary.

## 7. Integrity gate: never calculate silently from broken data

Create a reusable validator/reconciliation layer that checks:
- missing voucher reference where required;
- orphan lines/entries;
- unknown or inactive ledger reference;
- unbalanced journal entry;
- negative or two-sided journal line;
- invalid/missing FY mapping;
- closed-period posting;
- duplicate posting sequence or line number;
- reversal/correction reference consistency.

Invalid entries must be excluded as a whole from financial statement totals, not partially counted. Reports must show an explicit incomplete-data warning and the number/reason of excluded entries. Do not hide or delete quarantined history; provide an audit/review route. A report must never present a partial total as a fully reconciled final number.

## 8. Financial-year close and automatic carry-forward

Create `FinancialYearCloseService` and supporting DAOs/repository.

Close flow (single atomic transaction, with an explicit preflight result shown to the user):
1. Confirm selected FY is OPEN and no invalid/unbalanced/unmapped postings remain.
2. Reconcile every ledger and compute the trial balance as of 31 March.
3. Close income and expense accounts to the configured capital/retained-earnings account. The close must preserve net profit/loss and balance.
4. Calculate final balance-sheet balances after the P&L close.
5. Create a closing system journal entry for P&L transfer and mark the year CLOSED.
6. Create the next Indian FY record.
7. Create one opening journal entry in the next FY containing only balance-sheet opening balances (including capital/retained earnings after current-year result).
8. Persist links between previous FY, closing entry, next FY, and opening entry.
9. Commit all state together; on any failure, roll back all of it.

Idempotency: repeating close for a CLOSED FY must not create duplicate closing/opening entries. A failed close must leave the original FY OPEN and unchanged.

Opening/closing policy:
- Balance-sheet accounts carry forward.
- Income/expense accounts start the next FY at zero; their net result is transferred to capital/retained earnings.
- The opening entry must balance exactly in paise.
- Existing manual initial opening balances remain supported. Do not duplicate them when creating the first FY or when migrating legacy data.
- Reopening a closed year is not part of initial scope. If later introduced, it must reverse/rebuild linked close/opening entries with a full audit trail.

## 9. Report calculation semantics

All reports use the central GL read model:
- **Day Book:** posted entries in date/sequence order; voucher drilldown; drafts excluded.
- **Ledger:** opening balance before date range + period movements + closing balance; deterministic ordering by posting date, posting sequence, line number.
- **Trial Balance:** selected FY opening plus period movements, with debit/credit presentation and exact balance.
- **Balance Sheet:** closing balance as of selected date, including current-year result; opening snapshots are not added on top of earlier-year activity.
- **P&L:** only selected FY income/expense movements; no prior FY opening for nominal accounts.
- **Cash Flow:** explicit classification by cash/bank ledger and counter-line/category rules. Remove proportional allocation guesses for multi-line entries; unclassified flows must be disclosed.
- **Merchant/expense analysis:** amount from GL expense line; merchant/counterparty metadata linked to that line. SMS draft history may enrich context but never supply the accounting amount.
- **Family analysis:** allocate against the specific expense GL line; retain old allocations and report unmapped historical allocations separately.
- **Bank, loan, and asset registers:** reconcile their subledger balances to corresponding GL control ledgers. They do not replace GL totals.
- **Recurring/SMS pattern insights:** remain operational/analytical reports, clearly labelled as draft/history-based rather than financial statements.

Critical anti-double-counting rule:
- For a single FY, calculate opening snapshot + movements in that FY.
- For a multi-year activity report, include original movements and exclude subsequent FY opening snapshots from movement totals.
- For a balance as-of date, use the latest valid opening snapshot at/before that FY plus movements since that opening, or aggregate original movements from inception if no snapshot exists. Never sum every year's opening entry on top of all preceding years' original movements.

## 10. UI and navigation requirements

Make FY and report context visible without clutter:
- Global FY selector showing e.g. FY 2026-27 and date range.
- Report screens share the same FY/date filter and clearly show whether figures are opening, movement, or closing.
- Ledger statement shows opening row, chronological lines, running balance, and closing row.
- Trial Balance provides ledger drilldown and visible Dr/Cr totals and difference.
- Balance Sheet and P&L expose tap-to-ledger drilldown.
- Year-end close screen shows preflight checks, warnings, P&L transfer, balance-sheet opening preview, and final confirmation.
- A closed FY is visibly read-only; posting screens must explain why a selected date is blocked.
- Keep current SMS review, voucher create/edit draft, posting, reversal, correction, bank/loan/asset and family workflows working. Do not bury opening-balance entry/editing; make it findable from Accounts/Ledgers and FY setup.
- Exports must use exactly the same filtered, reconciled dataset as the on-screen report.

## 11. Suggested implementation file map

Add or evolve (follow actual package layout discovered during coding):
- `data/local/entity/FinancialYearEntity.kt`
- `data/local/entity/CounterpartyEntity.kt` (only if no suitable existing entity)
- `data/local/entity/PostingAuditEventEntity.kt`
- `data/local/dao/FinancialYearDao.kt`
- `data/local/dao/PostingAuditEventDao.kt`
- `data/local/dao/GeneralLedgerDao.kt`
- `domain/accounting/FinancialYearResolver.kt`
- `domain/accounting/FinancialYearCloseService.kt`
- `domain/accounting/GeneralLedgerRepository.kt`
- `domain/accounting/PostedGlLine.kt`
- `domain/accounting/GeneralLedgerIntegrityValidator.kt`
- `domain/accounting/AccountingReconciliationReport.kt`
- `domain/reports/GeneralLedgerReportCalculator.kt` (or consolidate existing calculators)
- update `FinancialReportRepository.kt`, `FinancialReportCalculator.kt`, `CashFlowCalculator.kt`
- update report screens/viewmodels and opening-balance navigation.
- update backup models/codecs/repository to round-trip every new entity and field.

Avoid duplicate calculators. Prefer shared pure calculation functions and one source of accounting truth.

## 12. Test plan

### Unit tests
- FY boundary: 31 March / 1 April, leap year, historical dates.
- Posting: balanced/unbalanced, zero/negative, both debit and credit populated, missing ledger, closed FY, date outside configured FY.
- Sequence allocation: concurrent posts, stable ordering, uniqueness.
- Reversal and correction: immutable original, explicit links, balanced opposite/replacement entries.
- Ledger: opening + movements = closing; deterministic same-day ordering.
- Trial balance: total debit equals total credit; correct opening and period movement.
- P&L: selected FY only; no carried nominal balances.
- Balance Sheet: retained earnings/current-year result and carried balance-sheet balances.
- Cash flow: multi-line entries classified explicitly; unknown category surfaced.
- Merchant/family: line-level attribution and unmapped legacy allocations.
- Integrity gate: each invalid entry excluded as a whole and report marked incomplete.
- Close: success, unbalanced preflight rejection, invalid-data rejection, idempotency, rollback on injected failure, next-year opening balances.
- Multi-year: opening vouchers never double-counted in cumulative movement reports.

### Migration and backup tests
- Every supported historical Room migration to latest schema.
- Realistic fixture containing ledgers, vouchers, journal entries, lines, SMS drafts, allocations, bank/loan/asset records.
- Exact before/after row counts and debit/credit sums.
- Orphan/duplicate fixtures retained and reported without silent deletion.
- Backup export/import round-trip includes FY metadata, close references, new line metadata, and audit events.
- Restore over an existing database must preserve all supported records.

### Instrumentation/UI tests
- Existing voucher and SMS review flows still work.
- FY selector changes every report consistently.
- Closed FY prevents posting but allows viewing/export.
- Ledger, Trial Balance, Balance Sheet, P&L drilldowns open the expected ledger and date range.
- Year-end close preview and confirmation are understandable and safe.
- Export matches on-screen totals.

## 13. Acceptance criteria / release gate

Do not merge to `main` until all are true:
1. Migration from every supported prior DB version passes without destructive migration.
2. Backup/restore round-trip passes with old and new records.
3. Existing voucher, SMS, reversal, correction, bank, loan, asset, and family workflows regress cleanly.
4. Every posted journal entry is balanced; invalid legacy entries are visible in an integrity report and excluded from final totals.
5. All financial reports read from the canonical posted GL source and use consistent snapshots.
6. Opening + movement = closing for each ledger and selected FY.
7. P&L closes to capital/retained earnings; next FY opening includes only balance-sheet balances.
8. Multi-year reports do not double-count opening snapshots.
9. All unit, migration, instrumentation, lint, and Android build checks pass.
10. PR diff is reviewed for accidental business/inventory features and for data-loss risks.
11. PR #42 remains independently reviewable; do not merge or silently absorb it. If its report UI changes are later needed, integrate them deliberately after checking its current CI and diff.

## 14. Execution sequence on this feature branch

1. Commit this specification and record the baseline.
2. Re-audit exact entities, DAOs, database version, migration chain, backup model, and report call graph from this branch.
3. Implement schema/entities/DAOs and versioned migration with preflight/reconciliation tests.
4. Extend backup serialization and restore.
5. Update posting, reversal, correction, and opening-balance services.
6. Implement FY resolver, integrity gate, central GL query/read model, and report calculations.
7. Implement year-end close/carry-forward with transactional rollback/idempotency.
8. Migrate all reports and exports to the central GL read model.
9. Update UI/navigation and line-level merchant/family attribution.
10. Run complete tests and CI; fix all failures.
11. Open/update a PR against main with evidence and a migration safety summary.
12. Do not merge without explicit user approval after all gates pass.

## 15. Current execution status

- [x] Repository and main branch verified.
- [x] Existing PR #42 verified as open and unmerged; kept separate.
- [x] Dedicated feature branch created from the current main commit.
- [x] Implementation specification committed to this branch.
- [ ] Full code implementation.
- [ ] Migration and backup tests.
- [ ] Accounting/report tests.
- [ ] Android build and CI.
- [ ] Reviewable PR and merge approval.

This document is the governing implementation contract. If code structure differs from the suggested file map, preserve the accounting rules and update the map rather than forcing an unsafe refactor.


---

## 16. Implementation progress (updated 4 December 2026)

### Implemented on this feature branch
- Room database upgraded additively from version 10 to 11.
- Added `financial_years` entity and DAO with Indian FY labels, inclusive date boundaries, status, previous-year link, closing/opening entry references, and indexes.
- Added nullable `journal_entries.financialYearId`. Historical rows intentionally remain NULL until safely classified; no historical date-to-FY backfill or opening voucher is fabricated.
- New voucher posting resolves the Indian FY from the posting date, inserts the FY registry row idempotently, rejects posting into an already registered CLOSED year, and writes the FY reference in the same transaction.
- Added canonical `PostedGlLine` projection and `GeneralLedgerDao` using journal lines as the amount source, with LEFT JOINs so missing entry/voucher/ledger relationships remain detectable.
- Added whole-entry integrity validator. Invalid entries are quarantined from valid GL lines and expose explicit issues for missing vouchers/ledgers, inactive/unknown ledgers, malformed lines, unbalanced entries, overflow, and entries with no lines.
- Financial statement and cash-flow repositories now build their report inputs from validated posted GL lines in one Room transaction. Quarantined entries are excluded as a whole and warnings are attached to report results.
- Added financial-year-scoped report repository methods and saved-FY filter chips in the Reports screen.
- Backup model, JSON codec, DAO, and repository now round-trip the financial-year registry and journal FY references while continuing to accept older database-version backups.
- Added migration, resolver, backup round-trip, GL DAO, and integrity-validator tests.

### Validation evidence
- GitHub Actions run `47299376180` completed successfully on commit `917496fbe4c3d02b291e6a087e0214997673d7ba`.
- Android unit tests passed.
- Debug APK build passed.
- Room schema snapshot artifact uploaded.
- This PR build did not run signed release APK/AAB steps because it is a pull-request build.

### Still required before merge
- Transactional posting sequence and persistent reversal/correction references.
- Financial-year close service: preflight reconciliation, P&L transfer to retained earnings/capital, balance-sheet-only next-year opening voucher, idempotency, and rollback tests.
- Cumulative-report anti-double-counting validation after multiple year closes.
- Remove cash-flow proportional allocation heuristics and require explicit classification or disclose unclassified flows.
- Line-level merchant and family expense allocation.
- Bank/loan/asset subledger reconciliation against GL.
- Complete FY management / close UI and manual device validation.
- Full release build and final migration/backup/accounting regression review.

**Release gate remains unchanged:** this branch is not ready to merge to `main` until every remaining accounting item and all final checks pass. PR #42 remains separate.
