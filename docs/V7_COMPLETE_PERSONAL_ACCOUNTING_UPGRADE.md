# V7 — Complete Family & Personal Accounting Upgrade

## Product promise

Build one advanced, offline-first personal and family accounting application that a first-time non-accountant can use without training and that an accountant can use for full double-entry control.

**One app, two experiences, one accounting engine.**

- **Simple Mode (default):** plain-language money management, guided transactions, balances, loans, SMS review and understandable reports.
- **Professional Mode:** chart of accounts, debit/credit, vouchers, ledger statements, opening-balance corrections, trial balance, financial statements, reconciliation and audit controls.
- Both modes use the same Room database, posted vouchers and accounting rules. Switching modes must never copy, duplicate, transform or hide financial records.
- Scope is personal and family finance only. No business sales, purchases, inventory, GST, invoicing, supplier/customer operations, payroll or business accounting.

## Non-negotiable data and accounting rules

1. Preserve every existing ledger, voucher, journal entry/line, SMS draft, bank statement row, loan record, budget, family allocation and saved rule.
2. Use forward-only Room migrations. No destructive migration and no uninstall/reinstall instruction as an upgrade path.
3. Posted journal entries must balance exactly in integer paise. Never use floating-point money.
4. All account balances derive from posted journal lines, not manually maintained dashboard totals.
5. Corrections create linked reversal and replacement vouchers. Never overwrite or delete a posted financial event.
6. Transfers, cash withdrawals/deposits, loan principal, credit-card settlement, reimbursements, refunds and reversals must not be double-counted as income or expense.
7. SMS, UPI and statement matching are suggestions until a user confirms. Ambiguous events must never auto-post.
8. Every transaction needs a traceable source, purpose, counterparty, account, date, amount, voucher and audit history where applicable.
9. Do not silently choose an arbitrary first ledger/category. Use a confirmed remembered choice or require a clear selection.
10. Every high-impact action shows a human-readable preview before posting.

## Experience and navigation

### Simple Mode

Primary navigation:
- **Home:** available money, bank/cash balances, monthly income, monthly spending, savings, debt, net worth, pending review count and upcoming dues.
- **Activity:** all posted and pending events, search, filters, source labels, duplicates and correction history.
- **Add:** one obvious action with plain-language transaction purposes.
- **Accounts:** bank, cash, loans given, loans borrowed, credit cards, deposits, investments, property/vehicles, personal assets and family members.
- **Reports:** grouped report catalogue with descriptions and drill-down.

Move configuration, import/export, backup/restore, security, help and Professional Mode controls into a clearly labelled More/Settings area. Do not hide important day-to-day actions inside horizontally scrolling tabs.

### Professional Mode

Expose:
- Chart of Accounts and ledger groups
- Voucher register and voucher detail
- Receipt, payment, contra/transfer and journal/adjustment entries
- Opening balance register and audit-safe correction
- Ledger statements with opening, movement and closing balances
- Trial Balance, Profit & Loss, Balance Sheet and Cash Flow
- Bank reconciliation, source mapping, audit log and exports

### First-run setup wizard

1. Select financial year start and base currency (INR default).
2. Add or confirm cash and bank accounts.
3. Enter opening balances by account with a visible as-of date.
4. Preview total assets, liabilities and automatic balancing equity.
5. Confirm once; show where to edit or correct balances later.
6. Offer SMS import and statement import only after clear explanation and explicit permission.
7. Allow skipping and returning to setup without losing progress.

### Screen-level usability standard

Every screen must answer: What is this for? What do I enter? What happens after Save?
- Use plain language first; show technical accounting labels as secondary help.
- Add contextual examples, empty-state guidance, search and consistent back navigation.
- Show account names and last four digits for bank accounts; never show full account numbers unnecessarily.
- Show exact debit/credit impact in Professional Mode and a plain-language balance impact in Simple Mode.
- Make all touch targets accessible, use responsive layouts, avoid overflowing chips and horizontal-only navigation.
- Add global search and a consistent Add action from Home and Activity.

## Complete transaction-purpose catalogue

All types below must be available through a purpose-led Add flow and supported by the shared preview/posting engine. Show only directionally valid choices for an imported event.

