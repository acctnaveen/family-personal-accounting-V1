# Phase 2 — Self-Auditing Accounting Engine

## Goal
Move from isolated validation checks to one explainable, read-only accounting audit that evaluates the database, posted GL, financial-event links, bank-statement reconciliation links, source-to-voucher links and opening-balance classification from a consistent Room snapshot.

## Implemented in this phase
- A central audit repository reads the existing accounting records in one Room transaction.
- Existing database structural checks and GeneralLedgerIntegrityValidator findings are combined with Phase 1 financial-event findings.
- Bank statement matches are checked against the actual journal entry, selected bank ledger, signed amount and debit/credit direction.
- Duplicate statement rows matched to the same journal entry and bank ledger are reported.
- POSTED SMS/manual source drafts must link to an existing voucher that has a posted journal entry.
- Opening-balance journal lines mapped to income/revenue/expense ledgers are flagged for review.
- Settings displays error/warning totals, scan coverage, affected record IDs and a recommended next action.
- Findings are deterministic and deduplicated; the audit does not mutate or repair data.

## Safety boundary
- Posted GL remains the only source of accounting balances and financial statements.
- The audit does not auto-unmatch, reverse, edit or post vouchers.
- No schema migration, event-table persistence or backup-format change is introduced.
- Historical defects are reported, not deleted or silently rewritten.
- Exact bank-statement checks use signed paise movement (DEBIT = negative movement, CREDIT = positive movement).

## Automated tests
- Valid statement-to-ledger match.
- Missing journal entry link.
- Wrong bank-ledger link.
- Statement amount/direction mismatch.
- Duplicate statement rows against one journal entry.
- Invalid statement amount/direction.
- Posted source draft with missing voucher or journal entry.
- Opening balance posted to a profit-and-loss ledger.
- Pending duplicate and unassigned statement rows remain warnings, not hard accounting errors.

## Acceptance boundary
CI proves compilation and deterministic unit tests. A real device audit using the user's own imported statements and posted records is still required to validate the observed findings against live personal data.
