# Personal Finance Reports Centre — Report Catalogue, Rules and UX

## Product objective

Reports are a primary feature, not a secondary accounting screen. The user must be able to answer: what do I own, what do I owe, how much did I earn and spend, where did the money go, what changed, what is due, and whether bank balances agree with posted books.

All report values must be calculated from posted journal entries and their linked COA leaf ledgers. Drafts and unmatched bank statement rows must be clearly separated from posted financial results. Never add a bank statement transaction and its matched voucher twice.

## Report catalogue

### A. Financial statements
1. Balance Sheet / Statement of Financial Position — assets, liabilities, equity, accumulated surplus/deficit; as-at date.
2. Profit & Loss — income, expenses, surplus/deficit; selected period.
3. Income & Expenditure — household-friendly presentation of the same P&L source data.
4. Cash Flow Statement — operating, investing and financing cash flows; opening cash, net movement and closing cash.
5. Trial Balance — ledger closing debit/credit balances and equality check.
6. General Ledger — chronological debit, credit and running balance for a selected ledger.
7. Day Book / Voucher Register — all posted vouchers by date, type, number and narration.
8. Journal Register — journal entries and their debit/credit lines.
9. Opening Balance Register — opening balances by ledger and linked correction/reversal history.

### B. Income and spending
10. Income Summary — income by ledger/category, month and source.
11. Expense Summary — expenses by ledger/category, month and merchant.
12. Category-wise Expense Analysis — COA parent and child totals with drill-down.
13. Merchant-wise Spending — normalized merchant totals, transaction count and average ticket.
14. Monthly Income vs Expense — month-by-month comparison and surplus/deficit.
15. Spending Trend — current period versus previous comparable period; disclose date basis.
16. Essential vs Discretionary Spending — only when categories are explicitly configured; never guess silently.
17. Refunds and Reimbursements — credits against expense categories, kept distinct from regular income.
18. Family Member Spending — paid-by and consumed-by allocations; exclude internal settlements from household expense totals.

### C. Cash, bank and reconciliation
19. Bank-wise Balance Summary — book balance by bank ledger.
20. Bank Reconciliation Statement — book balance, statement balance, matched, unmatched, deposits in transit, pending debits and difference.
21. Unmatched Bank Transactions — statement rows awaiting match or posting; not included in posted P&L.
22. Cash and Wallet Summary — cash, UPI and wallet asset balances.
23. Bank Charges and Interest — selected bank-related expense/income ledgers.
24. Duplicate / Possible Duplicate Register — candidates, match reason and review status; never auto-delete or auto-post.

### D. Personal wealth and obligations
25. Net Worth Statement — assets less liabilities, as-at date.
26. Asset Register and Depreciation / Value Change — owned assets, purchase cost, current value if user-entered, and movement; do not invent valuations.
27. Investment and Deposit Summary — FDs, RDs, mutual funds, shares and other investment ledgers.
28. Loan Outstanding Summary — lender-wise opening principal, principal repaid, new borrowing and closing principal.
29. EMI / Interest Report — principal and interest split from posted voucher lines.
30. Credit Card Statement — purchases, payments, refunds, outstanding and due status; avoid double-counting card purchases and bill payments.
31. Receivables and Payables — amounts due from/to people, with ageing only where due dates are recorded.
32. Family Balances and Settlements — member-wise amount paid, share, amount owed and settlement history.

### E. Planning and control
33. Budget vs Actual — budget, actual posted spend, remaining and variance.
34. Savings Rate — (income less expenses) divided by income; show N/A when income is zero.
35. Savings Goal Progress — goal, contributions and remaining amount; contributions are transfers to assets, not expenses.
36. Recurring Commitments Calendar — upcoming expected amounts, clearly labelled planned/unposted.
37. Data Quality and Posting Exceptions — unknown ledger type, inactive/parent-ledger posting, orphan line, unbalanced voucher, duplicate candidate and unmatched source.
38. Personal Financial Snapshot — net worth, monthly surplus, savings rate, cash available, debt outstanding and upcoming commitments.

Reports that need fields not currently captured (e.g. due date, asset valuation history, savings goal, family member split) must show a setup/coverage state, not fabricated values.

## Accounting calculation rules

### COA mapping and roll-up
- JournalLine.ledgerId resolves to LedgerEntity.ledgerId.
- LedgerEntity.accountType selects the statement class. parentLedgerId selects its display hierarchy.
- Only active postable leaf ledgers accept new postings. Parent/group ledgers are headings.
- Calculate leaf ledger balances first. Roll each leaf amount up each ancestor once. Do not add parent totals and child totals together in grand totals.
- Preserve existing ledger IDs and codes. Changing account type or parent for ledgers with history requires an explicit audited migration or correction workflow.
- Unrecognized account types, orphan lines and inactive/parent posting are integrity exceptions, not silent zeros.

