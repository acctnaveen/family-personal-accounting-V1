# Phase 4 — Accounting Memory & Learning

## Objective
Make transaction suggestions improve from the user's confirmed and corrected accounting decisions, while keeping learning explainable, reversible and under user control.

## Existing code audit (main)
- `merchant_category_rules` stores a normalized merchant key, direction, category ledger, confirmed purpose, enabled flag and timestamps.
- `MerchantCategoryRuleService` validates purpose and posting-ledger eligibility before saving a user-approved rule.
- Rules can be disabled and deleted through the DAO; lookup refuses to guess when multiple purposes exist.
- `TransactionIntelligenceEngine` is deterministic and does not post vouchers. It blocks known source-fingerprint duplicates, reminders/non-financial events and requires a confirmed purpose.
- Confidence is currently driven mostly by approved posting count (75/85/90/95), not by measured accuracy, recency, correction outcomes or evidence quality.
- Historical amount checking uses a median threshold; it does not yet distinguish legitimate recurring/seasonal amounts from anomalies.
- The financial event graph can associate evidence and posted voucher IDs, but it is not yet a durable, versioned learning-feedback ledger.

## Phase 4 design requirements
1. Learn only from explicit user confirmation, correction or rejection—not from unreviewed model suggestions.
2. Preserve a provenance trail: source event, original suggestion, user action, selected ledger/purpose and resulting posted voucher.
3. Track rule version, enabled/disabled state, confidence inputs, last-used time, successful confirmations, corrections and rejection counts.
4. Keep merchant + direction + purpose + account context distinct; never infer purpose from debit/credit alone.
5. Confidence must be evidence-based and calibrated from observed outcomes; sample size and recency matter.
6. A correction must update future suggestions without silently rewriting old vouchers or historical classifications.
7. Provide per-rule pause, disable, edit, delete and reset-learning controls.
8. Detect conflicting user decisions and reduce confidence / request review rather than silently choosing one.
9. Keep personal/private data local; avoid sending raw SMS or account identifiers to external services.
10. Suggestions remain non-posting. User confirmation is still required for uncertain cases.

## Implementation sequence within one Phase 4 PR
- Add append-only learning feedback records and versioned rule statistics with safe Room migration.
- Capture confirmed/corrected/rejected outcomes at the existing review/posting boundary.
- Build a pure scoring service with calibrated confidence, minimum sample size, recency decay and conflict penalties.
- Add deterministic explanation strings and auditability for every suggestion.
- Add controls for pausing/resetting learning and regression tests for old rule compatibility.
- Integrate the scoring service into SMS review without changing posting semantics.
- Test migration, duplicate feedback, correction/reversal, disabled rules, conflicting outcomes and no-auto-post guarantees.

## Safety boundary
Learning changes recommendations only. It must never edit or post a voucher, mutate posted GL, or reclassify historical transactions automatically.
