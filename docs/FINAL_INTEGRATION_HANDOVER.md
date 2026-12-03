# Final Personal Accounting Integration — Handover

Updated: 1 December 2026

## Purpose and scope

This integration branch continues the existing Family & Personal Accounting V1 Android application. It is strictly for Indian personal and household finance. Do not add business accounting, GST, sales/purchase invoicing, inventory, payroll, suppliers/customers or business operations.

Repository: https://github.com/acctnaveen/family-personal-accounting-V1  
Integration branch: `feature/family-ledger-drilldown-v2`  
Current verified code checkpoint: `8817f04d8bfa7f821bb363e0e86f545360f07eae`.

Do not merge to `main` until the full test and acceptance checklist passes.

## Requirements carried forward

1. Preserve the original SMS and show it before posting.
2. Let the user confirm the transaction purpose; never assume a person-to-person UPI transfer is a loan or expense.
3. Suggest only valid posting ledgers based on purpose and direction.
4. Show exact Dr and Cr ledgers before posting.
5. Pair two bank SMS messages for the same own-account transfer and post exactly one Contra voucher, linked to both SMS drafts.
6. Never auto-confirm an uncertain match or silently discard ambiguous evidence.
7. Show bank-wise and consolidated bank book balances, and explain book-vs-bank gaps.
8. Show P&L totals, GL-wise totals, source-wise totals and voucher-line drill-down.
9. Show debit and credit ledger names on transaction and report detail lines.
10. Preserve existing records through forward-only Room migrations and compatible backup/restore.

## Changes made on this integration branch

### 1. Contra matching and posting

- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsContraMatcher.kt` — conservative candidate generation using equal amount, opposite direction, different bank account identity, date tolerance and compatible references.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/DraftTransactionPostingService.kt` — added `postConfirmedContraPair`; checks explicit confirmation, both draft states, direction, amount, INR currency, bank/account identity, references, date tolerance, linked active bank accounts and postable asset ledgers. Creates one balanced Contra voucher and atomically links both SMS drafts to it.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/SmsReviewScreen.kt` — shows possible own-account transfer pairs, both original SMS messages, confidence/reason and an explicit confirmation dialog. Requires both bank accounts to be linked before posting. Shows the saved Dr/Cr posting preview for normal SMS Payment/Receipt entries.
- `android-app/app/src/test/java/com/acctnaveen/familyaccounting/domain/accounting/SmsContraMatcherTest.kt` — matcher tests copied into the integration branch.
- `android-app/app/src/test/java/com/acctnaveen/familyaccounting/domain/accounting/DraftTransactionPostingServiceTest.kt` — added database-backed proof that confirmed two-SMS transfers create exactly one Contra voucher and link both drafts; added an unknown-purpose rejection test.

### 2. Profit & Loss drill-down

- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/ProfitLossDrilldownScreen.kt` — current Indian financial-year P&L total, income/expense GL-wise totals, source-wise totals (SMS, matched bank statement, or manual/other) and voucher-level detail showing every Dr/Cr ledger line.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/ReportsHubScreen.kt` — added the P&L Details tab.

### 3. Dr/Cr visibility

- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/VoucherHistoryScreen.kt` — voucher history cards now show each debit and credit ledger name and amount.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/SmsReviewScreen.kt` — posting preview shows the exact selected bank and counterpart ledgers; preview amount uses the persisted draft amount so it cannot misrepresent an unsaved edit.

### 4. SMS amount, classification and posting upgrades

- `SmsAmountExtractor.kt` — context-aware amount selection; excludes bank balances, card limits and statement due amounts; refuses equally plausible competing amounts.
- `SmsFinancialEventClassifier.kt` — additional credit-card purchase, bank fee and loan-recovery recognition; ambiguous loan recovery still requires confirmation.
- `DraftTransactionPostingService.kt` — dedicated credit-card purchase posting (Dr Expense / Cr Card Liability) and dedicated EMI split posting (Dr Loan Liability principal, Dr interest, Dr charges, Cr Bank).
- EMI posting requires a confirmed purpose, exact split-to-SMS total, active posting ledgers and an unambiguous linked TAKEN loan register. Loan outstanding reduces by principal only.
- `SmsReviewScreen.kt` — adds the EMI split review/post panel and credit-card purchase liability/expense selection.
- `SmsDraftImportService.kt` — does not create a bank-account mapping from a credit-card suffix.
- `SmsReceiver.kt` and new `SmsImportWorker.kt` — incoming SMS is queued for durable WorkManager processing; import consent checks and fingerprint duplicate protection remain in place.
- Added parser/classifier and Room-backed posting regression tests.

### 4. CI

- `.github/workflows/android-build.yml` — added this integration branch to push and pull-request triggers.

## Existing capabilities retained from the starting branch

- Kotlin, Jetpack Compose, Material 3 and Room; offline-first; integer paise.
- Purpose-aware SMS event classification and explicit purpose confirmation.
- Personal loan register, loan given/received/repayment/recovery handling.
- SMS consent disclosure and receiver consent checks.
- Bank statement import, reconciliation and book-vs-bank gap analysis.
- Dashboard bank-account summaries and consolidated linked bank balance.
- Schedules/reminders, merchant category learning, backup/restore and encrypted backup codec.
- Existing receipt, payment, contra and journal voucher workflows.

## Required remaining work — do not mark complete until verified

1. Extend Room-backed Contra tests for concurrent/double confirmation, late counterpart, duplicate/ambiguous pair, reminder exclusion, and reversal.
2. Ensure duplicate/uncertain SMS evidence remains visible for review; do not hide potentially distinct transactions merely because amount/date/merchant match.
3. Add a user-visible voucher-type decision in SMS review where more than one accounting workflow is valid; retain safe defaults and purpose-driven validation.
4. Complete the exact same posting-plan object for preview and posting across manual and all SMS workflows. The preview must never differ from the lines actually persisted.
5. Extend Dr/Cr ledger visibility audit to all activity cards, ledger books, day book, trial balance and exports.
6. Add P&L source matching tests and reconcile P&L, Trial Balance and Balance Sheet against hand-calculated books, reversals, refunds and transfers.
7. Add migration tests from every supported Room version, especially v8→v9→v10 and any later schema upgrade.
8. Add UI/navigation regression tests for Accounts, Reports, Quick Add, SMS review and voucher history; test large SMS imports off the main thread.
9. Complete app lock (PIN/biometric), local database encryption and audit-history design; encrypted backup alone is not equivalent to database encryption.
10. Verify backup/restore with populated real-device data and compare every table count, bank balance and voucher total.
11. Run the full signed release APK/AAB workflow on the final integration branch and verify signing identity and artifacts.
12. Complete real-device install/update, SMS consent/permission, bank reconciliation, voucher posting and backup/restore acceptance.
13. Publish the privacy policy with real publisher contact details and complete Google Play SMS-based money-management permission declaration/approval before release.

## Safety rules

- Never auto-post SMS or statement rows.
- Never infer purpose from UPI direction or counterparty name alone.
- Never post an upcoming reminder or failed payment as a completed transaction.
- Never infer EMI principal/interest/charges from a total SMS alone.
- Never double-count a credit-card purchase and its bill settlement.
- Never turn an own-account transfer into income or expense.
- Never use destructive Room migration or discard user data.
- Keep cloud sync optional and outside the core offline accounting workflow.

## Latest verification

- GitHub Actions run #742: https://github.com/acctnaveen/family-personal-accounting-V1/actions/runs/47062566841
- Verified commit: `8817f04d8bfa7f821bb363e0e86f545360f07eae`
- Unit tests: passed (`testDebugUnitTest`)
- Android manifest and resource validation: passed
- Debug APK build: passed
- Room schema snapshot upload: passed
- Debug APK artifact ID: `15697763015`; expires 17-Dec-2026
- Room schema artifact ID: `15698745278`; expires 2-Jan-2027
- Signed release APK/AAB steps were skipped in this run. This is not a signed Play Store release.
- Real-device acceptance: not yet performed.

See also `docs/SMS_AND_VOUCHER_V2_UPGRADE.md` for the detailed V2 change list and remaining release gates.

