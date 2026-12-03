# Google Play release checklist

Status snapshot: 3 December 2026.

## Build and signing

- [x] CI builds the Android debug APK.
- [x] CI has produced a signed release APK and Android App Bundle (AAB) using the configured release-signing secrets (latest confirmed signed build: main workflow run #836).
- [x] CI verifies the release APK/AAB artifacts and signing output.
- [ ] Upload the AAB to an internal testing track and install from Play testing.
- [ ] Complete a real-device smoke test on supported Android versions.
- [ ] Keep the upload keystore and recovery copy offline; never commit signing material.

## SMS-based money-management permission

The app declares READ_SMS and RECEIVE_SMS to import bank/UPI transaction messages for its core personal-money-management functionality.

Google Play treats SMS permissions as restricted, sensitive permissions. Its policy lists SMS-based money management (for example, budget tracking) as a possible permitted use for READ_SMS, RECEIVE_SMS and related SMS permissions. This is subject to Play Console declaration and review/approval; eligibility is not automatic. See the official [SMS/Call Log permission policy](https://support.google.com/googleplay/android-developer/answer/10208820?hl=en) and [sensitive-information requirements](https://support.google.com/googleplay/android-developer/answer/16558241).

Before production publication:

1. Complete the SMS permissions declaration in Play Console and select the SMS-based money-management use case if it is available for this app.
2. Provide the in-app prominent SMS disclosure and obtain affirmative consent before requesting READ_SMS or RECEIVE_SMS. The Settings screen contains a disclosure gate; verify it on a clean install and after permission revocation.
3. Explain that SMS transaction tracking is a core personal-finance feature and why inbox/received-message access is required.
4. Make the Play Store description prominently describe the SMS-based money-management functionality.
5. Publish a clear privacy policy explaining which SMS messages are scanned, which financial details are retained, local processing, retention, backup and user controls.
6. Complete the Data safety form accurately for SMS and financial information, including all bundled SDKs.
7. Do not distribute a Play build that requests these restricted permissions until Play Console review confirms approval.
8. Do not use SMS data for advertising, profiling, unrelated analytics or sharing personal SMS history.

If Google Play does not approve the declaration, remove SMS permissions and the SMS receiver from the Play-distributed build before publication. Keep manual transaction entry and supported CSV bank-statement import available. Do not attempt to bypass a denied permission.

## Privacy and data protection

- [x] App PIN lock is implemented using a salted password-derived verifier.
- [x] Optional biometric unlock is implemented through AndroidX Biometric; the app does not store biometric templates.
- [x] Exported backups use password-derived AES-256-GCM encryption.
- [ ] Complete physical-device backup/restore round-trip, wrong-password, corrupted-file and interrupted-restore tests.
- [ ] Decide separately whether live Room database encryption is required. The current app lock is not database encryption; the live Room database is not separately encrypted by the app.
- [x] The app manifest does not declare INTERNET permission and the current product does not provide cloud sync.
- [ ] Replace the contact placeholder in the privacy policy, publish it at a stable HTTPS URL and link it in-app and in Play Console.
- [ ] Verify the Data safety form against the exact release APK/AAB and all bundled SDKs.
- [ ] Treat legacy unencrypted JSON backup files as sensitive and verify their restore path.

## Functional acceptance

- [ ] Fresh install and first-launch welcome screen.
- [ ] Existing installation upgrade without loss of local data.
- [ ] Voucher creation, validation, numbering, reversal and re-posting for every supported voucher type.
- [ ] Trial Balance, P&L, Balance Sheet, Cash Flow and drill-down against a hand-calculated sample book.
- [ ] SMS inbox import with date filters, disclosure consent, duplicate handling and draft review.
- [ ] Bank CSV import, matching and reconciliation with real sample statements.
- [ ] Confirm bank transfers and credit-card settlements do not double-count income or expenses.
- [ ] Backup/restore round trip including merchant category rules and personal loan accounts.
- [ ] Test restore from older backup formats and versions.
- [ ] Verify opening balance entry and correction through reversal/replacement.
- [ ] Verify biometric unlock and PIN fallback on physical devices.
- [ ] Verify all Reports Centre routes, date filters, exports and drill-downs.
- [ ] Verify app behaviour with a large transaction history and on supported Android versions.
