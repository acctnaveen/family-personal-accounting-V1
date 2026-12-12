# Phase 4 — Accounting Memory & Learning

## Status and design

Phase 4 adds a local, append-only record of explicit classification decisions and conservative merchant narration matching. It is a suggestion system, not an unattended posting engine.

## User-facing safeguards

- Incoming SMS parsing and draft creation remain independent from saved merchant rules. A missing or unfamiliar bank name, sender, UPI handle, narration, punctuation or reference must not prevent a draft from being created.
- The original SMS remains the source evidence. This phase does not rewrite SMS text, bank names, references or imported statement rows.
- Exact merchant matches can use an explicitly saved rule. Strong multi-token narration variations may find a unique rule, but are treated as review suggestions; ambiguous matches and one-token similarities are not guessed.
- Direction and confirmed purpose remain part of rule selection. A merchant with multiple purposes is not silently assigned one purpose.
- Suggestions never create or post a voucher. User confirmation and existing posting validation remain required.
- Existing draft and posted-voucher editing/correction flows are not locked by learning. This phase does not change voucher edit permissions or accounting lines.
- Learning never rewrites prior vouchers or journal lines. When a posted SMS voucher is corrected, a learning record is added only if the original and replacement each have one unambiguous category ledger for the confirmed purpose; split/ambiguous corrections are skipped.

## Feedback provenance

The transaction_learning_feedback table is append-only and records:
- feedback identifier, optional draft/voucher reference;
- normalized merchant key and display label;
- debit/credit direction and confirmed purpose;
- prior suggested ledger (when known) and user-selected ledger;
- outcome (CONFIRMED or CORRECTED), capture source and timestamp.

A record is written only when the user explicitly saves a merchant automation rule from SMS review or the rule workflow. Merely receiving an SMS, seeing a suggestion, dismissing a draft, or posting without saving a rule is not treated as approval. Rejections are not inferred from an ambiguous action.

Raw SMS body, full bank account numbers, credentials and external identifiers are not duplicated into the learning table. Learning remains local.

## Database and backup

- Room schema moves from version 29 to 30 through a non-destructive migration.
- Migration creates only the feedback table and its query indexes; it does not modify ledgers, vouchers, journal entries, balances or draft statuses.
- Encrypted backup format version 6 includes learning history. Older backups without this section restore with an empty learning history.
- Pre-restore recovery snapshots also include learning history.

## Matching policy

Merchant normalization removes punctuation and collapses whitespace. Fuzzy comparison requires at least two meaningful tokens and a strong token overlap. If two candidates have the same best score, no rule is returned. Fuzzy matches remain review-only and are never considered exact approvals.

Explicit confirmations increase the evidence count for the selected ledger. A later correction to a different ledger lowers confidence and forces review; it never silently changes an old voucher. The existing duplicate, reminder/non-financial, direction, purpose, active-ledger and unusual-amount checks remain in place.

## Validation

Tests cover:
- exact and punctuation-normalized merchant matching;
- strong narration variation as a review-only suggestion;
- unrelated and ambiguous merchant candidates;
- explicit confirmation and ledger correction history from both rule changes and posted SMS voucher corrections;
- Room migration 29→30 and persistence;
- encrypted backup JSON round-trip for learning history.

## Deliberate boundaries

This phase does not attempt to parse every bank's SMS format with a single rigid template. Bank-specific parser coverage remains additive and should be handled in parser-focused regression work. Learning is not allowed to make parser success a prerequisite for draft creation, and it does not alter manual voucher editing.
