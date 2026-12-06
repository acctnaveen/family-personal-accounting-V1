# PR #112 — Accounting Reliability Completion

## Scope

This PR hardens the accounting database, cross-source transaction identity, statement reconciliation and refund/reversal review. It does not add business accounting features.

Personal/family accounting only. No sales, purchases, inventory, GST, payroll or supplier/customer modules.

## Main-branch baseline retained

- PR #113 fixed the Android export-picker request-code crash.
- PR #114 added report export auto-save to Downloads/Family Accounting, auto-open and Share chooser.
- This PR does not replace that Main-branch export flow.
- Encrypted backup export continues to use the Android document picker by design.

## Implemented in this PR

### Database and backup

- [x] Room 17→18: additive indexes on `journal_lines.entryId` and `journal_lines.ledgerId`.
- [x] Room 18→19: nullable `vouchers.externalReference` plus a unique index. Existing voucher rows retain NULL and are not rewritten.
- [x] Register both migrations in `DatabaseProvider`.
- [x] Upgrade backup metadata/codec to version 19; older backup versions remain readable.
- [x] Normalize external references before posting and reject a second voucher using the same reference.
- [x] Validate duplicate normalized external references in backup data before restore.
- [x] Migration tests preserve ledger/voucher/journal rows; the file-backed Room test reconstructs the v17 schema changes, then runs Room 17→18→19 and validates the generated v19 schema.

### Cross-source identity and statement reconciliation

- [x] Manual Quick Entry has an optional Bank/UPI reference field.
- [x] SMS, credit-card purchase, EMI and own-account transfer posting paths carry available transaction references into vouchers.
- [x] A unique database index and posting-level check prevent two vouchers using the same normalized reference.
- [x] Statement import checks both existing SMS drafts and already-posted voucher references.
- [x] If a statement arrives first, later SMS/manual posting can link the row to the posted journal entry.
- [x] If a voucher arrives first, later statement import can link the row.
- [x] Auto-linking requires exact reference, bank ledger, amount, Debit/Credit direction and a bounded date window.
- [x] A journal entry can match at most one statement row per bank ledger; unmatched or mismatched rows remain for review.
- [x] SMS imported after a statement receives a visible possible-match hint.
- [x] SMS/UPI cross-channel duplicate matching is one-to-one; one bank SMS cannot be paired to multiple UPI drafts.

### Refund and reversal safety

- [x] Refund/reversal events remain review-only and cannot be posted as ordinary income without original matching.
- [x] High-confidence original-purchase suggestions use merchant, bank/account, amount, direction and date.
- [x] Ambiguous candidates are not auto-selected.
- [ ] Explicit user confirmation/link to the original voucher and correct full/partial refund journal posting remain follow-up work.

### Reports and exports

- [x] Transaction-history exports use the shared six-column contract: `Date | Voucher No. | Particulars | Dr | Cr | Running Balance`.
- [x] Workbook tests cover exact headers, numeric money cells, empty/multiple rows, Excel row limits, large histories and ContentResolver output.
- [x] Report/history screens and exports were audited for shared row sources and export actions.
- [x] Corrected the Expense Analysis hub description to say Excel export, matching the actual screen.
- [x] Existing calculator tests cover Trial Balance, Balance Sheet, P&L, Cash Flow, ledger integrity/running balances, bank reconciliation and opening-balance correction.
- [ ] Real populated-book totals and every report's visible-row parity still need owner data acceptance.

### Automated validation history

- [x] #1333 — initial integration tests and Debug APK.
- [x] #1334 — exact-reference duplicate and refund/reversal posting-safety tests.
- [x] #1335 — SMS/statement matching when statement arrives first.
- [x] #1336 — voucher reference migration and backup version 19 tests.
- [x] #1337 — unique-reference index, backup duplicate validation and posting guard.
- [x] #1338 — statement-to-voucher auto-link in both import orders.
- [x] #1341 — refund-original suggestion tests and Debug APK.
- [x] #1342 — actual Room 17→19 migration validation, full unit/Robolectric suite and Debug APK.
- Earlier #1339 and #1340 exposed a refund-message parser/test-fixture issue; it was corrected and the later #1341/#1342 runs passed.

## Work remaining after merge

### Owner acceptance / release gates

1. Install the PR Debug APK over the current app on the actual Android phone and verify existing database migration and normal app launch.
2. Verify report XLSX auto-save, auto-open, Share chooser, WhatsApp sharing and file opening in the phone's spreadsheet app.
3. Verify encrypted backup export and restore on the phone; test both a current v19 backup and an older backup.
4. Reconcile populated HDFC/PNB bank statements against independently calculated book balances and matched/unmatched movements.
5. Reconcile populated credit-card statements across multiple cycles, payments, fees, minimum due and outstanding liability.
6. Compare real-book Trial Balance, Balance Sheet, P&L, Cash Flow and ledger running balances; capture any row/total variance.

### Follow-up implementation

- Complete explicit refund/reversal-to-original-voucher linking and correct partial/full refund accounting.
- Add conservative review handling for transactions that have no reliable UTR/reference; manual entries without a reference cannot be globally deduplicated.
- Audit legacy orphan journal lines, missing voucher/entry links and duplicate voucher numbers before considering foreign keys or further unique constraints.
- Profile large-history report queries; add SQL aggregation/pagination and indexes only from measured query plans.
- Complete asset acquisition/depreciation/disposal lifecycle, recurring commitment templates and family contributions/settlements.
- Gradually move database/state work from Compose screens into ViewModels/use cases/repositories.
- Finish accessibility, large-text, TalkBack, permission rationale, privacy policy and Play Console Data Safety/SMS-permission declarations.

## Merge and data policy

- Automated code checks are separate from real-phone and populated-book acceptance. Do not describe the app as release-ready until those owner checks are recorded.
- Migrations are additive and preserve existing voucher, ledger, opening-balance and journal data. No destructive database reset is introduced.
- Do not auto-adjust accounting balances to force a bank/card reconciliation match.
