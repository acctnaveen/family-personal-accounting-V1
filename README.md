# Family & Personal Accounting

An offline-first Android application for Indian personal and household finance, built with Kotlin, Jetpack Compose, Material 3 and Room.

## Product scope
Personal income, expenses, transfers, savings, loans, credit cards, assets, family allocations, budgets and financial reports. One unified workspace with guided entry and professional double-entry accuracy; there are no separate Simple/Professional modes. Not business accounting: sales/purchases, inventory, GST, e-invoicing/e-way bills, suppliers/customers and payroll are intentionally excluded.

## Accounting safety
- Posted vouchers must balance; money is stored in integer paise.
- Group ledgers cannot receive postings.
- Imported transactions remain drafts until reviewed and confirmed.
- Duplicate detection and match suggestions never silently create or post vouchers.
- Transfers are not income/expenses; loan principal and card settlement are not double-counted as expenses.
- Balances derive from posted journal lines.
- Pre-release test data may be reset. Before the first public release, establish the final schema baseline; every later upgrade and backup/restore must preserve real user records.

## Android project
- Project: \`android-app/\`
- Kotlin, Jetpack Compose, Material 3, Room/SQLite
- Minimum Android API 26; compile/target SDK 36
- JDK 17; Gradle 8.11.1

## Build
\`\`\`bash
./gradlew -p android-app testDebugUnitTest
./gradlew -p android-app assembleDebug
\`\`\`

## V5 programme
See \`docs/V5_INTELLIGENT_AUTOMATION_SECURITY_UI.md\` for the complete V5 scope, implementation status, safety rules and acceptance gates. The V5 domain intelligence engine is a suggestion layer only; it does not post vouchers.

## Release safety
Never uninstall over an existing installation before creating and verifying a backup. A successful CI build does not replace populated-database migration tests, restore tests, physical-device acceptance or Play Store permission approval. Never commit signing keys or secrets.
