# Personal Accounting Final Overhaul — Source Audit and Acceptance Plan

Audit date: 7 December 2026  
Repository: `acctnaveen/family-personal-accounting-V1`  
Audited baseline: `main` at `8577cf99831e1be8bf836c1e237cc70b1784d36d`  
Integration branch: `feat/personal-accounting-final-overhaul`

## Fixed product boundary

This is an offline-first Family & Personal Accounting application. It is not a business accounting product. Do not add business sales, purchase orders, inventory, GST, payroll, supplier/customer management, e-invoicing or business invoicing. The existing README and product-direction documents explicitly preserve this boundary.

## Repository baseline

- Main branch was readable and the connected GitHub permission response confirmed Admin, Maintain, Pull and Push access.
- Main contains 307 tracked file blobs: 244 Kotlin files, 35 Markdown documents, Gradle/configuration files, Android manifest/resources and the Play Store build workflow.
- The Android feature tree contains 49 production Kotlin files across Accounts, Dashboard, Family, Loans, Permissions, Reports, Settings, Transactions and Welcome.
- Main database is on the PR #116 merged baseline; PR #116 added the SMS purpose-rule, mandate and exact India-time changes.
- Latest observed main Actions run at audit time: run `47620649286`, job `Test and Build Android App`, conclusion `success`.
- No open pull requests were present when this branch was created.

## Source findings and decisions

### SMS Review and manual GL mapping

The screen already exposed a manual Dr/Cr mapping mode and populated its choices from active postable leaf ledgers. The posting service already used the explicit first-selected Dr ledger and second-selected Cr ledger, created a Journal voucher and passed the lines through the canonical transactional posting boundary.

The gap was the unconditional event-kind guard: it blocked REFUND and REVERSAL drafts even when the user explicitly selected both GL sides. The integration branch changes this behavior:

- Manual mapping is an explicit accounting decision; SMS direction and suggested purpose do not override the selected Dr/Cr ledgers.
- Any active postable leaf ledger may be selected on either side, regardless of account group or normal transaction-purpose mapping.
- Canonical posting still rejects inactive, missing and group ledgers; same-ledger mappings; zero amounts; unbalanced entries; duplicate/already-posted drafts; duplicate references; and invalid financial-year posting.
- Completed refund/reversal evidence can use manual GL mapping after user review.
- Reminders, failed payments, balance alerts, mandate/informational notices and non-financial SMS remain non-postable even in manual mode.
- Normal purpose-based refund/reversal posting remains matched to the original transaction.
- Regression tests cover explicit Dr/Cr orientation and the non-postable evidence boundary.

### Ledger-wise running balance and particulars

The source review confirmed that `LedgerStatementCalculator` and `LedgerBookCalculator` order postings by date and posting sequence and calculate debit-positive signed balances per selected ledger. The Financial Reports Day Book also carries a separate running-balance accumulator per ledger, seeded from the pre-period ledger balance.

A presentation defect remained: Day Book, Ledger Statement and Ledger/Cash/Bank Book rows did not consistently identify the ledger whose running balance was shown. The branch now prefixes the current ledger name to Particulars, while retaining counterpart ledger names and narration. Ledger Statement and Ledger Book headers identify the selected ledger and period.

### Existing voucher automation reviewed

The current SMS workflow already combines:
- Background/new-message and inbox import with original message retention.
- Event-kind and transaction-purpose classification.
- Fingerprint duplicate detection and cross-channel bank-statement matching hints.
- Bank-account-to-ledger linking.
- Saved merchant + direction + purpose rules that auto-fill a category only when a unique valid rule exists.
- Learning from previously posted ledger lines, with ambiguity kept for user review.
- Similar pending-draft grouping and selected bulk posting.
- Canonical balanced voucher posting, automatic voucher numbering, financial-year assignment and report refresh.

This branch keeps that review-first approval boundary. It does not silently post failed, reminder or informational SMS. The manual GL option is an explicit user instruction for the selected draft.

