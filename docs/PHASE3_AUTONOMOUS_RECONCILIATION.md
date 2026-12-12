# Phase 3 — Autonomous Reconciliation

## Goal
Move reconciliation from suggestion-only workflows toward safe, evidence-based matching across imported bank statements and already-posted general-ledger entries.

## Existing implementation audit
- Statement imports are persisted with source fingerprints and duplicate status.
- The existing matcher proposes amount/direction/date/narration candidates and requires manual confirmation.
- A separate posting-time matcher can link by transaction reference, amount, direction and bank ledger.
- The reconciliation screen compares closing balances and displays unmatched statement totals.
- Phase 2 provides a read-only audit report for statement-to-GL integrity.
- The manual confirmation DAO prevents a second matched statement row from consuming the same journal entry/bank ledger pair.

## Implemented in this phase
- Added a transactional repository that reads imported statement rows and posted GL evidence from one Room transaction.
- Candidate evidence is built from exact normalized statement reference and voucher external reference, selected bank ledger, aggregate signed bank-ledger movement, and a maximum 48-hour date gap.
- Journal entries are filtered through GeneralLedgerIntegrityValidator; quarantined, unbalanced, orphaned or incomplete entries cannot be auto-matched. Opening-balance and year-end-close entries are explicitly excluded from external bank matching.
- The pure policy gate enforces globally one-to-one matching. Ambiguous rows and reused entry/ledger candidates remain unmatched.
- Conditional DAO writes are performed inside the same transaction. Repeated taps/retries cannot claim an already-matched statement row or reuse an entry/ledger pair.
- Added an explicit **Auto-match exact bank references** action to the statement matching screen. The user initiates matching; suggestions without exact evidence remain in manual review.
- The action only links statement evidence to existing journal entries. It never creates, edits, reverses or deletes vouchers or journal entries.

## Safety requirements
1. Only posted, integrity-valid and balanced GL entries may be considered.
2. Automatic linking requires exact normalized transaction reference, exact bank ledger, exact signed amount/direction and a bounded date gap.
3. Matching must be globally one-to-one: one statement row to one journal entry per bank ledger, and vice versa.
4. Any tie, reused reference, duplicate evidence, missing account identity or conflicting candidate remains unmatched for manual review.
5. Reconciliation never posts, edits, reverses or deletes accounting entries.
6. Statement rows never alter book balances; only posted GL does.
7. Writes are conditional and transactional to prevent concurrent/repeated actions from double-matching.
8. Existing matches must be released when their journal entry is reversed/corrected; this lifecycle must be verified by the reversal integration tests.

## Automated tests and verification
- Pure policy tests cover exact evidence, missing reference, amount/direction mismatch, unbalanced entries, date bounds, ambiguous candidates and both directions of one-to-one conflicts.
- Room DAO tests prove conditional writes reject reusing a matched statement row or the same journal-entry/bank-ledger pair.
- Repository-level Room tests cover a successful exact match, normalized-reference ambiguity, amount mismatch, opening-balance exclusion and two statement rows competing for one posted movement.
- Existing voucher reversal tests verify matched statement links are released when a voucher is reversed; a new correction test verifies the old link is released and is not retained when the replacement bank movement has a different amount.
- CI must compile the repository/UI integration and run the complete unit-test suite.
- Device verification is still required with a real imported statement to confirm actual bank reference formats and review the resulting links.

## Remaining verification before production use
- Validate using a real phone-imported statement and inspect the matched/unmatched rows on device.
- Confirm a correction on-device releases the old statement link and only links the replacement when its reference and posted bank movement still agree.
- The action remains explicit and user-triggered; it is not a background/unattended matcher.
