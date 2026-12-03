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
- JSON backup/restore (including learned merchant auto-categorisation rules) and light/dark themes.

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
- Compile / target SDK: 36 (Android 16)
- JDK: 17
- Android Gradle Plugin: 8.10.1
- Gradle: 8.11.1

## Build locally

From the repository root:

    gradle -p android-app testDebugUnitTest
    gradle -p android-app assembleDebug

The debug APK is generated at:

    android-app/app/build/outputs/apk/debug/app-debug.apk

GitHub Actions validates Android XML resources, runs unit tests, builds the debug APK, and (when permanent signing secrets are configured) builds and verifies a signed release APK and Play Store AAB on pushes to main or manual release runs.

## Release signing

The workflow builds a signed release APK and AAB when these GitHub Actions secrets are configured:

- ANDROID_KEYSTORE_BASE64
- ANDROID_KEYSTORE_PASSWORD
- ANDROID_KEY_ALIAS
- ANDROID_KEY_PASSWORD

Never commit a keystore, password or signing backup to the repository. Keep the signing backup in a secure offline location.

## Project documents

- docs/FINAL_INTEGRATION_HANDOVER.md — current integration branch, completed changes, exact files and remaining acceptance checklist

- docs/PLAY_STORE_RELEASE_CHECKLIST.md — signing, SMS permissions, privacy and production acceptance checks

- docs/PRODUCT_REQUIREMENTS.md — product scope and accounting rules
- docs/ROADMAP.md — implementation status and remaining work
- docs/ARCHITECTURE.md — app structure
- docs/DATABASE_DESIGN.md — Room data model
- docs/CHART_OF_ACCOUNTS.md — seeded chart and posting examples
## V7 complete personal accounting upgrade

See `docs/V7_COMPLETE_PERSONAL_ACCOUNTING_UPGRADE.md` for the dual-mode product design, transaction-purpose catalogue, personal loan accounting rules, intelligent SMS/bank receiver, report catalogue, security requirements and release acceptance gates. V7 keeps Simple Mode for non-accountants and Professional Mode for accountants on the same accounting engine.
