# Personal Financial Event Engine — Project Handover

Last updated: 2026-12-01

## Purpose and product boundary

This is the durable handover for the personal/family accounting upgrade requested by the product owner. The app is for **personal and household finance only**. Do not add GST, sales, purchase orders, stock, suppliers/customers as business parties, payroll, or business accounting workflows.

The central rule is:

> A bank/UPI SMS describes evidence of a money movement. It does not, by itself, establish the purpose of that movement.

A person-to-person UPI debit or credit must never be presumed to be a loan. It may be a personal expense, purchase, shared expense, contribution, family transfer, gift/support, loan given/received, loan repayment/recovery, refund, reimbursement, sale proceeds, or another purpose. Ask the user when reliable evidence does not establish the purpose.

## Repository and working state

- Repository: https://github.com/acctnaveen/family-personal-accounting-V1
- Stable starting point inspected: `main`, commit `d1c5926bb48f4553db1979d38821b221e9192fb7`
- Working branch created for this upgrade: `feature/personal-financial-event-engine`
- This work must be based on the latest `main`, not the older V1.7 feature branch.
- Room database version inspected on main: 8; this branch advances it to 10 using forward migrations 8→9 and 9→10.
- Update the database design document and keep migration history aligned with the Room schema.
- Existing architecture: Kotlin, Jetpack Compose, Room, coroutines/Flow, offline-first, integer paise, double-entry journals.
- Do not use destructive Room fallback or discard existing user data. Every schema change requires a forward migration and migration tests.

## User requirements captured

1. Personal UPI payments and receipts have many possible purposes. Never assume every P2P transfer is a loan.
2. A user may pay someone, receive money from someone, give a loan, receive a loan, repay a loan, recover a loan, split a shared expense, give/receive a gift, reimburse someone, pay for a purchase/service, or transfer family money.
3. The same person may be associated with different purposes on different transactions. Learning is a suggestion, not a permanent rule.
4. SMS may describe a completed debit/credit, failed transaction, reversal, refund, reminder, upcoming EMI, due bill, mandate, balance, card statement, or informational/promotional message.
5. Upcoming EMI reminders and actual EMI debits are different events. A reminder must not create a payment voucher.
6. Loan EMI principal, interest and charges must not be guessed from the total SMS amount. Use a confirmed schedule/statement or ask the user.
7. Bank SMS, UPI app SMS, card SMS and statement rows can describe the same transaction. Link them to one financial event and one voucher at most.
8. Preserve original SMS/evidence, duplicate protection, audit trail, reversal/correction history, privacy and backup/restore.
9. Keep everyday personal finance screens simple. Debit/credit and journal details belong in advanced accounting.
10. All processing must remain offline-first where practical. Never send raw SMS history to an external AI service by default.

## Implemented in this working branch

### Production files created or updated in the current implementation

The first foundation commit has since been extended with import, persistence, review, posting and backup integration. The current work remains an incremental upgrade, not a claim that every item in the full roadmap is complete.


`android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsFinancialEventClassifier.kt`

Added a pure Kotlin, conservative first-pass event classifier. It distinguishes:
- actual debit and actual credit;
- upcoming reminders;
- failed transactions;
- reversals and refunds;
- balance-only information;
- mandate information;
- non-financial messages;
- explicit loan disbursement, explicit loan repayment and actual EMI debit;
- person-to-person UPI transactions with unknown purpose and mandatory purpose confirmation.

It deliberately does not post vouchers. It returns a structured classification, direction, suggested purpose, counterparty type, confirmation requirement, voucher eligibility and explanation.

### Other files now updated

- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/entity/DraftTransactionEntity.kt` — stores event kind, suggested purpose, counterparty type, confirmation requirement, user-confirmed purpose and classification explanation.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/database/AppDatabase.kt` — Room schema version 10 and non-destructive migrations 8→9 (SMS purpose metadata) and 9→10 (personal loan register).
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/database/DatabaseProvider.kt` — registers migrations 8→9 and 9→10.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsTransactionParser.kt` — retains amount-bearing upcoming EMI reminders and failed payment messages as non-postable evidence.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsDraftImportService.kt` — classifies imported SMS and saves event metadata with the draft.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/DraftTransactionPostingService.kt` — requires purpose confirmation for ambiguous transfers; supports selected loan-given, loan-received, loan-repayment and loan-recovery account types; blocks reminders, failed transactions, EMI totals without split, card purchases and unmatched own-account transfers.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/SmsReviewScreen.kt` — asks the user for the purpose of person/unclear transfers, supports different loan/expense/income choices, explains classification and selects the appropriate ledger type.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/backup/BackupFileModel.kt`, `BackupJsonCodec.kt`, `BackupRepository.kt`, and `data/local/dao/BackupDao.kt` — include draft classification and personal loan register data, use database version 10, and default absent fields/sections for older backups.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/entity/PersonalLoanAccountEntity.kt` and `data/local/dao/PersonalLoanAccountDao.kt` — store loans given/taken, principal, outstanding, optional interest, EMI, due date, notes and linked receivable/payable ledger.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/loans/PersonalLoanRegisterSection.kt` and `feature/loans/LoansScreen.kt` — add a personal loan register with separate money lent/borrowed totals and optional ledger mapping.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/settings/SmsImportSettingsCard.kt` — show a prominent explanation and require affirmative user consent before requesting SMS permissions, including when Android permission had previously been granted.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsReceiver.kt` — blocks background SMS processing unless automatic import is enabled and the new disclosure consent has been recorded.
- `docs/PRIVACY_POLICY_DRAFT.md` — draft disclosure of SMS and personal financial data processing, local storage, backup handling and user controls; publisher contact and public HTTPS URL still need to be supplied.
- `docs/PLAY_STORE_RELEASE_CHECKLIST.md` — documents Google Play's SMS-based money-management exception, declaration and review requirements; permission eligibility is not guaranteed.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/DraftTransactionPostingService.kt` — reduce linked loan outstanding on principal-only repayments/recoveries inside the same database transaction as voucher posting.
- `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsTransactionGrouping.kt` and its test — prevent unresolved or differently purposed person transfers from being batch-grouped together.
- `android-app/app/src/test/java/com/acctnaveen/familyaccounting/domain/accounting/SmsTransactionParserTest.kt` — tests amount-bearing upcoming EMI reminder parsing.
- `android-app/app/src/test/java/com/acctnaveen/familyaccounting/domain/accounting/DraftTransactionPostingServiceTest.kt` — tests that ambiguous person-to-person transfers cannot post before purpose confirmation.
- `android-app/app/src/test/java/com/acctnaveen/familyaccounting/data/backup/BackupJsonCodecTest.kt` — tests backup round-trip of user-confirmed purpose and classification metadata.

### Important remaining integration status

The classifier is now wired into single-message and inbox batch import through the shared SMS draft import service, Room persistence, the SMS review UI, purpose-aware posting checks and backup/restore. A personal loan register is also available for loans given and taken, with optional receivable/payable ledger mapping and linked principal repayment/recovery balance updates. However, this is **not yet the complete advanced personal accounting app**. A recurring-payment schedules/matching, actual split-EMI allocation UI, event-level cross-source matching, merchant/person master learning, automatic ledger linking for new loan disbursements, and complete reports/dashboard integration remain to be implemented and tested. Do not describe the whole requested feature as complete until the remaining work below is done and verified by CI and device testing.

## Target financial event model

Keep these concepts separate:

- **Evidence**: raw SMS, bank statement row, UPI notification or lender/card alert.
- **Financial event**: one real-world occurrence of money movement or an expected obligation.
- **Purpose**: why the money moved (expense, gift, loan, repayment, shared expense, etc.).
- **Accounting posting**: journal/voucher created from a confirmed financial event.
- **Schedule**: an expected future EMI, bill, subscription or investment.
- **Match**: a relationship between multiple evidence records and one event.

Suggested event lifecycle:

`IMPORTED -> CLASSIFIED -> NEEDS_PURPOSE / NEEDS_MATCH -> READY_TO_POST -> POSTED`

Other terminal or exception states:
`REMINDER_ONLY`, `FAILED`, `DUPLICATE`, `IGNORED`, `REVERSED`, `REVIEW_REQUIRED`.

