# Reference Project Technical Review

**Reference archive:** `expensemanager-main(1).zip`  
**Project:** Expense Manager by NVN Labs / Naveen Apps  
**License:** Apache License 2.0 (the archive includes its `LICENSE` file)  
**Review purpose:** Use as an engineering reference for Family & Personal Accounting; do not replace the accounting application with this project.

## 1. What was inspected

The archive was extracted and its source/configuration inventory reviewed. It contains 3,108 archive entries and 1,364 Kotlin, Gradle, and XML source/configuration files. Relevant areas include:

- `app`: single-activity Compose app, app lock and app bootstrap.
- `core/database`: Room 3 database, KMP database entities, DAOs and migration tests.
- `core/data`: repository implementations, transaction persistence, backup format and encryption.
- `core/domain`: use cases and pure accounting-adjacent calculations such as debt balance arithmetic.
- `feature/*`: feature-oriented UI modules.
- `build-logic`: convention plugins and shared build configuration.

The README describes the reference as an offline personal expense manager with income, expense, transfers, multiple accounts, categories, budgets, recurring transactions and receipt attachments. It is not a double-entry bookkeeping engine.

## 2. Reference patterns worth adopting

| Area | Reference pattern | Application to MAIN PROJECT |
|---|---|---|
| Architecture | Clear separation of app, core data/domain/model and feature UI | Gradually separate accounting domain rules from Compose screens and Android storage concerns |
| Data access | Repository interfaces and implementations; DAO-backed flows | Keep Room as the source of truth and centralize report reads behind repositories |
| Persistence | Room database with explicit migration tests and schema snapshots | Retain additive migrations and test every supported upgrade path; never use destructive migration |
| UI | Jetpack Compose feature modules and reusable design components | Improve navigation, report tables, reusable filters, loading/error/empty states |
| Transaction handling | Related transaction/account/attachment writes are grouped in DAO/database operations | Keep voucher + journal entry + all journal lines in one Room transaction |
| Monetary calculations | Pure domain calculations with overflow-aware integer arithmetic in debt ledger | Continue storing INR as integer paise and use exact arithmetic for balances and totals |
| Backup | Versioned backup format, authenticated encryption, archive validation and backward compatibility | Preserve the MAIN PROJECT's encrypted JSON backup and add compatibility/integrity tests for every new accounting field |
| Security | App-lock support and explicit backup password flows | Preserve the existing PIN/biometric gate and authenticated backup encryption |

## 3. Patterns not to copy blindly

- Do not replace the MAIN PROJECT's `ledgers`, `vouchers`, `journal_entries` and `journal_lines` with the reference app's expense transaction model.
- Do not import expense-only concepts as substitutes for journal lines, debit/credit validation, reversals or financial-year closing.
- Do not migrate Room 2 to Room 3/Kotlin Multiplatform as part of an accounting correctness change. That is a separate high-risk platform migration and is not needed to improve the existing Android app.
- Do not import the reference app's dependency graph, Firebase configuration, package identity, app branding, release signing, analytics or Play Store settings.
- Do not copy source files from the reference archive in this implementation. The review uses architectural observations and independently implements the needed behavior in the MAIN PROJECT.

## 4. License handling

The reference archive contains the Apache License 2.0. This implementation uses the reference as a technical guide and does not copy or adapt its source files. If a future change copies or adapts any reference source, retain the required copyright/license notices, identify modified files, include the Apache 2.0 license and NOTICE material where applicable, and review any third-party dependency licenses separately.

The MAIN PROJECT's existing repository license remains authoritative for its own source code.

## 5. Accounting-specific findings in MAIN PROJECT

The MAIN PROJECT has a domain model that is more appropriate for bookkeeping than the reference application. The accounting redesign therefore strengthens the existing posted journal rather than introducing a second transaction ledger.

A code review found that ordinary voucher posting assigned the persisted Indian financial year and posting sequence, but reversal and correction services inserted journal entries directly without those metadata fields. The feature branch now centralizes allocation in `PostingMetadataAllocator` and applies it to normal vouchers, reversals and corrections. Regression tests verify that reversal and correction entries receive the correct financial year and deterministic sequence, and that a reversal cannot be posted into a closed financial year.

## 6. Scope boundary

This application remains for personal and family bookkeeping. Business ERP, GST business workflows, sales, purchases and inventory are explicitly out of scope. All reports must use actual posted journal data; unposted SMS/import drafts must not affect financial statements.