### Everyday money
- Personal expense
- Household expense
- Shared expense / family contribution
- Salary / wages received
- Bonus / incentive received
- Other income
- Rental income
- Interest income
- Dividend income
- Cashback / reward
- Gift received
- Gift / family support given
- Reimbursement received / paid

### Transfers and cash
- Transfer between own bank accounts
- Bank to cash withdrawal
- Cash to bank deposit
- Wallet / UPI balance transfer
- Family-member transfer
- Internal savings transfer

### Loans and advances
- Loan given (principal)
- Loan received (principal)
- Loan recovery / principal received back
- Loan repayment / principal returned
- Partial loan recovery
- Partial loan repayment
- Interest received on a personal loan
- Interest paid on a personal loan
- Loan processing fee / charges
- EMI with principal + interest + charges split
- Advance given to a person
- Advance received from a person
- Advance adjusted / returned

### Cards and liabilities
- Credit-card purchase
- Credit-card bill settlement
- Credit-card refund / reversal
- Card fee / interest / late charge
- Buy-now-pay-later or personal payable payment (where user-created)
- Bill payment and utility settlement

### Banking, investment and assets
- Bank charges
- Fixed deposit opened / matured
- Recurring deposit contribution / maturity
- Mutual fund / share investment and redemption
- Gold / jewellery purchase or sale
- Vehicle / property / personal asset purchase or sale
- Security deposit paid / received / refunded
- Insurance premium
- Asset disposal and gain/loss where supported

### Corrections and controlled entries
- Refund received / refund paid
- Reversal / chargeback
- Duplicate ignored with audit reason
- Opening balance entry / correction
- Professional journal adjustment
- Write-off / bad debt only with explicit confirmation and traceable reason

### Required personal loan accounting

For a ₹10 loan given to a friend:
- Debit the selected loan receivable asset ledger by ₹10.
- Credit the selected bank/cash ledger by ₹10.
- Create or update a person-wise GIVEN loan register with principal and outstanding.
- Do not record an expense.

When the friend returns ₹10:
- Debit bank/cash by ₹10.
- Credit the same loan receivable ledger by ₹10.
- Reduce the same person's outstanding principal to zero.
- Do not record income.

For money borrowed:
- Debit bank/cash and credit a loan payable liability.
- Record the person as the lender and direction TAKEN.

For repayment:
- Debit loan payable and credit bank/cash.
- Reduce principal outstanding. Record interest separately as expense.

Partial recovery/repayment must update the same loan record. Reject a repayment greater than outstanding principal unless the user explicitly records an excess/interest component. Never silently treat principal as P&L income/expense.

The manual Add flow must expose Loan Given, Loan Received, Loan Recovery and Loan Repayment directly. SMS Review must expose the same purpose set. Both must use the same validation and posting rules. A transaction may not update the accounting voucher but leave the person-wise loan register inconsistent; voucher and register changes should be atomic or use a recoverable pending-update state with a visible warning and repair action.

## Intelligent SMS / UPI / bank receiver

### Ingestion and consent
- Respect Android and Google Play SMS permissions and policy. Explain the reason before requesting permissions; permission denial must not break manual entry.
- Process locally/offline where possible. Never transmit private SMS content to an external service without explicit opt-in and clear disclosure.
- Import old SMS with date filters and show the original message prominently.
- Keep source message, sender, timestamp, detected bank/account, extracted amount, reference number and classification evidence.

### Event classification
Distinguish completed debit, completed credit, own-account transfer, person-to-person transfer, loan, card purchase, card settlement, EMI debit, refund, reversal, failed payment, pending payment, upcoming reminder, balance alert, mandate, fee/charge and informational message.
- Upcoming EMI/due reminders are not completed transactions.
- Failed/declined transactions are not posted.
- Refund/reversal must link to the original transaction where possible.
- UPI direction or contact name alone must never imply loan, expense, gift or income.
- ATM withdrawal and cash deposit are transfers between asset accounts.
- Credit-card purchase and bill settlement are different events.

