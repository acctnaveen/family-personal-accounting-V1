# Family Ledger — Personal & Family Accounting

An offline-first Android application for Indian personal and household finance. Built with Kotlin, Jetpack Compose, Material 3 and Room.

## Product scope

- Personal income, expenses, transfers and credit-card payments.
- A hierarchical Indian personal chart of accounts: assets, liabilities, equity, income and expenses.
- Cash, bank, UPI, wallet, investment, property and loan ledgers.
- Double-entry vouchers, account statements and financial reports.
- Bank SMS review, statement import and transaction-level reconciliation.
- Personal asset register with valuation change, category budgets, loan EMI planner and credit-card outstanding summary.
- Family members and posted-expense allocation.
- JSON backup/restore and light/dark themes.

This is not business accounting software. Sales/purchase invoicing, inventory, GST, payroll and supplier/customer management are intentionally excluded.

## Accounting safety rules

- Posted vouchers must balance: total debit equals total credit.
- Monetary values are stored as integer paise.
- Group ledgers cannot receive postings.
- SMS and statement imports remain drafts until the user reviews and posts them.
- Bank-match suggestions require explicit user confirmation.
- Family expense allocations are reporting splits; they do not create duplicate journal entries.
- Backup restore is transactional and validates record relationships.

## Android project

The Android application lives in the android-app directory.

- Language: Kotlin
- UI: Jetpack Compose + Material 3
- Database: Room / SQLite
- Minimum Android version: API 26
- Compile / target SDK: 36
- JDK: 17
- Android Gradle Plugin: 8.9.1
- Gradle: 8.11.1

## Build locally

From the repository root:

    gradle -p android-app testDebugUnitTest
    gradle -p android-app assembleDebug

The debug APK is generated at:

    android-app/app/build/outputs/apk/debug/app-debug.apk

GitHub Actions runs unit tests and builds the debug APK on pushes and pull requests to main.

## Release signing

The workflow can build a signed release APK and AAB when these GitHub Actions secrets are configured:

- ANDROID_KEYSTORE_BASE64
- ANDROID_KEYSTORE_PASSWORD
- ANDROID_KEY_ALIAS
- ANDROID_KEY_PASSWORD

Never commit a keystore, password or signing backup to the repository. Keep the signing backup in a secure offline location. Release signing is deliberately disabled for pull-request builds so signing secrets are never exposed to PR code.

## Google Play release notes

Before production submission:

- Complete the SMS-based money-management permission declaration in Play Console. Approval is subject to Google's review; do not assume that declaring the use case guarantees approval.
- Publish a public privacy policy and enter its URL in Play Console.
- Complete the Data safety form accurately, including on-device financial data and user-initiated backup/export behavior.
- Complete the store listing, 512 × 512 app icon, screenshots, support contact and content rating.
- Upload the signed Android App Bundle (.aab), not the debug APK.

See [docs/PLAY_STORE_RELEASE_CHECKLIST.md](docs/PLAY_STORE_RELEASE_CHECKLIST.md).

## Project documents

- docs/PRODUCT_REQUIREMENTS.md — product scope and accounting rules
- docs/ROADMAP.md — implementation status and remaining work
- docs/ARCHITECTURE.md — app structure
- docs/DATABASE_DESIGN.md — Room data model
- docs/CHART_OF_ACCOUNTS.md — seeded chart and posting examples
