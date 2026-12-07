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

The deeper audit found that edited amount, party and narration values were not consistently carried into every posting path: regular, manual, card-purchase and EMI posting could use the original draft amount unless the user separately saved corrections. The manual path also needed to honour the user's explicit Dr/Cr choice for any completed transaction type, not only the refund/reversal exception.

The integration branch changes this behavior:

- Manual mapping is an explicit accounting decision; SMS direction and suggested purpose do not override the selected Dr/Cr ledgers.
- Any active postable leaf ledger may be selected on either side, regardless of account group or normal transaction-purpose mapping.
- Edited amount, party and narration now flow into regular, manual, credit-card purchase and EMI posting. The posted draft stores the corrected values while the original SMS evidence remains unchanged.
- Canonical posting still rejects inactive, missing and group ledgers; same-ledger mappings; zero amounts; unbalanced entries; duplicate/already-posted drafts; duplicate references; and invalid financial-year posting.
- Reminders, failed payments, balance alerts, mandate/informational notices and non-financial SMS remain non-postable even in manual mode.
- Regression tests cover explicit Dr/Cr orientation, edited amount/party/narration for manual/card/EMI posting and the non-postable evidence boundary.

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

The main Financial Reports P&L is calculated from posted journal data and supports period-based income, expenses and net result. The detailed P&L screen now takes its total income, total expense and ledger-wise balances from the canonical FinancialReportRepository / FinancialReportCalculator instead of independently recalculating those totals from voucher text. Voucher/source evidence remains validated against posted journal lines. A reconciliation warning is shown if the voucher detail snapshot does not tie to the canonical totals. The detail table and Excel export use the standard Date | Voucher No. | Particulars | Dr | Cr | Running Balance layout; selecting a row opens the complete original journal entry. The catalogue has one dedicated Detailed Profit & Loss destination, without a duplicate link to the same screen.

Merchant spending uses confirmed merchant labels but posted, integrity-validated expense ledger amounts. Its report header now explicitly identifies the all-merchants scope and financial-year basis. Merchant/SMS metadata is not used as the accounting amount source.

### Shared UI foundation

The existing application uses Material 3 and shared finance components, but many feature screens still use their own headings and direct Compose-level data loading. The branch refreshes the global palette, typography scale, shapes and app-shell surfaces; applies shared finance headers to the primary dashboard, activity, accounts, banking, ledger, reports, settings and voucher surfaces; removes the legacy Simple/Pro split in favour of one unified workspace; and replaces the old bottom-navigation labels with Home, Activity, Accounts, Reports and Settings. This is a broad UI foundation and key-screen redesign, not a claim that every nested component in all 49 feature files has been individually rewritten.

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


## Re-audit and implementation checkpoint — 7 December 2026

