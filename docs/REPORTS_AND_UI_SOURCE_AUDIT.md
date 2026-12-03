# Reports and UI Source Audit — 3 December 2026

## Scope reviewed
- `feature/reports/ReportsHubScreen.kt`
- `feature/reports/ReportsScreen.kt`
- `feature/transactions/VoucherHistoryScreen.kt`
- `feature/accounts/AccountsScreen.kt`
- `feature/accounts/OpeningBalanceScreen.kt`
- `feature/family/FamilyMembersScreen.kt`
- `feature/loans/LoansScreen.kt`
- `feature/settings/SettingsScreen.kt`
- `DatabaseProvider.kt`
- `docs/FINANCIAL_REPORT_ENGINE_RULES.md`
- `docs/DATABASE_DESIGN.md`
- `AndroidManifest.xml`

## Confirmed existing capabilities
- Reports are calculated from posted financial journal records through `FinancialReportRepository`; SMS drafts and imported statement rows are not the report source.
- Financial Reports screen contains Profit & Loss, Trial Balance, Balance Sheet, Ledger Balances, Day Book and Cash Flow sections, Indian financial-year shortcuts, custom date range selection, integrity warnings and drill-down requests.
- Trial Balance has a dedicated detailed report destination.
- Voucher History shows posted voucher numbers, dates, narration, debit/credit totals, ledger-wise Dr/Cr lines and reversal action.
- Accounts exposes Opening Balances, Chart of Accounts, Banking, Assets, Family and Loans & Cards.
- OpeningBalanceScreen selects active postable leaf ledgers and uses OpeningBalanceService.
- FamilyMembersScreen supports member records and expense allocations.
- LoansScreen includes a personal loan register and an EMI estimator.
- Settings includes PIN/biometric app lock, SMS settings, encrypted backup and restore, financial year/currency information and privacy guidance.
- DatabaseProvider registers forward migrations 1→2 through 9→10.

## Gaps requiring implementation or owner/device validation
- Several report catalogue entries intentionally open one grouped Financial Reports screen. The UI should identify the selected report and bring the user to the matching section, rather than making the user search/scroll through unrelated statements.
- Confirm all report sections have complete detail rows, correct date basis, export and exact drill-down. Do not create a second calculation engine.
- Settings contains a stale family/profile placeholder even though family management is available under Accounts > Family.
- Recurring-pattern detection is not a persistent schedule manager. Recurring schedules need a model, due-date workflow and explicit payment matching before implementation.
- Credit-card liability balances are derived from ledgers, but a full statement cycle/due/minimum-payment workflow is not established by the reviewed screen.
- Loan EMI calculator estimates an amortisation schedule; a confirmed lender schedule and posted principal/interest split need a separate workflow.
- Family expense allocation is present; contributions and settlement between members are not yet demonstrated.
- Large-history performance needs measurement; avoid fetching every journal line into composable screens where repository queries can aggregate safely.
- Room schema snapshots and migration tests need checked-in schema artifacts and populated fixtures.
- Physical-device upgrade, SMS permission/disclosure, biometric and encrypted backup/restore checks remain required.
- Play Console SMS permission approval and privacy-policy publication are external owner actions; CI cannot complete them.

## Safety and scope
No schema change is justified by this audit alone. Do not add tables until recurring, credit-card, family-settlement or investment workflows have complete accounting definitions. Keep all work personal/family-only. Preserve posted history and use reversal/replacement for corrections.
