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

## Future architecture (not implemented)
A Spring Boot service and PostgreSQL database may be considered for optional multi-device cloud sync after the offline app is stable. Do not make cloud services a requirement for local accounting.
