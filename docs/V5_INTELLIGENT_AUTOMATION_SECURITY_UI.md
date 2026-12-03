# V5 — Intelligent Automation, Security & UI Upgrade
Status: branch created from V4 main commit 68fd824bba8d46050634be4cc1515f988fb451e4. This is the coordinated delivery and acceptance contract; documentation or compilation alone does not complete a feature.

## Product boundary and preservation
- Offline-first Indian personal/family accounting only. Exclude sales/purchases, inventory, GST/e-invoicing/e-way bills, suppliers/customers and payroll.
- Preserve existing ledger IDs/codes, vouchers/journals, SMS drafts, statement rows, family allocations, loans, assets, budgets and merchant rules.
- No destructive database reset, uninstall-based upgrade or silent balance rewrite. Posted journal lines remain the source of balances.

## A. Canonical transaction intelligence
Unify SMS/UPI, CSV statements, manual entries and recurring occurrences into a review model retaining source, fingerprint, account, date, amount, direction, counterparty, original text, match candidates and user decision.
- Block exact already-posted fingerprints and conservative cross-source duplicates.
- Own-account transfer = one linked Contra, never income/expense.
- Card purchase = Dr expense / Cr card liability; settlement reduces liability without repeating expense.
- Loan proceeds/principal affect liability; interest/charges are expenses.
- Refunds/reversals stay review-only until linked to original voucher.
- Reminders, failed mandates, balance alerts and promotions are not completed transactions.
- UPI counterparty/direction alone never establishes purpose.
- Bulk actions only for homogeneous high-confidence groups and require confirmation.

### V5 engine included
TransactionIntelligenceEngine is a deterministic decision layer. It blocks known fingerprints and non-financial events, requires confirmed purpose/direction, suggests only an exact merchant + direction match to an approved rule, and suppresses suggestions for unusually high amounts against history. It returns reasons/confidence and never posts. Integration into the actual draft review flow and real rule/fingerprint sources remains required.

## B. Learning and anomaly detection
- Learn only after user approves/corrects a posted voucher; track count, direction, ledger, last-used date and provenance.
- Edit/disable/reset rules and explain every suggestion.
- Flag duplicates, unusual amounts, changed merchant patterns and unexpected accounts.
- Confidence 90–100 high (prefill only), 70–89 medium (review), below 70 no auto-selection. No band silently posts.

## C. Reconciliation
- Compare statement closing balance and posted ledger balance at the same date.
- Explain unmatched statement rows, pending drafts, timing differences, missing rows, duplicates and opening-balance differences separately.
- Never claim exact cause where multiple combinations match. Drill explanations to source/draft/voucher. Analysis never posts or changes balances.

## D. Accounting integrity and audit
- Complete opening-balance register UI and preview/confirm correction.
- Immutable original + linked reversal + replacement; reason, timestamp and source required.
- Persist relationship links; block repeat correction and reversal-of-reversal.
- One atomic posting engine for manual, SMS, statement and recurring sources.
- Database idempotency after duplicate preflight; validate active postable ledger, account type, balance, date and period.
- Optional period lock and controlled unlock with audit. Never silently renumber historical codes.

## E. Recurring personal finance
- Salary, rent, utilities, subscriptions, school fees, insurance, EMI and savings schedules.
- Frequency, dates, expected amount/range, account, category, reminder lead time and skipped/delayed/cancelled handling.
- Reminder/draft only; posting requires confirmation or matched bank event.
- Persistent loan amortisation, principal/interest split and due tracking.
- Credit-card cycle, due date, outstanding, payment and refund matching.
- Budget vs actual, savings goals, assets/liabilities and net-worth history; distinguish booked balances from estimates.

## F. Family accounting
- Paid-by/consumed-by allocations; individual/shared/household splits.
- Member share, owed/receivable and settlement history.
- Settlement is a real linked receipt/payment/transfer, never balance deletion.
- Member-wise income/expense/assets/liabilities and inactive-member history.
- Test rounding, partial settlement, refunds and member archive.

## G. Reports and UI
- Dashboard: bank/cash, card outstanding, loans, monthly income/expense/savings and net worth.
- One inbox with Draft / Needs Review / Suggested / Posted / Matched / Reversed.
- Quick Add for income, expense, transfer, loan, card payment and asset.
- Opening-balance register, voucher correction, expandable COA, ledger/global search.
- Trial Balance, Balance Sheet, P&L, Cash Flow, Cash Book, Bank Book, Ledger, Day Book, budgets, family and net-worth reports.
- Every figure drills to journal lines; PDF/CSV exports use same filtered data.
- Accessible themes, loading/error/empty states, safe draft undo and irreversible-action confirmation.

## H. Security, privacy and recovery
- Optional PIN/biometric lock, auto-lock and sensitive-screen privacy.
- Evaluate maintained Room-compatible live DB encryption (e.g. SQLCipher) with key lifecycle, Keystore protection, migration and recovery design. Backup encryption is not live DB encryption.
- Authenticated encrypted backup, strong key derivation, integrity tag/checksum, format version and password-loss warning.
- Restore validates/previews counts/version, creates recovery backup, then atomically restores; failure leaves original DB intact.
- Never log raw SMS, account numbers, backup passwords or transaction text.
- Review Android backup flags, exported components, cleartext traffic, notification privacy, dependencies and permissions.
- SMS is optional and policy-restricted; manual entry and CSV must work without it. Obtain Play declaration/approval or remove restricted permissions/receiver from Play release.

## I. Schema, QA and release
- V4 Room schema version 10. Every schema change requires forward migration and checked-in snapshot.
- Populate migration fixtures for supported versions and verify IDs, journals, balances, drafts, statements, family, loans, assets and rules.
- Add DAO/integration, migration, Compose UI, backup/restore failure, concurrency/idempotency and accounting golden-book tests.
- Verify TB debit=credit; BS assets=liabilities+equity; transfers excluded from P&L; loan principal excluded from expense; card settlement not double-counted; refunds linked.
- Test upgrade over populated V4 database on physical devices; never uninstall as an upgrade step.
- Signed APK/AAB from exact reviewed commit; signature/version checks and internal Play test before production.

## Acceptance gates
1. Domain engines and deterministic tests.
2. Integration into transaction review/posting and reconciliation screens.
3. Accounting correction/audit and report golden-book tests.
4. Recurring, card/loan and family settlement workflows.
5. Security design, migrations, backup recovery and privacy review.
6. Compose/device regression.
7. Play permission/privacy declaration and signed internal-test release.

Do not merge/publish with a failed gate. Green CI proves only checks actually run, not device acceptance or Play policy approval.

## Current status
Implemented in this branch: deterministic transaction-intelligence domain engine and unit tests. Still to integrate: draft/merchant services and screens. Still pending: opening-balance UI; persistent audit links/idempotency; recurring schedules; family settlements; card cycles; report expansion; biometric lock; live DB encryption; authenticated backup/restore preview/recovery; populated Room migration tests; Compose UI tests; physical-device acceptance; Play SMS declaration and public privacy policy.
