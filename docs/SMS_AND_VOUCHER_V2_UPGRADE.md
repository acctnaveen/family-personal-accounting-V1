# SMS and Voucher V2 Upgrade — Handover

Updated: 3 December 2026

## Product boundary

This is an offline-first Indian personal and family bookkeeping application. It is not a business accounting product. Do not add GST, sales/purchase invoicing, inventory, suppliers/customers, payroll or business operations.

## Repository state

- Repository: https://github.com/acctnaveen/family-personal-accounting-V1
- Working branch: `feature/family-ledger-drilldown-v2`
- Pull request: https://github.com/acctnaveen/family-personal-accounting-V1/pull/10
- Last verified code commit before this handover: `8817f04d8bfa7f821bb363e0e86f545360f07eae`
- Room schema version: 10
- No destructive migration was added by this upgrade.
- Do not merge into `main` until the remaining device and accounting acceptance checks pass.

## Changes implemented in this upgrade

### 1. Context-aware SMS amount extraction

New file:
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsAmountExtractor.kt`

The parser now routes amount extraction through this component. It:
- Handles INR/Rs/₹ values and Indian comma grouping.
- Uses the local SMS clause around each amount.
- Excludes available/closing balances, abbreviated Bal/Avl Bal, outstanding, card/credit limits, minimum due and total due.
- Ranks candidates using nearby transaction wording.
- Returns no amount when multiple candidates remain equally plausible; manual review is safer than guessing.

Tests added in `SmsTransactionParserTest.kt` cover balance footers, ambiguous amounts, minimum/total due and card-limit separation.

### 2. Additional financial-event classification

Updated:
- `SmsFinancialEventClassifier.kt`
- `SmsFinancialEventClassifierTest.kt`

Additional classification:
- Credit-card purchase wording such as “credit card purchase” even when the SMS does not use “debited”.
- Bank/service/annual/processing fees as bank-charge expenses.
- Incoming loan repayments as loan recoveries requiring borrower confirmation.

The classifier remains a suggestion engine. It does not post entries or infer that every UPI counterparty is a borrower.

### 3. Correct credit-card purchase posting

Updated:
- `DraftTransactionPostingService.kt`
- `SmsReviewScreen.kt`
- `SmsDraftImportService.kt`
- `DraftTransactionPostingServiceTest.kt`

A dedicated `postCardPurchaseDraft` path creates:
- Dr selected expense ledger
- Cr selected credit-card liability ledger

It does not credit/debit a bank ledger. The bank is affected only when the credit-card bill is paid. Card suffix digits are not used to create a false bank-account mapping.

### 4. Actual EMI split posting

A dedicated `postEmiDraft` path and review UI now require:
- Confirmed EMI purpose.
- Principal amount greater than zero.
- Interest and charges entered separately (zero is allowed).
- Principal + interest + charges exactly equal the original bank SMS amount.
- Active postable bank, loan-liability and required expense ledgers.
- An active TAKEN loan register linked to the liability ledger.
- Unambiguous loan-register selection when multiple loans share a ledger.

Posting creates:
- Dr Loan Liability — principal
- Dr Interest Expense — interest
- Dr Charges Expense — charges, when applicable
- Cr Bank — full EMI amount

The loan register outstanding balance is reduced by principal only. All voucher, journal lines, draft status and loan-register changes occur in one Room transaction. A mismatch or ambiguous loan selection creates no voucher.

### 5. Durable SMS background processing

New file:
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsImportWorker.kt`

Updated:
- `SmsReceiver.kt`
- `android-app/app/build.gradle.kts`

The receiver now reassembles incoming SMS segments and enqueues a WorkManager job. The worker calls the existing shared import service and retries transient import failures. The import preference and disclosure-consent checks remain in the receiver. Fingerprint deduplication keeps retries from creating duplicate drafts.

### 6. Regression tests

Added tests for:
- Context-aware SMS amount extraction.
- Card purchase classification.
- Bank fee classification.
- Loan recovery classification and confirmation.
- Correct card purchase double-entry posting.
- EMI split posting and principal-only loan register reduction.
- EMI total mismatch rejection.
- Ambiguous loan-register selection rejection.

## Accounting safety rules

- SMS remains evidence; it is not an automatic voucher.
- Unknown or person-to-person UPI purpose requires confirmation.
- Upcoming reminders, failed payments, balance alerts and mandates are not completed payments.
- Credit-card purchase and bill settlement are separate events; do not double-count expenses.
- EMI principal, interest and charges must be confirmed from the lender statement/schedule; never infer them from the total SMS.
- Own-account transfer requires both account sides and explicit confirmation; it posts one Contra voucher.
- Original SMS is retained in the draft.
- Existing posted voucher history remains auditable.

