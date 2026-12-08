# Accounting Workflows & Final Audit — 8 December 2026

## Branch and baseline

- Audited baseline: `main` at merge commit `80264873dbad4592579c99ec9de890adad8e0b57` (PR #125).
- Database schema at baseline: Room version 23.
- Scope: one personal/family accounting book, Indian financial years, INR, posted journal as the authoritative accounting source.
- This audit does not claim physical-device testing.

## Main-branch findings

### 1. Posting workflows

- Manual Voucher Form posts through `VoucherPostingService`.
- Quick Add (`QuickEntryScreen`) has a separate simplified UI for expense, income, transfer and card payment, but it also posts through `VoucherPostingService`.
- Personal-loan UI (`QuickLoanTransactionSection`) uses the same canonical posting boundary.
- SMS draft posting (`DraftTransactionPostingService`) uses `postVoucherInTransaction`, including its contra-pair, card and loan posting paths.
- Therefore the accounting persistence engine is shared; the remaining gap is consistent header/line metadata and user experience across these different entry screens, not four unrelated GL engines.
- Quick Add, Loan and SMS entry/review screens do not yet expose the full Tally-style header and line allocation fields from PR #125.

### 2. Financial-year close and reopen

- `FinancialYearCloseService` already performs a Room-transactional year close, validates GL integrity, closes nominal income/expense balances to an equity ledger, creates the next FY and carries forward balance-sheet balances.
- Existing tests cover normal close, next-year carry-forward, invalid history, manual next-year opening conflicts and idempotent repeated close.
- There is no controlled reopen/approval service or UI. `FinancialYearManagementSection` currently exposes Close only.
- `VoucherCorrectionService` correctly refuses corrections in closed periods until a controlled reopen workflow exists.
- Additional safety gap found: close did not reject ordinary posted transactions already present in the next FY. Creating the carry-forward opening after those transactions could make same-day posting order ambiguous. This branch adds a pre-close guard and regression test.

### 3. Invoice/bill detail

- The main branch contains Sales/Purchase voucher types and an invoice-mode flag/reference fields, but no invoice line/item/tax entities or calculation service were found in the repository tree.
- The product specification explicitly keeps this app personal/family accounting and excludes business sales, purchases, inventory and business GST workflows.
- Recommended safe scope: personal bill/receipt detail (description, quantity, unit, rate, discount and optional tax amount/rate where relevant) attached to an ordinary posted voucher. Do not implement stock valuation, inventory movement, business GST returns or a business tax-invoice engine without a separate scope decision.
- No invoice schema was added in this audit branch; a data model, backup format, migrations and accounting treatment must be designed together before implementation.

### 4. Reports and accounting integrity

- `FinancialReportRepository` reads report inputs from one Room transaction, validates the posted GL projection and passes only valid journal lines into `FinancialReportCalculator`.
- `ValidatedReportSnapshotRepository` likewise uses integrity-validated GL lines for report drill-down.
- `FinancialReportCalculator` calculates period P&L and cumulative Trial Balance/Balance Sheet, with integer-paise arithmetic and integrity diagnostics.
- `LedgerStatementCalculator` derives running balances from validated posted GL rows and orders by posting date, posting sequence and stable IDs.
- Existing tests cover report formulas, ledger statements, standard ledger table, exports, voucher correction and year close.
- Remaining final-audit work: add cross-report regression fixtures for opening balance + current period + prior-year close + reversal/replacement; prove displayed/exported rows reconcile to the same calculator result; verify cash-flow classification and report drill-down after corrections; run the full CI suite after all workflow changes.

### 5. Correction-date audit fix in this branch

- Reports and balances use journal `postingDate` as the effective GL date.
- The previous correction code chose the reversal date from the voucher header date. Those dates should normally match, but a legacy mismatch could reverse the original entry in the wrong historical period.
- This branch now derives the reversal date and original FY check from the original journal posting date. It rejects a voucher with multiple distinct original journal posting dates rather than guessing.
- A regression test deliberately seeds a legacy header/posting-date mismatch and verifies the reversal uses the journal posting date.

## Changes made in this branch

1. Block year-end carry-forward if any journal entries are already posted in the next FY; require reconciliation first.
2. Add a regression test for that next-FY activity guard.
3. Use the original GL posting date (not voucher header date) for correction reversal and original-FY validation.
4. Add a regression test for a legacy voucher-date / journal-posting-date mismatch.

## Still required before calling the accounting workflow complete

- Standardize header/line metadata in Quick Add, personal-loan and SMS review initial-entry screens while preserving their purpose-specific controls.
- Design and implement controlled FY reopen, approval identity/reason, audit history, linked reversal of system close/opening entries, and safe re-close. Do not simply flip CLOSED to OPEN.
- Decide and implement personal bill/receipt line detail; explicitly keep business GST/inventory outside scope unless approved.
- Expand integrated report/export/correction regression coverage and run all CI jobs.
- Test database upgrade, voucher posting/editing, SMS permissions, backup/restore, exports and FY close on a physical Android device.

## Safety

No destructive migration, history deletion, direct mutation of posted journal lines, or automatic closed-year reopening is introduced by this branch. Existing posted history remains authoritative.
