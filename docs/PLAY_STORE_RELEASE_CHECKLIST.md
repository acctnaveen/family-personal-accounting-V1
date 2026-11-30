# Google Play release checklist

Status snapshot: 30 November 2026.

## Build and signing

- [x] CI builds the Android debug APK.
- [x] CI builds the signed release APK and Android App Bundle (AAB).
- [x] CI verifies the release APK signature and AAB signature.
- [ ] Upload the AAB to an internal testing track and install from Play testing.
- [ ] Complete a real-device smoke test on supported Android versions.
- [ ] Keep the upload keystore and recovery copy offline; never commit signing material.

## SMS-based money-management permission

The app declares `READ_SMS` and `RECEIVE_SMS` to import bank/UPI transaction messages for the core personal-money-management feature.

Google Play treats these as restricted, sensitive permissions. The Play policy lists SMS-based money management (for example, budget tracking) as a possible exception for `READ_SMS` and `RECEIVE_SMS`, subject to Play review and approval. Eligibility is not automatic.

Before production publication:

1. Complete the SMS permissions declaration in Play Console and select the SMS-based money-management use case if it is available for this app.
2. Explain that SMS transaction tracking is a core feature and why inbox/received-message access is required.
3. Make the Play Store description prominently describe the SMS-based money-management functionality.
4. Provide a clear privacy policy explaining what SMS data is read, what transaction data is retained, where processing occurs, and how users control/disable import.
5. Complete the Data safety form accurately for SMS and financial information.
6. Do not publish or prompt users for these permissions until the Play Console review confirms the permission use is approved.

If Google Play does not approve the declaration, remove SMS permissions and the SMS receiver before publishing; keep manual transaction entry and CSV bank-statement import available.

## Privacy and data protection

- [ ] Add a public privacy-policy URL and link it in Play Console and inside the app.
- [ ] Review the handling of raw SMS text, bank details and imported statement data.
- [ ] Add optional app PIN/biometric lock.
- [ ] Consider encrypting local database content and backup files.
- [ ] Add an encrypted-backup option and warn users that current JSON backups contain sensitive data.
- [ ] Confirm no financial or SMS data is sent to a server; disclose accurately if this changes.

## Functional acceptance

- [ ] Fresh install and first-launch welcome screen.
- [ ] Existing installation upgrade without loss of local data.
- [ ] Voucher creation, validation, numbering, reversal and re-posting.
- [ ] Trial balance, P&L, balance sheet, cash flow and drill-down against a hand-calculated sample book.
- [ ] SMS inbox import with date filters, duplicate handling and draft review.
- [ ] Bank CSV import, matching and reconciliation with real sample statements.
- [ ] Backup/restore round trip including merchant category rules.
- [ ] Test restore from older backup versions 1–7.
- [ ] Verify Contact Us call action and all screen navigation.