## CI verification

GitHub Actions run #742 passed:
- Android manifest/resource validation.
- JVM unit tests.
- Debug APK build.
- Room schema snapshot upload.

Run: https://github.com/acctnaveen/family-personal-accounting-V1/actions/runs/47062566841

Artifacts:
- Debug APK artifact ID: `15697763015`
- Room schema artifact ID: `15698745278`

The run skipped signed release APK/AAB creation. This debug build is not a Play Store release.

## Remaining work — do not mark complete

1. Refund and reversal workflow must link to original vouchers and avoid creating new income.
2. Opening-balance correction/replacement for an already-posted opening-balance voucher.
3. Full cross-source financial-event matching between bank SMS, UPI SMS, statement rows and lender/card confirmation messages.
4. Bank-specific SMS corpus testing across more issuers, languages, amount/date formats and card statement wording.
5. Bank statement reconciliation device tests and validation against real statement exports.
6. Loan disbursement and loan-given register lifecycle must be checked for duplicate principal tracking.
7. Credit-card account metadata, statement cycles, due dates and refund-to-card workflow.
8. Draft edit history and user-visible audit history for every corrected extraction and purpose change.
9. Compose UI/navigation regression tests, Room migration tests from all supported versions and backup/restore round-trip tests with populated real data.
10. Real-device SMS consent, permission, WorkManager retry, battery/background restrictions and duplicate-broadcast tests.
11. PIN/biometric app lock and encryption of the live database remain separate from encrypted backup.
12. Signed APK/AAB verification and Play Console SMS money-management permission approval before production release.

## Next verification steps

1. Install the run #742 debug APK on a test device with a backup of existing app data.
2. Import representative HDFC/PNB/SBI/ICICI debit and credit SMS, including a transaction followed by a balance footer.
3. Verify a credit-card purchase posts Dr Expense / Cr Card Liability and does not move bank balance.
4. Verify a sample EMI split exactly reconciles to the SMS total and reduces the linked loan outstanding only by principal.
5. Verify mismatched split, unknown purpose, duplicate SMS and ambiguous loan selection do not post.
6. Verify dashboard, Trial Balance, P&L, Balance Sheet, Cash Flow and ledger drill-down all reflect the same posted journal lines.
7. Export a backup, restore to a clean test install and reconcile table counts and balances before any production update.


## December 2026 follow-up: ledger hierarchy, manual SMS posting and EMI confirmation

### Chart of Accounts hierarchy
- The ledger editor allows a new bank/card/lender ledger below any active same-type group or subgroup, including a category with no children yet.
- A shared validator checks parent existence, active status, account-type agreement, self-parenting, circular ancestry and the four-level maximum.
- Repository create/update operations enforce the same rules, so UI filtering is not the only protection.
- A ledger with posted history cannot be moved to another parent or converted into a group; groups with active children cannot be deactivated.
- Group status is derived from having children; only active leaf ledgers are postable. Existing ledger IDs, codes, voucher references and historical balances are preserved.

### Manual SMS debit/credit mapping
- SMS review has an explicit manual mapping option with independent Debit and Credit ledger selectors.
- The user can choose any two different active posting ledgers, regardless of SMS direction or suggested purpose.
- The resulting voucher is a Journal voucher and uses the selected Dr and Cr sides exactly as previewed.
- Reminders, failed payments, balance/mandate alerts, refunds and reversals remain blocked from direct manual posting and require their dedicated workflow.
- Normal suggested expense/income posting and special EMI/card/contra workflows remain unchanged.

### Bank debit + lender payment receipt confirmation
- The matcher proposes a pair when a bank debit SMS and a lender receipt SMS have the same amount, close dates and matching counterparty wording; differing references prevent a match.
- Matching is suggestion-only. The user must inspect both original SMS messages and explicitly confirm.
- On confirmation, the lender acknowledgement is marked as duplicate evidence linked to the bank debit draft. It is not posted as a second receipt.
- The bank debit remains the single payment source. For an EMI, use the existing EMI split workflow and confirm principal, interest and charges from the lender schedule/statement; only principal reduces the loan register outstanding.
- UPI mandate, manual payment and scheduled EMI are all handled from the actual bank debit event; the payment channel does not create an additional accounting voucher.

### Opening balance reporting
- Opening balances remain dated journal vouchers and are included in cumulative Trial Balance and Balance Sheet balances on and after their effective date.
- Ledger Statements process opening balances in date order instead of applying every opening voucher before all other transactions.
- The opening-balance selector only offers active leaf Asset, Liability and Equity ledgers.
- Regression test: PNB opening Dr ₹100 on 30-Nov-2026 followed by a ₹20 bank credit on 03-Dec-2026 produces ₹80 Dr closing balance.
