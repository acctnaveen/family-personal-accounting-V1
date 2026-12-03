# Report Drill-Down, Ledger Coding and Safe Correction

## Product scope

This application is for personal and family bookkeeping in India. It is not a business accounting, GST, inventory, sales or purchase platform.

## One accounting source of truth

Every displayed balance must ultimately be derived from posted voucher journal lines. Dashboard cards, Trial Balance, Profit & Loss, Balance Sheet, Cash Flow, ledger statements and bank account views must not maintain separate manually edited totals.

For each report value, the UI should retain the ledger IDs, date range and (where applicable) journal-entry IDs used to calculate that value. A drill-down must use those exact filters and show the contributing posted vouchers with all debit and credit lines.

## Drill-down interaction rules

- Dashboard net worth opens asset and liability transactions.
- Dashboard income and expense cards open the current month's corresponding ledger transactions.
- Dashboard bank account cards open the transactions for the linked bank ledger.
- Dashboard recent activity opens the exact journal entry behind that voucher.
- Trial Balance summary values and each ledger's debit/credit closing values open the relevant ledger transactions.
- Profit & Loss and Balance Sheet values open the ledger transactions used by the report.
- Cash Flow values open the exact journal-entry IDs allocated by CashFlowCalculator to that category or total. Opening and closing cash balance links include the correct pre-period entries.
- Every drill-down shows the full voucher, not just the selected report line, so the user can see the counter-ledger and double-entry impact.

## Safe editing of posted transactions

A posted voucher must not be silently overwritten or deleted. The shared drill-down editor lets the user change narration, ledger selection and debit/credit amounts. Saving creates the reversal and corrected replacement together in one Room transaction; if validation or either insert fails, neither new voucher is saved. The original voucher remains unchanged in the audit trail. Opening-balance vouchers are excluded from this general correction flow. The current opening-balance screen supports initial entry only; an edit/replace workflow for an already-posted opening-balance voucher remains a separate item and must not be simulated by a normal voucher edit.

The same correction editor is reachable from dashboard activity, Trial Balance, main P&L, Balance Sheet, detailed P&L ledger/source drill-down and Cash Flow cash/bank transaction drill-down. Each replacement is validated for balanced Dr/Cr lines and active postable ledgers.

## Ledger code rules

- Codes are generated automatically for new ledgers.
- Personal chart numeric ranges: Assets 1xxx, Liabilities 2xxx, Equity 3xxx, Income 4xxx, Expenses 5xxx.
- Existing seeded codes and existing user ledger codes are preserved.
- Editing a ledger name does not change its code.
- The Chart of Accounts list displays Financial Statement, Group, Sub-Group and Normally Dr/Cr alongside the code and ledger name.
- Financial Statement and normal balance are derived from account type: Assets/Liabilities/Equity → Balance Sheet; Income/Expenses → Profit & Loss; Assets/Expenses → Debit normal; Liabilities/Equity/Income → Credit normal.
- Parent/group ledgers are non-postable; journal lines must point to leaf/postable ledgers.
- Duplicate codes must be rejected.
- Opening-balance entry selection excludes parent/group ledgers and shows ledger codes.

## Acceptance checks

1. A dashboard value opens a list whose voucher lines reconcile to the report filter.
2. Opening a voucher from any report shows all its debit and credit lines.
3. Correcting a posted voucher creates a reversal; the original remains visible.
4. Reversal and replacement are reflected in all report totals after Room invalidation/refresh.
5. A Trial Balance ledger displays its actual ledger code (not its internal ledger ID).
6. New ledgers receive a unique code automatically in the correct account-type range.
7. No dashboard or report card uses a separately maintained balance that can drift from journal lines.
8. A bank transfer between the user's own accounts is not treated as income or expense.
9. Loan proceeds are liabilities; principal repayment reduces loan outstanding; interest is an expense.
10. All voucher postings remain balanced and existing local database records survive app upgrades.
