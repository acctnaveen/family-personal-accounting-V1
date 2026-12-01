# Family & Personal Accounting — Privacy Policy Draft

**Status:** Draft for product-owner review and publication. Replace the contact placeholder and publish this document at a public HTTPS URL before Play Store submission.

**Last reviewed:** 1 December 2026

## 1. Overview

Family & Personal Accounting is an offline-first personal and household finance application. It helps users record income, expenses, transfers, loans, assets, budgets and account balances.

The app is designed to process financial records locally on the user's device. It does not need a cloud account to provide its core accounting functions.

## 2. SMS access and purpose

If the user chooses to enable SMS import and grants Android permission, the app may read incoming SMS messages or scan the inbox to identify financial transaction notifications from banks, UPI services and card providers.

SMS access is used only for the app's personal-money-management functionality:
- identify completed bank/UPI debits and credits;
- extract amount, date, reference, masked account suffix, sender and counterparty text when present;
- identify upcoming EMI/bill reminders, failed transactions, refunds, reversals and balance-only alerts;
- create review drafts so the user can decide the correct accounting purpose.

A person-to-person UPI payment is not automatically treated as a loan, expense or income. The user is asked to confirm its purpose when it cannot be reliably identified.

OTP/security messages, promotional messages and unrelated notifications are filtered out and are not used for accounting.

## 3. What information is stored

Depending on the features the user chooses, the app may store:
- original text of a recognised financial SMS for audit/review;
- extracted transaction amount, date, direction, bank name, last four account digits, reference, sender and counterparty/narration;
- user-confirmed transaction purpose and accounting voucher;
- account/ledger balances, assets, budgets, family member labels, loan details and repayment information;
- imported bank statement rows and user-created records.

The app should not collect or store full bank account numbers, card numbers, PINs, passwords or OTP values for accounting purposes.

## 4. Where information is processed

SMS parsing, classification and accounting calculations are performed locally on the Android device. The app does not send SMS contents or financial records to an application server as part of the current offline-first implementation.

Users may explicitly export a backup file using Android's file picker. A backup can contain sensitive financial records and original recognised transaction SMS text. The user is responsible for choosing a secure storage location and protecting any exported copy.

## 5. Sharing and sale

The current app does not sell personal information or SMS contents and does not share SMS history with advertisers. No third party is intended to receive SMS contents for advertising, profiling or unrelated analytics.

If future versions add cloud sync, crash analytics, diagnostics or other network services, this policy and the in-app disclosure must be updated before those services are enabled.

## 6. User choices and controls

- SMS import is optional.
- The user can decline SMS permission and continue with manual transaction entry and supported bank-statement import.
- Automatic incoming SMS import can be switched off in Settings.
- The user can review, correct, ignore or post recognised transaction drafts.
- The user can create and export a backup and may clear local app data through Android settings.

Revoking Android SMS permission prevents the app from reading new or historical SMS messages covered by that permission.

## 7. Data retention and deletion

Financial records and recognised SMS drafts remain in the app's local database until the user clears app data, restores another backup, or uninstalls the app. Use the app's available ignore/correction workflows for individual transaction review. Exported backup copies are outside the app's control and must be deleted by the user from the selected storage location.

Posted accounting entries should be corrected through the app's supported reversal/correction process rather than silently altering financial history.

## 8. Security

The app uses Android application-private storage and Room/SQLite for local records. Users should protect their device with a secure screen lock and keep exported backup files private.

A future release may add app-level biometric/PIN protection and encrypted backups. Do not claim these protections are available until implemented and verified.

## 9. Children's information

The app is a personal finance tool and is not designed to collect children's personal information for advertising or profiling. Family member names/labels are entered by the account holder for household accounting.

## 10. Changes to this policy

This policy must be updated when app behavior, permissions, data retention, backup, analytics, cloud sync or third-party integrations change. The effective date will be updated with each published revision.

## 11. Contact

Privacy questions and requests: **[Add the publisher's support email address before publication]**.

---

## Publication checklist (not part of the public policy)

- Replace the contact placeholder with a monitored support email.
- Publish at a stable public HTTPS URL.
- Link the same URL inside the app and in Play Console.
- Verify the Data safety form matches the actual release build and every bundled SDK.
- Re-check Google Play's SMS/Call Log permission declaration and obtain approval before requesting the restricted permissions in the Play-distributed build.
- Confirm the in-app prominent disclosure appears before permission use, including for users who previously granted Android permission.
