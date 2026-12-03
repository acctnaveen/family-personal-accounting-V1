# Family & Personal Accounting — Privacy Policy Draft

**Status:** Draft for product-owner review and publication. Replace the contact placeholder and publish this document at a public HTTPS URL before Play Store submission.

**Last reviewed:** 3 December 2026

## 1. Overview

Family & Personal Accounting is an offline-first personal and household finance application. It helps users record income, expenses, transfers, personal loans, assets, budgets, family allocations and account balances.

The current application processes accounting data locally on the Android device. It does not require a cloud account or cloud sync for its core accounting functions.

## 2. SMS access and purpose

SMS import is optional. If the user enables it, grants Android permission and accepts the in-app disclosure, the app may:
- receive new SMS notifications from supported bank/UPI/card senders; and
- scan the device SMS inbox when the user explicitly starts an import and selects a date range.

SMS access is used only for personal-money-management functionality:
- identify completed bank/UPI debits and credits;
- extract transaction amount, date, direction, reference, masked account suffix, sender and counterparty text when present;
- identify reminders, failed transactions, refunds, reversals and balance-only alerts so they can be filtered or reviewed appropriately; and
- create review drafts so the user can confirm the purpose and accounting treatment.

The app does not treat a person-to-person UPI payment as a loan, expense or income without sufficient evidence and user confirmation. It does not create posted vouchers from reminders, failed transactions or informational messages.

OTP/security messages, promotional messages and unrelated notifications are filtered from accounting workflows. The app must not use SMS content for advertising, profiling, unrelated analytics or another user's experience.

Google Play classifies SMS permissions as restricted and sensitive. SMS-based money management is a listed possible permitted use, subject to Play Console declaration and review/approval. Availability of this use case does not guarantee approval for this app. If approval is not obtained, the Play-distributed build must remove the restricted SMS permissions and retain manual entry and supported bank-statement import.

## 3. What information is stored

Depending on the features the user chooses, the app may store:
- original text of a recognised financial SMS for audit and review;
- extracted amount, date, direction, bank name, last four account digits, reference, sender and counterparty/narration;
- user-confirmed transaction purpose, ledger selection and accounting voucher;
- ledger/account balances, assets, budgets, family member labels, personal loan details and repayment information;
- imported bank statement rows and user-created accounting records; and
- app preferences such as the selected theme, PIN-lock setting and whether biometric unlock is enabled.

The app should not collect or store full bank account numbers, full card numbers, PINs, passwords or OTP values for accounting purposes. Users should not enter banking passwords or card PINs into the app.

## 4. Where information is processed

SMS parsing, transaction classification, accounting calculations and database operations are performed locally on the Android device in the current offline-first implementation. The app does not send SMS contents or financial records to an application server as part of the current release.

Users may explicitly export a backup file through Android's file picker. The current backup format uses password-based key derivation and AES-256-GCM authenticated encryption. A backup can contain sensitive financial records and recognised SMS text. The user must keep the backup password private and choose a secure storage location.

Older legacy JSON backup files may not be encrypted. Treat any such file as sensitive and store or transfer it securely.

## 5. Sharing and sale

The current app does not sell personal information or SMS contents and does not share SMS history with advertisers. No third party is intended to receive SMS contents for advertising, profiling or unrelated analytics.

The current app does not provide cloud sync. If future versions add cloud sync, crash analytics, diagnostics, advertising, external AI processing or other network services, this policy and the in-app disclosure must be updated before those services are enabled.

## 6. User choices and controls

- SMS import is optional.
- The user can decline SMS permission and continue with manual transaction entry and supported bank-statement import.
- Automatic incoming SMS import can be switched off in Settings.
- The user can review, correct, ignore or post recognised transaction drafts.
- The user can disable app PIN lock and optional biometric unlock using the supported settings flow.
- The user can create and export an encrypted backup.
- The user can revoke SMS permission through Android settings.

Revoking Android SMS permission prevents the app from reading new or historical SMS messages covered by that permission. The app should not attempt to bypass a denied permission.

## 7. Data retention and deletion

Financial records and recognised SMS drafts remain in the app's local database until the user clears app data, restores another backup, or uninstalls the app. Use the app's available ignore/correction workflows for individual transaction review. Exported backup copies are outside the app's control and must be deleted by the user from the selected storage location.

Posted accounting entries should be corrected through the app's supported reversal/correction process rather than silently altering financial history.

## 8. Security

The app uses Android application-private storage and Room/SQLite for local records. The optional app lock stores a salted, password-derived PIN verifier rather than the PIN itself. Optional biometric authentication is performed by AndroidX Biometric and the Android operating system; the app does not receive or store biometric templates or fingerprints.

**Important limitation:** The app lock is an access gate, not encryption of the live Room database. The current live database is not separately encrypted by the application. Users should protect their Android device with a secure screen lock and keep exported backup files private.

Encrypted backup files use AES-256-GCM with a password-derived key. Users must keep the password safe; the app cannot recover a forgotten backup password.

## 9. Children's information

The app is a personal finance tool and is not designed to collect children's personal information for advertising or profiling. Family member names/labels are entered by the account holder for household accounting.

## 10. Changes to this policy

This policy must be updated when app behaviour, permissions, data retention, backup, analytics, cloud sync, advertising or third-party integrations change. The effective date will be updated with each published revision.

## 11. Contact

Privacy questions and requests: **[Add the publisher's support email address before publication]**.

---

## Publication checklist (not part of the public policy)

- Replace the contact placeholder with a monitored support email.
- Publish at a stable public HTTPS URL.
- Link the same URL inside the app and in Play Console.
- Verify the Data safety form against the exact release APK/AAB and every bundled SDK.
- Complete the SMS permissions declaration and obtain Play review/approval before distributing a build that requests restricted SMS permissions.
- Verify the prominent in-app SMS disclosure appears before permission use and requires affirmative consent.
- Verify the privacy policy, Play Store listing and actual app behaviour describe the same SMS and financial-data handling.
- Do not claim that the live Room database is encrypted; only exported backups are encrypted in the current implementation.