### Cross-source intelligence
- Match SMS with UPI notifications and imported bank statement rows using amount, direction, date/time tolerance, account identity, reference/UTR and counterparty.
- Deduplicate across source channels; one real-world event creates one posted voucher.
- Match own-account transfers only when both account identities and opposite directions are supported; display both source messages before confirmation.
- Support late-arriving counterpart events and reversible match suggestions.
- Group EMI principal, interest and charges only from a confirmed schedule or user-entered split.
- Learn merchant/person/category mappings only from user-approved and posted transactions; show why a suggestion was made and allow undo.
- Confidence score is explanatory, not permission to auto-post.

### Review queue
Separate tabs/filters for Needs purpose, Ready to review, Possible duplicate, Matched transfer, Failed/reminder (non-postable), Posted and Ignored.
For each item show original SMS, extracted values, purpose, party/merchant, source account, selected ledger, exact Dr/Cr preview, confidence and reason. Require confirmation where classification is uncertain or accounting impact is material.

## Reports centre

Every report must have date/financial-year filters, clear definitions, export where applicable, and drill-down to the exact voucher and source event. Show zero-data explanations and do not show empty/unsupported cards as if completed.

### Everyday reports (Simple Mode)
1. Monthly income and spending summary
2. Expense by category
3. Expense by merchant / payee
4. Income by source
5. Bank-wise and cash-wise balances
6. Savings and savings rate
7. Monthly cash flow
8. Net worth statement
9. Loans given — person-wise outstanding and recovery history
10. Loans borrowed — lender-wise outstanding and repayment history
11. Credit-card outstanding and payment history
12. EMI and upcoming dues calendar
13. Family-member spending and shared-expense allocation
14. Budget vs actual and overspending alerts
15. Recurring payments and subscriptions
16. Investments, deposits and personal assets summary
17. Reconciliation differences and unclassified transactions

### Professional reports
18. Trial Balance with opening, debit, credit and closing balances
19. Profit & Loss with ledger/group drill-down
20. Balance Sheet with assets, liabilities and equity
21. Cash Flow statement (operating, investing and financing classification)
22. General Ledger / account statement
23. Day Book / voucher register
24. Receipt and payment summaries
25. Contra / own-account transfer register
26. Journal and adjustment register
27. Bank reconciliation statement
28. Opening balance register and correction history
29. Loan principal / interest / charges movement
30. Audit trail and source-to-voucher traceability

### Report integrity
- Reconcile P&L, Balance Sheet, Trial Balance and cash/bank totals to the same posted journal lines.
- Reversed vouchers must be netted/excluded consistently.
- Principal movement must not inflate income/expense.
- Card purchases must not be counted again on bill settlement.
- Transfers must not inflate cash flow income/expense.
- Drill-down must show source SMS/statement, voucher, journal lines and correction/reversal links.

## Opening balances and account setup

- Put Opening Balances in the primary Accounts area and Settings shortcut, not hidden in a horizontal tab.
- Separate initial setup from later correction.
- Show account, opening amount, date, balance direction, source and preview.
- Automatically calculate balancing equity; hide technical balancing mechanics in Simple Mode.
- Allow correcting a posted opening balance only through preview + reversal + replacement; retain audit history.
- Provide account-wise opening balance register and opening/closing balance reconciliation.
- Never silently change a posted opening balance or opening date.

## Additional advanced personal-finance capabilities

- Recurring income/expense schedules with reminder-to-bank-event matching; schedules alone never post transactions.
- Loan and EMI planner with principal/interest/charges split and actual-vs-schedule comparison.
- Credit-card cycle, due date, available credit (where user supplies limit), purchases, refunds, bill settlements and fees.
- Person and family-member master with loan, advance, reimbursement and shared-expense history.
- Merchant and category learning with confidence, correction and undo.
- Duplicate centre with safe merge/ignore decisions and source links.
- Search by amount, date, narration, person, merchant, bank, UTR/reference and voucher number.
- Monthly comparisons, budget alerts, unusual-spend detection and low-balance warnings.
- Import/export for bank statements and reports with preview and error log.
- Data-quality assistant for unclassified, unmatched, unreconciled and suspicious balances.
- Offline-first operation and graceful permission/network failure.

## Security, backup and privacy