- Current PR: [#117 — Personal Accounting Final Overhaul](https://github.com/acctnaveen/family-personal-accounting-V1/pull/117), open against `main`; 47 files changed at the verified checkpoint. Main has not been modified by this branch.
- Verified head: `3df39e5cc0ff8ef97f278ed3d0d642399d4b1302`.
- Code head `3df39e5cc0ff8ef97f278ed3d0d642399d4b1302` passed exact-head GitHub Actions run #47834474751: manifest/resource validation, `testDebugUnitTest`, and `assembleDebug`. Release signing and Play Store AAB steps were skipped because permanent release signing is not configured.
- Subsequent commits after the validated code head update only README and project documentation/tracker records. The latest PR-head Actions run is being revalidated; check the live PR status before merge.
- Uploaded CI artifacts: debug APK artifact `16066497847`; Room schema artifact `16066587504`. Run: https://github.com/acctnaveen/family-personal-accounting-V1/actions/runs/47834474751
- Additional accounting defect found and fixed: deactivating a ledger after historical postings caused GeneralLedgerIntegrityValidator to quarantine those historical entries. Historical inactive ledgers now remain valid for reports; inactive ledgers remain blocked for new posting. Ledger Statement, Ledger/Cash/Bank Book and credit-card historical balances/statements include inactive ledgers where history is relevant.
- Day Book visible rows, Day Book PDF/XLSX exports and P&L detail rows now identify the current ledger in Particulars, so the running-balance owner is clear.
- Schedule automation: schedule records can now link bank/cash, category/interest and loan/card liability ledgers; SMS Review suggests matching active schedules using merchant/alias, amount, direction and due-date evidence. Applying a suggestion only pre-fills ledgers/purpose; the user still confirms the voucher. A selected schedule advances only after successful posting. Failed/reminder/informational SMS never match.
- No Room schema version change was required for these additions; existing schedule ledger-link fields are now exposed and used.
- The source inventory remains 307 tracked file blobs, 244 Kotlin files, 49 feature Kotlin files and 67 unit-test Kotlin files. The project has no Android instrumentation-test files. CI validates unit tests and a debug build; it does not certify phone UI, SMS permissions, populated books, spreadsheet-app opening or backup/restore on a device.
- Personal-only scope remains fixed. Merchant names in spending analysis refer to household/personal transactions; no business sales/purchases, inventory, GST, payroll, supplier/customer or invoicing module was introduced.

### Remaining acceptance (not certified by CI)

1. Install the exact-head APK on an Android phone and exercise SMS permission setup, manual GL mapping, regular/card/EMI posting, schedule matching/advancement and duplicate protection.
2. Reconcile populated PNB/HDFC/credit-card statements against the posted GL, including opening balances and same-day posting sequence.
3. Compare visible rows and Excel rows for every report destination, then open/share workbooks in Android spreadsheet apps.
4. Complete accessibility, large-text, small-screen, backup/restore and real-data upgrade acceptance.
5. Review the final PR diff and merge only after the owner accepts these remaining device/data checks.


### Complete PR #117 changed-file inventory (49 files)

- Product/docs: `README.md`, `docs/CONTINUOUS_PROJECT_HANDOVER.md`, `docs/MASTER_IMPLEMENTATION_TRACKER.md`, `docs/PERSONAL_ACCOUNTING_FINAL_OVERHAUL_AUDIT_2026-12-07.md`, `docs/PRODUCT_DIRECTION_2026-12-05.md`.
- Core UI/navigation: `core/navigation/NavigationGraph.kt`, `core/ui/theme/Color.kt`, `core/ui/theme/Theme.kt`.
- Data/accounting: `data/repository/CreditCardStatementRepository.kt`, `domain/accounting/BankLedgerBalanceCalculator.kt`, `CreditCardBalanceCalculator.kt`, `DraftTransactionPostingService.kt`, `FinancialReportCalculator.kt`, `FinancialScheduleMatcher.kt`, `FinancialScheduleOccurrenceCalculator.kt`, `GeneralLedgerIntegrityValidator.kt`.
- Account/loan screens: `AccountsScreen.kt`, `BankAccountsScreen.kt`, `BankReconciliationScreen.kt`, `BankStatementImportScreen.kt`, `BankTransactionMatchingScreen.kt`, `CreateLedgerScreen.kt`, `LedgerStatementScreen.kt`, `OpeningBalanceScreen.kt`, `PostedOpeningBalanceCorrectionScreen.kt`, `FinancialScheduleManager.kt`, `PermissionSetupScreen.kt`.
- Reports: `BudgetScreen.kt`, `DetailedTrialBalanceScreen.kt`, `ExpenseAnalysisScreen.kt`, `FamilySpendingReportScreen.kt`, `FinancialReportExportService.kt`, `LedgerBookScreen.kt`, `MerchantSpendingReportScreen.kt`, `ProfitLossDrilldownScreen.kt`, `RecurringPatternReportScreen.kt`, `ReportsHubScreen.kt`, `ReportsScreen.kt`.
- Transactions: `SmsReviewScreen.kt`, `TransactionsScreen.kt`, `VoucherHistoryScreen.kt`.
- Regression tests: `CreditCardStatementRepositoryTest.kt`, `BankLedgerBalanceCalculatorTest.kt`, `CreditCardBalanceCalculatorTest.kt`, `DraftTransactionPostingServiceTest.kt`, `FinancialReportCalculatorTest.kt`, `FinancialScheduleMatcherTest.kt`, `FinancialScheduleOccurrenceCalculatorTest.kt`, `GeneralLedgerIntegrityValidatorTest.kt`.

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
