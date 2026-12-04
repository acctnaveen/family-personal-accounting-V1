# Accounting Quality Gate — 4 December 2026

## Scope

This is a personal and family accounting application. This quality gate does not introduce business, GST, invoicing, payroll or enterprise-accounting workflows.

The work is additive and must preserve existing ledger IDs, voucher IDs, posted journal entries, opening balances and user data. No destructive database migration or automatic rewrite of posted vouchers is permitted.

## Implemented in this change

- Report navigation: selecting Profit & Loss, Trial Balance, Balance Sheet, Ledger Balances, Day Book or Cash Flow opens the financial report screen focused on that section.
- Report selector: users can switch between individual statements and All Reports without returning to the report catalogue.
- Settings accuracy: the obsolete message claiming family/profile functions are not yet available is replaced with the current Accounts > Family navigation guidance.
- Backup validation: every restored journal line must contain exactly one positive debit or credit amount; zero/zero and debit-plus-credit lines are rejected.
- Backup validation: every journal entry must contain journal lines and its debit total must equal its credit total before restore begins.
- Cash-flow date regression: tests cover transactions before, exactly on, and after both selected date boundaries, and verify opening + net movement = closing cash.

## Existing foundations retained and included in the quality gate

| Area | Existing implementation / automated coverage |
|---|---|
| Financial statements | FinancialReportCalculator tests cover period P&L, cumulative Trial Balance, Balance Sheet, signed refunds/reversals, abnormal balances, orphan lines and malformed journal lines |
| Cash flow | CashFlowCalculator tests cover operating movements, cash-to-bank transfers, opening/closing balances, invalid ranges and unbalanced journals |
| Opening balances | OpeningBalanceService and correction workflow preserve posted history through controlled voucher posting/reversal |
| Bank reconciliation | Matching, ambiguity, direction, date tolerance and reconciliation integrity tests |
| SMS | Parser, grouping, purpose classification, duplicate suppression and lender-confirmation matching tests |
| Backup and restore | AES-GCM encryption tests, backup round-trip and schema compatibility validation |
| App lock | PIN hashing/verification, disable authorization and biometric dependency tests |
| Database upgrades | Migration test upgrades every supported database version 1–9 to version 10 while checking core accounting rows and newer tables |

## Required release acceptance checks

### Accounting
- Verify Trial Balance debit equals credit for a known balanced dataset.
- Verify Balance Sheet assets equal liabilities plus equity, including accumulated current-period profit/loss.
- Verify P&L uses only the selected period while Trial Balance and Balance Sheet remain cumulative through the selected end date.
- Verify cash-to-bank transfers do not create cash-flow income or expense.
- Verify opening balances are effective from their entered date and do not affect earlier periods.
- Verify correcting an opening balance creates reversal/replacement history and does not edit or delete the original posted voucher.

### Bank and SMS
- Import the same bank statement twice; the second import must not create duplicate statement rows or vouchers.
- Verify exact amount/direction/date matching and ambiguous candidates remain suggestions, not automatic matches.
- Import the same SMS more than once; only one draft may be created for the same fingerprint.
- Verify a lender receipt confirmation can be linked to an existing bank debit but does not create a second cash payment.
- Verify unreviewed SMS remains a draft and never posts automatically.

### Backup, restore and security
- Export an encrypted backup and restore it to a clean test install; compare counts and sample ledger/voucher/journal balances.
- Try a wrong password and a corrupted/truncated backup; existing device data must remain unchanged.
- Restore a deliberately unbalanced or structurally invalid backup; validation must fail before database deletion.
- Verify app lock survives app restart and biometric unlock cannot bypass the PIN setup requirement.
- Run the full database migration test from every supported old version and confirm ledger, voucher, journal entry and journal line counts remain intact.

### UI/device verification
- Open each report from the Reports catalogue and confirm the correct report section is selected.
- Switch between each report chip and All Reports; confirm no report is blanked incorrectly.
- Change date filters, clear filters, rotate the device and return from a drill-down; selected report and date range should remain understandable and stable.
- Verify Settings directs users to Accounts > Family and backup/restore actions remain discoverable.
- Test on a small Android phone and a larger display; check horizontal report selector scrolling, labels, dialogs and buttons.

## Release signing dependency

The repository workflow can build and test the debug APK. A signed release APK / Play Store AAB requires a user-owned upload/keystore file and its passwords/alias to be configured as protected GitHub Actions secrets. Do not commit a keystore or passwords to the repository. Do not generate a replacement signing key for an already-published app; use the existing Play App Signing upload key or complete the documented key-reset process.

## Merge policy

- Merge only after the pull-request workflow passes unit tests, manifest/resource validation and debug APK build.
- Device-level checks remain a manual release acceptance step; CI success alone does not prove Android UI behavior.
- Do not merge legacy open pull requests solely because they are open. Compare each with current main and inspect its diff for duplicated or superseded functionality.