- App lock using device credential/biometric, with safe background lock behavior.
- Encrypt local sensitive data where feasible and encrypt backups using authenticated encryption.
- Backup preview: file date, version, counts, integrity check and passphrase status.
- Restore preview, explicit confirmation, automatic recovery backup and post-restore validation.
- Backward-compatible restore for existing backup versions.
- Never log SMS bodies, account details, passwords, keystore data or backup passphrases.
- Provide clear privacy policy, data deletion/export explanation and SMS permission rationale.
- No analytics or cloud sync of financial data without explicit opt-in.

## Engineering and test requirements

- Keep Compose screens thin; move business rules into testable use cases/services and repositories.
- One shared purpose-to-journal posting engine for manual, SMS and statement-originated transactions.
- Room database transactions must cover voucher, journal lines, loan register and source-link updates where relevant.
- Add UI tests for first-run setup, Simple/Professional mode, quick entry, loan given/recovery, opening-balance correction, SMS review, report navigation and backup restore.
- Add migration tests from every supported database version with populated representative data.
- Add property/invariant tests: journal balances, no negative loan outstanding, no duplicate source posting, consistent reversal links, bank book balance and report reconciliation.
- Run unit tests, Android resource/manifest validation, debug APK build, signed release APK/AAB build and signature verification.
- Test install-over-existing-data, SMS permission flows, backup/restore and navigation on physical Android devices.
- Play Store SMS permission approval, privacy policy and Data Safety declarations are release gates; a passing CI build alone is not production acceptance.

## Current branch implementation notes — V7 delivery status

### Implemented in the V7 development branch
- Persistent Simple / Professional mode switch in the main app bar.
- Simple Mode uses plain-language bottom navigation (Home, Activity, Accounts, Reports, More) and hides manual Journal/Voucher entry from the ordinary Activity tabs.
- Professional Mode exposes Vouchers and Ledgers navigation labels, Journal/Voucher entry and the Professional Reports catalogue.
- Account workspace uses plain-language sections in Simple Mode; Professional Mode retains Chart of Accounts, ledger creation and opening-balance tools.
- Report catalogue now routes to existing financial statements, cash flow, day book, budgets, trial balance, P&L drill-down, account statement, bank reconciliation, loan/card register and asset register.
- Added date-period ledger movement output to the report calculator and period-filtered **Income by source** and **Spending by category** breakdowns with voucher drill-down.
- Added a family-member spending allocation report. It checks allocations against the posted expense amount and excludes over-allocated or non-expense vouchers.
- Added merchant/payee spending analysis using posted SMS drafts with confirmed payees and actual expense-ledger movements. It explicitly avoids guessing merchants from narration.
- Added potential recurring payment/income pattern detection from posted SMS history. It is an insight only; it does not create mandates or automatically post transactions.
- Bank statement matching now reserves a clear top voucher suggestion so one posted voucher is not suggested against multiple imported statement rows in the same batch; ambiguous matches remain review-only.
- SMS classifier now recognises explicit transfer-to/from wording and prevents a reversal from becoming a standalone postable voucher without original-voucher review.
- Added regression tests for date-filtered ledger movements, one-to-one statement matching, SMS reversal gating and transfer direction wording.
- Manual and SMS personal-loan register changes are designed to execute inside the same Room posting transaction, with outstanding-principal checks.

### Still required before calling V7 production complete
- The report catalogue still does not implement every aspirational report in the original list. In particular, a complete audit-trail report, full merchant analysis for manually entered transactions, detailed EMI principal/interest/charges actual-vs-schedule report, recurring-payment management/scheduling, complete investment performance and cash-flow drill-down require further work.
- Full UI acceptance testing of Simple/Professional mode and all navigation paths.
- Additional SMS and bank formats, reference-number-based cross-source matching and physical-device validation. No uncertain SMS should auto-post.
- Room migration tests against real populated historical databases, encrypted backup/restore, app-lock verification and Play Store SMS permission/privacy compliance.
- Run and inspect the latest CI to completion; then install over an existing test database and reconcile all financial reports against source vouchers before merge/release.

Do not call the programme complete or publish a release until these acceptance gates pass.