### Statement formulas
- Assets: debit minus credit, cumulative to as-at date.
- Liabilities: credit minus debit, cumulative to as-at date.
- Equity: credit minus debit, cumulative to as-at date.
- Income: credit minus debit, selected period for P&L; inception-to-date for accumulated surplus on Balance Sheet.
- Expenses: debit minus credit, selected period for P&L; inception-to-date for accumulated surplus on Balance Sheet.
- Net result = income less expenses. Balance Sheet check: assets = liabilities + equity + cumulative surplus/(deficit).
- Income & Expenditure uses the same source values as P&L; it is a presentation variant, not another posting engine.
- Trial Balance uses cumulative ledger net balances through the selected date and must reconcile total debit balances to total credit balances.
- Cash Flow excludes internal transfers between cash/bank equivalents. Classification is based on configured COA cash-flow mapping, not a merchant-name guess. Unclassified cash movement must be shown separately.
- Net worth = total assets less total liabilities. It is not the same as cash balance.
- Budget actuals use posted expense lines only. Drafts and unmatched statement rows are shown separately.
- Loan outstanding is based on liability ledger balances and correctly split principal movements; EMI interest is expense, principal repayment is not expense.
- Credit-card purchase creates expense/asset and card liability; bill payment reduces liability and bank, not a second expense.
- Family reimbursements and transfers between own accounts are not new income/expense.

## Common report controls and navigation

Every report should offer:
- Consistent date presets: This month, Last month, Current FY (1 Apr–31 Mar), Previous FY, Last 3 months, Last 12 months, All time, Custom.
- Clear period labels and whether it is a period report or as-at report.
- Search, sort and category/group filters where meaningful.
- Summary totals, table/list view and drill-down to contributing ledger/vouchers.
- Export/share to PDF and CSV using the exact same calculation result as on-screen.
- Empty state explaining what needs to be posted or configured.
- Error state that identifies data integrity issues; never show a misleading zero report when calculation failed.

## Intelligent accounting assistant

The assistant is a review-and-explain layer over the ledger and transaction inbox; it is not allowed to silently post or change posted vouchers.

1. Learn only from user-approved or corrected vouchers. Store merchant normalization, direction, chosen leaf ledger and voucher type, with provenance and last-used timestamp.
2. For a new event, suggest merchant, category ledger, voucher type, Dr/Cr lines and confidence. Show the evidence (exact merchant rule, prior approved examples, source type).
3. High-confidence suggestion can prefill a draft; it still requires the app's configured approval/posting action. Low-confidence or conflicting suggestions require user choice.
4. Detect duplicates across SMS, UPI, bank statement and manual entry using amount, date window, direction, account, reference/UTR and merchant. Matched sources link to one financial event/voucher. Never silently delete.
5. Flag unusual amounts, first-time merchants, changed recurring amount, repeated charges, round-number anomalies and unexpected balance movements. Explain why flagged and let user dismiss/confirm.
6. Explain bank/book difference as a reconciliation bridge: statement closing balance, book ledger balance, unmatched credits/debits, timing differences, missing vouchers, duplicate postings and date mismatch. Do not label a gap as an error until evidence supports it.
7. Never learn from unreviewed drafts, reminder SMS, promotional messages or rejected suggestions. Provide edit/disable/delete controls for learned rules.
8. Keep an audit trail of suggestion, confidence, evidence, user action and resulting voucher.

## Friendly application redesign principles

- One clear Home screen: current cash/bank, monthly income/expense, net worth, review inbox count and next commitments.
- Primary navigation should use plain-language destinations: Home, Activity, Accounts, Reports, More. Avoid mixing settings and accounting tasks.
- Activity is a unified inbox with clear states: Needs review, Ready, Posted, Matched, Duplicate candidate, Ignored.
- Add Transaction starts with a plain-language choice (Money received, Money spent, Transfer, Loan/EMI, Asset, Adjustment); advanced voucher types remain available under an advanced option.
- Account setup is a guided wizard: choose account type, group, name, opening balance and date; explain debit/credit in plain language.
- Reports are grouped by purpose, not a long list of technical terms. Provide simple label with optional accounting label (e.g. “Money you own (Assets)”).
- Use consistent cards, spacing, typography, empty states and date controls. Show one primary action per screen. Avoid crowded tab strips and hidden horizontal navigation.
- Show “what this means” explanations for net worth, surplus, liabilities, reconciliation gap and budget variance.
- Keep technical diagnostics and audit detail available, but not as the default user-facing view.
- Maintain accessibility: readable type, contrast, touch targets, content descriptions and scalable layouts.

## Implementation and release acceptance

This is a product scope and accounting contract, not a claim that every listed report or assistant capability is implemented. Each report must be backed by a tested calculator/repository query and a real screen, and must be cross-checked against the general ledger. Do not add empty report tiles that imply functionality.

Before merging/releasing:
- Implement and test each report that is marked available in the UI.
- Verify drill-down totals reconcile to report totals.
- Test all voucher patterns: salary, expense/refund, own transfer, card purchase/payment, loan receipt, EMI split, asset purchase/sale, investment, family settlement and opening balance correction.
- Run Room migration tests with populated prior-version databases; verify backups and restore.
- Run unit tests, lint/compile, debug build, signed release APK/AAB and signature verification on the final commit.
- Do not merge while CI is pending or failing; do not remove existing user data or require uninstall for upgrades.
