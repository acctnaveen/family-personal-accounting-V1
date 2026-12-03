# Architecture

## Current Android application
- Language: Kotlin
- UI: Jetpack Compose + Material 3
- App structure: MVVM with domain/data/feature separation
- Local persistence: Room on SQLite
- Async work: Kotlin coroutines and Flow
- Navigation: Navigation Compose
- Accounting model: double-entry journals; amounts stored as integer paise
- Primary design: offline-first; no network required for core accounting

## Current source layout
- `android-app/app/src/main`: Android manifest and Kotlin source
- `core`: navigation and theme
- `data/local`: Room database, entities and DAOs
- `data/repository` and `data/backup`: data access and JSON backup/restore
- `domain/accounting`: parsers, validation, posting and report calculations
- `feature`: dashboard, accounts, transactions, reports and settings

## SMS financial event processing
- Parse original SMS evidence, then classify event kind, money direction, suggested purpose and counterparty confidence before voucher creation.
- Keep evidence, financial purpose and accounting posting as separate concepts. The current draft stores the event classification and user-confirmed purpose.
- Person-to-person UPI transfers require user purpose confirmation; sender/receiver and payment rail do not prove a loan.
- Upcoming reminders and failed/balance/mandate alerts remain non-postable evidence.
- `SmsInboxImportService` streams inbox messages on IO and calls the shared `SmsDraftImportService`, so the same classifier applies to batch and single-message import.
- `DraftTransactionPostingService` validates confirmed purpose and ledger type inside a Room transaction. Loan principal repayments/recoveries update a linked personal loan register in that transaction.
- Personal loan register persistence uses `PersonalLoanAccountEntity` / `PersonalLoanAccountDao`; backups include this data.

## Future architecture (not implemented)
A Spring Boot service and PostgreSQL database may be considered for optional multi-device cloud sync after the offline app is stable. Do not make cloud services a requirement for local accounting.
