# Family Accounting — Privacy Policy

**Last updated: 30 November 2026**

> **Before production publication:** Publish this policy at a stable public HTTPS URL and enter that URL in Google Play Console. Add a monitored developer contact email to the Play Store listing.

## 1. About this app

Family Accounting is an offline-first personal and household finance application. It helps users record income and expenses, manage ledgers and budgets, review bank transactions, prepare accounting vouchers, import bank statements, and maintain personal financial records.

The app is not a bank, payment service, credit provider, or tax filing service.

## 2. Information processed on your device

Depending on the features you choose to use, the app may store:

- Financial records you enter, including ledgers, opening balances, income, expenses, transfers, vouchers and journal entries.
- Bank and transaction details such as bank name, account suffix (last four digits only where available), transaction amount, date, reference, merchant/party and narration.
- Recognised transaction SMS content and sender address, where required to show the imported transaction draft for your review.
- Bank statement rows that you select for import.
- Budgets, assets, loan details, family-member names and expense allocations that you enter.

The app stores money as integer paise to preserve accounting accuracy.

## 3. SMS permissions and processing

SMS import is optional. If you enable it and grant Android's SMS permissions:

- `READ_SMS` is used when you choose to import existing inbox messages.
- `RECEIVE_SMS` is used to receive new incoming SMS messages while automatic import is enabled.
- The app locally analyses messages to identify supported bank and UPI transaction notifications.
- Recognised transaction messages can be saved as drafts with the original message text so you can inspect the source before posting.
- Non-transaction messages such as OTPs, offers, reminders and unrelated service alerts are intended to be ignored.
- SMS import does not send messages and does not make payments or transfer money.
- Imported transactions remain drafts until you review and post them.

You can disable automatic SMS import in the app settings and revoke SMS permissions through Android settings. If you deny or revoke permission, SMS import features that need that permission will not work; manual entry and supported file imports remain available.

Google Play treats SMS permissions as restricted permissions. The app will be submitted under the SMS-based money-management use case, which is subject to Google Play's declaration review and approval.

## 4. Where information is stored and shared

The app is designed to store its accounting database locally on your device. The current app build does not include a developer-operated account, cloud sync service, advertising SDK, or analytics service, and does not request the Android Internet permission.

The app does not transmit your financial records or SMS content to the developer or to third parties.

You may choose to export a JSON backup using Android's file picker. The destination is selected by you. A backup file contains sensitive financial and transaction information; if you move or share that file using another app or service, that app or service's privacy policy will apply. The developer does not receive the exported file.

## 5. Retention and deletion

Your app database remains on your device until you delete the app's data or uninstall the app. You can remove individual records using the app's available functions.

JSON backup files that you export are separate files. Deleting app data or uninstalling Family Accounting does not delete copies that you previously exported, moved or shared. Delete those files separately from the location where you saved them.

## 6. Security

The app uses Android's application-private storage for its local database and does not enable Android automatic cloud backup for the app database. Protect your device with a secure screen lock and keep exported backup files in a secure location. No method of local electronic storage is completely risk-free.

## 7. Children's information

Family Accounting is a personal finance tool for the account holder. A user may enter family-member names and allocate household expenses. The app is not designed to collect information directly from children or to provide child-directed online services.

## 8. Changes to this policy

This policy may be updated when app features, permissions or legal requirements change. The latest version and its effective date will be published at the policy URL shown in the app's store listing.

## 9. Contact

For privacy questions or requests, contact:

**Support and privacy requests:** [Family Accounting GitHub support page](https://github.com/acctnaveen/family-personal-accounting-V1/issues/new)

Please do not include bank account numbers, SMS text, passwords, or other sensitive financial information in a public issue. Use the Play Store developer contact email for private requests.

**App:** Family Accounting