### Profit & Loss and merchant reporting

The main Financial Reports P&L is calculated from posted journal data and supports period-based income, expenses and net result. A separate detailed P&L screen already provides summary totals, ledger-wise breakdown, source-wise breakdown, voucher evidence and drill-down. The catalogue previously surfaced it under the generic "Income & Spending Analysis" label only. The branch adds a dedicated "Detailed Profit & Loss" catalogue entry and makes the report name/period explicit in its header. It adds a voucher-wise section with date, voucher number, narration, source and income/expense amounts; selecting a voucher opens all of its original journal lines. Voucher-wise detail is also included in the P&L Excel export.

Merchant spending uses confirmed merchant labels but posted, integrity-validated expense ledger amounts. Its report header now explicitly identifies the all-merchants scope and financial-year basis. Merchant/SMS metadata is not used as the accounting amount source.

### Shared UI foundation

The existing application uses Material 3 and shared finance components, but many feature screens still use their own headings and direct Compose-level data loading. The branch refreshes the global palette, typography scale, shapes and app-shell surfaces so the visual system is consistent across all destinations. This is a foundation for the screen-by-screen UI consolidation; it does not claim that every one of the 49 feature screens has been individually rewritten.

## Changed files in this integration branch

- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/core/navigation/NavigationGraph.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/core/ui/theme/Color.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/core/ui/theme/Theme.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/DraftTransactionPostingService.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/FinancialReportCalculator.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/AccountsScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/BankAccountsScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/BankReconciliationScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/BankStatementImportScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/BankTransactionMatchingScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/CreateLedgerScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/LedgerStatementScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/OpeningBalanceScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/accounts/PostedOpeningBalanceCorrectionScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/permissions/PermissionSetupScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/BudgetScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/DetailedTrialBalanceScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/ExpenseAnalysisScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/FamilySpendingReportScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/LedgerBookScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/MerchantSpendingReportScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/ProfitLossDrilldownScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/RecurringPatternReportScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/ReportsHubScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/ReportsScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/SmsReviewScreen.kt`
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/VoucherHistoryScreen.kt`
- `android-app/app/src/test/java/com/acctnaveen/familyaccounting/domain/accounting/DraftTransactionPostingServiceTest.kt`
- `android-app/app/src/test/java/com/acctnaveen/familyaccounting/domain/accounting/FinancialReportCalculatorTest.kt`
- `docs/CONTINUOUS_PROJECT_HANDOVER.md`
- `docs/MASTER_IMPLEMENTATION_TRACKER.md`
- `docs/PERSONAL_ACCOUNTING_FINAL_OVERHAUL_AUDIT_2026-12-07.md`

## Required acceptance gates before merge

1. Run the full Android unit-test suite and debug APK build on this exact branch head.
2. Verify manual mapping with Dr and Cr reversed relative to SMS direction and with ledgers from different account groups.
3. Verify reminders, failed messages, balance alerts and informational SMS remain blocked.
4. Verify duplicate and already-posted SMS cannot create another voucher.
5. Verify Day Book, Ledger Statement, Cash Book, Bank Book and Ledger Book rows identify the ledger for each running balance.
6. Verify running balances include opening balance and use posting sequence for same-day entries.
7. Verify P&L totals reconcile to ledger-wise and voucher-wise detail for the same financial-year period.
8. Verify every visible report export uses the same displayed filter and calculation result.
9. Physical Android acceptance remains separate from CI: small-screen layout, SMS permission flow, export/open/share, large text, TalkBack and light/dark appearance.

## Limitations explicitly not certified by source audit

- CI success is not physical-device testing.
- No populated user database or bank statement has been independently reconciled in this source-only pass.
- SMS automation remains review-first; no ambiguous or informational message is silently posted.
- No Play Store SMS permission approval or release signing configuration is claimed.