Never treat a reminder as a completed transaction. Never auto-post a person-to-person UPI transfer with unknown purpose.

### Purpose catalogue

- `PERSONAL_EXPENSE`
- `PURCHASE`
- `SHARED_EXPENSE`
- `FAMILY_TRANSFER`
- `GIFT_OR_SUPPORT`
- `LOAN_GIVEN`
- `LOAN_RECEIVED`
- `LOAN_REPAYMENT`
- `LOAN_RECOVERY`
- `EMI_PAYMENT`
- `CARD_PURCHASE`
- `CARD_BILL_SETTLEMENT`
- `BILL_PAYMENT`
- `BANK_CHARGES`
- `OWN_ACCOUNT_TRANSFER`
- `REFUND`
- `SALARY_OR_INCOME`
- `INTEREST_INCOME`
- `REIMBURSEMENT`
- `PERSONAL_ASSET_PURCHASE`
- `UNKNOWN`

Do not assume this catalogue is exhaustive; allow a user-defined purpose/narration without creating business accounting concepts.

## File-by-file implementation map

Paths below are repository-relative. Marked **NEW** files are proposed unless already created in this branch. Inspect the current file before editing; preserve existing behavior and APIs unless a migration/refactor is explicitly planned.

### A. SMS understanding and evidence ingestion

1. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsTransactionParser.kt`
   - Keep amount/date/account/reference extraction.
   - Return or compose the new event classification.
   - Add explicit status detection for pending, success, failed, reversed, refunded and future-scheduled messages.
   - Do not classify a generic person UPI transfer as a loan.
   - Avoid relying on one bank's exact SMS wording; use conservative phrase patterns and sender/account evidence.
2. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsFinancialEventClassifier.kt` — **created**
   - Expand event taxonomy and add tested pattern families.
   - Keep the class pure and deterministic; no Android or Room dependency.
3. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsDraftImportService.kt`
   - Classify before creating drafts.
   - Persist reminder-only and failed/unknown classifications as non-postable review evidence when appropriate, instead of silently dropping useful upcoming obligations.
   - Keep balance-only alerts out of voucher creation.
   - Preserve raw message and sender metadata.
   - Do not silently auto-post.
4. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsInboxImportService.kt`
   - Ensure bulk historical import uses the same classifier and duplicate rules.
   - Run large imports off the main thread with progress and cancellation-safe batches.
5. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsReceiver.kt`
   - Keep receiver lightweight; enqueue/process safely and do not perform heavy work on the broadcast thread.
6. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/SmsTransactionGrouping.kt`
   - Group multiple alerts for one transfer using UTR/RRN/reference, account, amount, date and direction.
   - Avoid grouping separate same-amount transfers without adequate evidence.
7. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/BankTransactionMatcher.kt`
   - Link SMS, UPI and statement evidence to one event.
   - Keep ambiguous matches as suggestions requiring confirmation.

### B. Room persistence, migration and backup

8. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/entity/DraftTransactionEntity.kt`
   - Add nullable/defaulted event classification, purpose, counterparty type, confirmation status and financial-event link fields only after compatibility review.
   - Keep existing drafts readable and migratable.
9. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/database/AppDatabase.kt`
   - Add normalized event/person/merchant/loan/schedule entities only where required.
   - Increment Room version from 8 only with complete migration(s).
   - Add explicit migration 8->9 (or later sequential migrations if schema scope requires it); never use destructive migration.
10. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/database/DatabaseProvider.kt`
    - Register every forward migration.
11. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/dao/DraftTransactionDao.kt`
    - Add indexed queries for event state, unresolved purpose, linked financial event and matching candidates.
12. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/backup/BackupFileModel.kt`
    - Add new collections/fields with backwards-compatible defaults.
13. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/backup/BackupJsonCodec.kt`
    - Export/import every new table and event field.
    - Maintain old backup format compatibility and validate referential integrity.
14. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/backup/BackupRepository.kt`
    - Include all new DAO collections in atomic backup/restore.
15. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/data/local/dao/BackupDao.kt`
    - Include new entities in clear/insert/restore operations in a safe dependency order.

Proposed normalized entities/DAOs (reuse existing records where equivalent; do not duplicate a current table unnecessarily):
- **NEW** `data/local/entity/FinancialEventEntity.kt` and `data/local/dao/FinancialEventDao.kt`: one canonical event, state, direction, purpose, amount, date, counterparty, confidence, approval and posted voucher link.
- **NEW** `data/local/entity/FinancialEvidenceEntity.kt` and `data/local/dao/FinancialEvidenceDao.kt`: original SMS/statement evidence linked to an event; fingerprint and source type.
- **NEW** `data/local/entity/PersonEntity.kt` and `data/local/dao/PersonDao.kt`: people/relationships, aliases and optional contact label. Avoid collecting contacts without consent.
- **NEW** `data/local/entity/MerchantEntity.kt` and `data/local/dao/MerchantDao.kt`: merchant identity, aliases and category. Existing `MerchantCategoryRuleEntity` is a rule table, not necessarily a merchant master.
- **NEW** `data/local/entity/LoanAccountEntity.kt`, `LoanScheduleEntity.kt`, `LoanRepaymentAllocationEntity.kt` and corresponding DAOs: loan parties, direction, principal, interest terms, schedule and allocation.
- **NEW** `data/local/entity/RecurringScheduleEntity.kt` and `RecurringScheduleDao.kt`: EMI/bill/subscription expected dates and matching status.

### C. Domain accounting and posting

16. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/DraftTransactionPostingService.kt`
    - Reject posting when purpose is unresolved or event is reminder/failed/duplicate.
    - Build posting lines by confirmed purpose, not just debit/credit direction.
17. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/VoucherPostingService.kt`
    - Share validation, numbering and journal insertion with SMS posting where possible.
    - Keep all posting atomic and double-entry balanced.
18. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/VoucherReversalService.kt`
    - Link reversals to the original voucher and preserve audit history.
19. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/VoucherNumberGenerator.kt`
    - Ensure one consistent, concurrency-safe voucher numbering path.
20. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/ExpenseVoucherLinesBuilder.kt`
    - Merchant remains transaction metadata; do not create a fake merchant payable for an immediately paid purchase.
21. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/domain/accounting/LoanEmiCalculator.kt`
    - Reuse for schedules; do not treat a calculated estimate as actual bank allocation.
22. **NEW** `domain/accounting/FinancialEventPostingPlanner.kt`
    - Convert confirmed purpose into balanced journal-line instructions.
    - Provide preview from the exact same lines that posting consumes.
23. **NEW** `domain/accounting/LoanAccountingService.kt`
    - Given/received loan, partial repayment/recovery, interest and outstanding principal.
24. **NEW** `domain/accounting/RecurringPaymentMatcher.kt`
    - Match reminder/schedule with actual debit and lender/card confirmation without duplicate vouchers.

Accounting rules:
- Loan given: Dr Loan Receivable / Cr Bank.
- Loan received: Dr Bank / Cr Loan Payable.
- Loan repayment: Dr Loan Payable / Cr Bank, with interest/charges separately debited when known.
- Loan recovery: Dr Bank / Cr Loan Receivable.
- Shared expense reimbursement: allocate/settle according to the user's confirmed meaning; not automatically loan.
- Gift/support: classify as gift/support, not loan or salary.
- Own-account movement: one Contra voucher when both sides are matched.
- Card purchase: expense/asset Dr, card liability Cr.
- Card bill settlement: card liability Dr, bank Cr; do not count the expense again.
- Refund: link to original purchase and reverse/adjust its category.
- EMI total alone is insufficient to infer principal/interest/fees split.

### D. Personal finance screens

25. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/SmsReviewScreen.kt`
    - Show purpose choices for ambiguous person-to-person transfers.
    - Debit and credit choices must differ appropriately.
    - One short purpose question; no technical debit/credit requirement.
    - Show original SMS and extracted details.
    - Show exact journal preview only in optional advanced details.
26. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/QuickEntryScreen.kt`
    - Ordinary-language expense/income/transfer/loan/gift/shared-expense entry.
    - Date picker, appropriate bank/cash source filtering, merchant metadata.
    - Preview generated from the same journal lines as posting.
27. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/transactions/TransactionsScreen.kt`
    - Keep manual journal as advanced accounting.
    - Add purpose-aware filters and event status.
28. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/loans/LoansScreen.kt`
    - Given/received tabs, party, principal, outstanding, repayment history, interest and due schedule.
29. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/dashboard/DashboardScreen.kt`
    - Show available cash/bank, income, spending, savings, upcoming EMI/bills, pending purpose questions and net worth.
    - Keep technical diagnostics/reconciliation details in a separate area.
30. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/reports/ReportsHubScreen.kt` and `ReportsScreen.kt`
    - Add person-wise UPI, purpose-wise transfer, loan given/received/outstanding, merchant-wise purchase, EMI and upcoming obligation reports.
    - Preserve advanced Trial Balance, Day Book, Ledger, Balance Sheet and P&L.
31. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/core/navigation/NavRoute.kt` and `NavigationGraph.kt`
    - Add screens/routes only when the screen is implemented and wired.
32. `android-app/app/src/main/java/com/acctnaveen/familyaccounting/feature/settings/SmsImportSettingsCard.kt`
    - Add opt-in auto-post settings, source import controls, confidence policy and privacy explanation.

### E. Tests and documentation

33. **NEW** `android-app/app/src/test/java/com/acctnaveen/familyaccounting/domain/accounting/SmsFinancialEventClassifierTest.kt` — created; expand.
34. `SmsTransactionParserTest.kt` — bank/UPI sender formats, event status, reminder and ambiguity regression cases.
35. `SmsDraftImportServiceTest.kt` — persistence, reminder-only evidence and duplicate imports.
36. `DraftTransactionPostingServiceTest.kt` — purpose gates and balanced posting.
37. **NEW** tests for FinancialEventPostingPlanner, loan accounting, schedule matching, migrations and backup compatibility.
38. `docs/PRODUCT_REQUIREMENTS.md` — update product scope and requirements.
39. `docs/DATABASE_DESIGN.md` — update schema version, entities, relations and migration history.
40. `docs/ARCHITECTURE.md` — document event/evidence/purpose/posting separation.
41. `docs/PLAY_STORE_RELEASE_CHECKLIST.md`, `docs/PRIVACY_POLICY.md`, `android-app/app/src/main/AndroidManifest.xml` — verify SMS permission eligibility, Play declarations, consent, data minimization and manual/statement import fallback. Do not assume READ_SMS/RECEIVE_SMS approval is guaranteed.

## Core classifier interface and posting safety

The classifier introduced in this branch returns a result shaped like:

```kotlin
data class SmsFinancialEventClassification(
    val eventKind: SmsEventKind,
    val direction: SmsMoneyDirection,
    val suggestedPurpose: SmsFinancialPurpose,
    val counterpartyType: SmsCounterpartyType,
    val requiresPurposeConfirmation: Boolean,
    val mayCreateVoucher: Boolean,
    val reason: String
)
```

A future review action should persist the user's explicit purpose and approval. For example:

```kotlin
if (event.requiresPurposeConfirmation && draft.confirmedPurpose == null) {
    return PostingResult.rejected("Please confirm the transaction purpose first.")
}
if (event.eventKind in setOf(UPCOMING_REMINDER, FAILED_TRANSACTION, BALANCE_INFORMATION)) {
    return PostingResult.rejected("This message is not a completed money movement.")
}
val lines = postingPlanner.buildLines(confirmedEvent, selectedAccounts)
validator.requireBalanced(lines)
postingService.post(lines) // exact same lines shown in preview
```

This is design guidance, not yet implemented production code. Adapt names to actual APIs when integrating.

## Acceptance criteria for calling the upgrade complete

