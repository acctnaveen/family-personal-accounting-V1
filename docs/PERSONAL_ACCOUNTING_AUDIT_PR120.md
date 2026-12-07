# Personal & Family Accounting Reliability Audit

## Scope and accounting policy

This application maintains one personal/family accounting book. This audit does not add business invoicing, GST, inventory, payroll, sales, purchase or vendor/customer workflows.

All posted monetary values are integer paise. Posted journals remain immutable; corrections use reversal and replacement entries. Financial reports must be sourced from integrity-validated posted general-ledger lines.

## Defects fixed in this PR

1. **Historical inactive ledger false alarm**
   - A ledger deactivated after valid historical postings was still reported by `FinancialReportCalculator` as `POSTED_TO_INACTIVE_LEDGER`.
   - The general-ledger integrity validator already treats current active status as a future-posting permission, not a retroactive history rule. The financial report calculator now follows the same rule.
   - Regression test proves the historical ledger remains included and Trial Balance / Balance Sheet remain balanced.

2. **Credit-card child ledger omitted from balance summary**
   - Credit-card balance detection previously relied on the leaf ledger name containing “credit card” or its code starting with “CC”.
   - A valid child under the seeded “Credit Card Outstanding” group could be named simply “HDFC” and have an ordinary generated code, causing the liability to be omitted.
   - The calculator now recognizes liability leaf ledgers by their Chart of Accounts ancestry (including the seeded 2010 group), explicit `CREDIT_CARD` subtype, and legacy name/code hints.
   - Regression test covers a normal “HDFC” child ledger and ensures an unrelated personal-loan ledger is not included.

3. **Bank overdraft statement balance rejected**
   - Bank reconciliation previously rejected negative statement balances in both the UI and repository, even though an overdraft is a valid credit balance in a debit-normal bank ledger.
   - The input accepts a leading minus sign and the reconciliation service compares signed balances.
   - Regression test proves a negative book balance can reconcile exactly to a negative statement balance.

## Accounting controls reviewed and retained

| Area | Existing control / automated coverage |
|---|---|
| Chart of Accounts | Four-level hierarchy, cycle/depth/type/duplicate checks, active posting-leaf checks |
| Voucher accounting | Each journal entry independently validates at least two lines, one-sided positive amounts, non-zero totals and Dr = Cr; canonical posting is transactional |
| Voucher correction | Original voucher is retained; reversal and replacement are posted atomically; correction tests cover date, replacement and SMS relinking |
| Opening balances | Balance-sheet-only accounts, one ledger per batch, active postable ledgers, duplicate-opening guard and separate correction workflow |
| Bank reconciliation | Statement-vs-book balance, effective dates, opening balance treatment, integrity quarantine and unmatched statement rows |
| Credit cards | Liability balance uses credit less debit; purchases, payments, refunds and overpayments have calculator coverage |
| Loans and EMI | Paise-based amortisation, principal/interest split, bounded rate/tenure and final-installment balancing |
| Family expenses | Allocation validator requires unique family members and shares totalling exactly to the expense |
| Refunds | Conservative SMS original-transaction suggestions; ambiguous matches are not auto-linked or posted |
| Financial year | Transactional close, P&L close to equity, balance-sheet carry-forward and duplicate opening protection |
| Financial statements | Period P&L, cumulative Trial Balance and Balance Sheet; journal-level integrity validation and a golden family-book fixture |
| Exports | XLSX numeric cells, PDF/CSV support, standard six-column ledger history and workbook/formatter regression tests |

## Important remaining acceptance gaps

These are not claimed as fixed by this PR and must not be treated as passed solely because unit tests pass:

- **Refund lifecycle:** the current refund matcher only suggests a possible original SMS purchase. A persistent allocation model for one original purchase to multiple partial refunds, cumulative refund ceiling, and full refund closure is not yet present end-to-end.
- **Real statements:** bank and card balances still require reconciliation against populated real-world statements (including statement fees, reversals, pending authorisations and cycle cut-offs).
- **Loan lifecycle:** the amortisation calculator is covered, but lender-specific rate resets, irregular payments, prepayments, foreclosure and real lender statement reconciliation require scenario/device acceptance.
- **Family settlements:** allocation arithmetic is covered; end-to-end shared-expense receivable/payable settlement journeys need additional integration tests.
- **Export parity:** workbook/CSV formatters are tested, but every report screen's live filters, row set, totals and exported artifact must be checked together on device.
- **Device acceptance:** physical Android testing is required for voucher edit/reversal, bank overdraft reconciliation, SMS import/reset, statement import, and exports.
- **Data-scale/performance:** large-book query performance, pagination and restore/migration on representative populated books need separate stress validation.

## Release acceptance conditions

- Trial Balance closing debit equals closing credit.
- Balance Sheet assets equal liabilities plus equity, including accumulated current-period profit/loss.
- P&L uses only the selected period; balance-sheet positions are cumulative through the selected end date.
- Bank book balance equals opening balance plus posted movements; overdraft balances retain their sign.
- Credit-card outstanding is computed for every leaf under the credit-card group as purchases less payments/refunds.
- Every report drill-down points to actual posted journal lines.
- Voucher corrections never overwrite original posted history.
- The visible ledger-history and its XLSX/PDF/CSV exports preserve the exact columns:
  `Date | Voucher No. | Particulars | Dr | Cr | Running Balance`.
- CI must pass on the exact PR head. Device-level acceptance remains mandatory before relying on the app for live books.

## Merge policy

Do not merge on the basis of a green build alone. Inspect the PR diff, pass CI, and complete the manual accounting acceptance checks above. No destructive migration or automatic rewrite of existing posted vouchers is authorized by this audit.
