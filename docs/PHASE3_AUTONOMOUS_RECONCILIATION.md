# Phase 3 — Autonomous Reconciliation

## Goal
Move reconciliation from suggestion-only workflows toward safe, evidence-based matching across imported bank statements, bank SMS and posted general-ledger entries.

## Existing implementation audit
- Statement imports are persisted with source fingerprints and duplicate status.
- The existing matcher proposes amount/direction/date/narration candidates and requires a manual confirmation.
- A separate posting-time matcher can link by transaction reference, amount, direction and bank ledger.
- The reconciliation screen compares closing balances and displays unmatched statement totals.
- Phase 2 provides a read-only audit report for statement-to-GL integrity.
- The manual confirmation DAO prevents a second matched statement row from consuming the same journal entry/bank ledger pair.

## Phase 3 safety requirements
1. Only posted, integrity-valid and balanced GL entries may be considered.
2. Automatic linking requires exact normalized transaction reference, exact bank ledger, exact amount, exact direction and a bounded date gap.
3. Matching must be globally one-to-one: one statement row to one journal entry per bank ledger, and vice versa.
4. Any tie, reused reference, duplicate evidence, missing account identity or conflicting candidate remains in manual review.
5. Reconciliation never posts, edits, reverses or deletes accounting entries.
6. Statement rows never alter book balances; only posted GL does.
7. All writes must be conditional and transactional so concurrent imports/postings cannot double-match.
8. Existing matches must be revalidated and released when their journal entry is reversed/corrected.

## Initial implementation
AutonomousReconciliationPolicy is a pure, deterministic policy gate. It approves only exact, balanced, one-to-one candidates and explicitly returns conflicts for manual review. Unit tests cover evidence failures, date bounds and both directions of one-to-one conflicts.

## Remaining Phase 3 integration work
- Build a transactional repository that constructs candidates from validated posted GL and statement rows.
- Integrate the policy with conditional DAO writes and audit outcomes.
- Extend UI with auto-matched, suggested, ambiguous and unmatched counts plus a review trail.
- Ensure statement/SMS/UPI evidence joins the same event without creating a second voucher.
- Add integration tests for retries, races, reversal/unmatch and duplicate imports.
- Validate with a real phone-imported statement before enabling unattended linking by default.
