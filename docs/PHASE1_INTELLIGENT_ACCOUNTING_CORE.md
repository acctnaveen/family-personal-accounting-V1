# Phase 1 — Intelligent Accounting Core & Self-Audit

## Implementation boundary

This phase upgrades the existing personal/family accounting system. It does not introduce business ERP, GST, inventory or external AI transmission of raw SMS.

## Current main-branch baseline

- Room schema: version 29.
- Posted GL is the authoritative accounting source.
- Voucher posting is centralized in `VoucherPostingService.postVoucherInTransaction`.
- Bank statement rows, SMS drafts and posted vouchers are currently persisted separately.
- Existing safeguards include `GeneralLedgerIntegrityValidator`, `DatabaseIntegrityAuditor`, `BankReconciliationRepository`, `BankStatementAutoMatcher`, `SmsCrossChannelDuplicateMatcher` and the voucher-linked reversal/correction side-effect coordinator.
- Existing matching logic is split across ingestion paths. The Phase 1 gap is a common event identity/read model and end-to-end audit/reconciliation orchestration, not absence of all matching code.

## New deterministic financial-event graph

`FinancialEventGraphBuilder` builds a read-only canonical view over source evidence. It:
- accepts bank SMS, UPI SMS, statement, card statement and voucher evidence;
- requires positive paise amounts, valid timestamps and unique evidence IDs;
- only links different source types when normalized transaction reference, amount, direction and date tolerance agree;
- rejects conflicting known account keys;
- refuses ambiguous many-to-one or one-to-many matches;
- generates deterministic SHA-256 event identity for reference-backed events;
- retains every evidence record and all linked voucher IDs;
- marks ambiguity and multiple voucher associations for review;
- never writes a voucher or mutates source records.

This first implementation intentionally derives the graph from the existing durable evidence records, avoiding an unsafe parallel financial ledger or a migration that could silently re-key existing drafts. Persistent event/evidence tables, backup/restore, and UI orchestration are only safe after the graph has been integrated with every import/posting lifecycle and migration tests have been added.

## Phase 1 safety invariants

1. Evidence is not a posted accounting transaction.
2. At most one canonical event should be linked to a real-world movement.
3. No automatic link on amount/date alone.
4. Ambiguous links require review.
5. One event associated with multiple posted vouchers is an audit exception.
6. Posted GL remains authoritative for balances and reports.
7. Reconciliation uses a consistent, integrity-validated GL snapshot.
8. Reversal/correction must restore all linked subsidiary effects within the same Room transaction.

## Remaining acceptance work before Phase 1 can be declared complete

- Integrate graph construction with persisted SMS drafts, bank/card statement rows and posted voucher references.
- Add an audit coordinator that combines database integrity, GL validation, event duplicates and reconciliation exceptions into one actionable result.
- Add correction preview/impact analysis and verify reversal/correction subsidiary side effects on current main (the open legacy PR #145 is substantially diverged and must not be merged without rebasing/re-review).
- Add backup/restore coverage for any future persisted graph state.
- Add Room migration and backup compatibility tests if event/evidence tables are introduced.
- Run full Android CI and review all changed code; physical-device acceptance remains a separate requirement.