- P2P UPI debit and credit never auto-classify as a loan.
- The user can classify the same person differently on separate transfers.
- A person/merchant learning rule is a suggestion and can be overridden.
- Upcoming EMI/bill/mandate reminders never create payment vouchers.
- Actual EMI debit is matched to one schedule; no duplicate voucher from lender confirmation.
- EMI principal/interest/charges are not invented from a total SMS.
- Failed payment creates no posted voucher.
- Reversal/refund links to the original event and preserves audit history.
- Bank SMS + UPI SMS + statement row for the same transfer produce at most one posted voucher.
- Own-account transfers create one Contra voucher when both sides are confirmed.
- Loan given/received/repayment/recovery update correct receivable/payable balances.
- Card purchase and card bill settlement are not double-counted as expense.
- Preview journal lines exactly equal posted journal lines.
- Old Room databases migrate without losing data.
- Old backup files restore; new backups include every new table.
- Large SMS imports do not freeze the UI.
- No raw SMS is transmitted to an external service by default.
- Automated tests and Android CI pass; real-device acceptance tests are recorded.
- Play Store SMS permission declarations and privacy disclosures are reviewed before release.

## Current verified checkpoint — 1 December 2026

- Branch: `feature/personal-financial-event-engine`
- Latest verified commit: `243942131fd4b0166d835ca21a769a1152b89df1`
- Pull request: https://github.com/acctnaveen/family-personal-accounting-V1/pull/8
- CI run: https://github.com/acctnaveen/family-personal-accounting-V1/actions/runs/46667239616
- CI result: **success** — 210 unit tests passed, manifest/resource validation passed, debug APK built and uploaded, Room schema snapshots uploaded.
- Debug APK artifact: `Family-Accounting-Debug-APK` (uploaded as a GitHub Actions artifact; expires 15 December 2026).
- Release signing and signed release APK/AAB steps were skipped because release-signing secrets were not configured/available in this run. This is not a Play Store release.
- No real-device migration/permission acceptance test has yet been recorded.

## Current status / next action

- [x] Inspect latest repository main branch and identify current Room version.
- [x] Create isolated branch `feature/personal-financial-event-engine`.
- [x] Add conservative pure Kotlin SMS event classifier.
- [x] Add initial classifier unit tests.
- [x] Wire classifier into the single-SMS import path.
- [x] Persist event classification and purpose confirmation fields with Room migration 8→9.
- [x] Add personal loan register entity/DAO and Room migration 9→10.
- [x] Add purpose confirmation to the SMS review screen for person/unclear transfers.
- [x] Add posting guards for ambiguous purpose, reminders, failed transactions, EMI total without a split, card purchase and unmatched own-account transfer.
- [x] Add loan given/received/repayment/recovery ledger-type posting paths.
- [x] Extend backup export/restore for draft classification and personal loan records with old-backup defaults.
- [x] Verify inbox batch import uses the same classifier by routing each SMS through the shared import service.
- [x] Add personal loan given/taken register UI and optional linked-ledger tracking.
- [x] Add in-app prominent SMS disclosure and explicit consent before permission requests; background receiver also checks consent.
- [x] Add privacy-policy draft and update Play Store SMS-permission compliance checklist.
- [ ] Add recurring schedule persistence and automatic reminder-to-debit matching.
- [ ] Add normalized person/merchant master learning and UI.
- [ ] Implement proper EMI principal/interest/charges allocation and recurring due-date matching.
- [ ] Implement cross-source event matching across SMS, UPI notifications and bank statements.
- [ ] Make all transaction previews use the exact same posting lines as the posting engine.
- [ ] Extend reports, dashboard, merchant/person learning, bank reconciliation and family-level drilldowns.
- [x] Run integrated CI: 210 unit tests, manifest/resource validation, debug APK build and Room schema snapshot upload all passed.
- [ ] Add explicit on-device migration tests from Room v8 and v9, then complete real-device SMS consent/permission and transaction posting acceptance tests.
- [ ] Configure permanent release signing and verify signed release APK/AAB artifacts.
- [ ] Complete Play Console SMS-based money-management permission declaration and wait for Google approval before distributing a build that requests SMS permissions.
- [ ] Replace privacy-policy contact placeholder and publish the policy at a public HTTPS URL.

**Next chat instruction:** Open this file first, inspect the latest head of `feature/personal-financial-event-engine`, compare it with `main`, inspect CI, then continue from the unchecked items. Do not restart the design discussion or assume the unimplemented items are already complete.
