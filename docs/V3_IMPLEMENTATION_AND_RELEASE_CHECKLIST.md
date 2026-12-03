# Family Personal Accounting V3 — Implementation and Release Checklist

Scope: Indian personal and family bookkeeping only. No business accounting modules.

## Preservation rules

- V3 is based on the latest V2 development checkpoint and is isolated on `feature/family-accounting-v3`.
- Existing ledger IDs and seeded ledger codes are preserved.
- Existing voucher IDs, journal entries, journal lines, SMS drafts, bank statement rows and personal finance records are not rewritten.
- No destructive Room migration is introduced by the V3 changes in this branch.
- Existing database schema remains Room version 10.

## Implemented in V3 branch

1. Ledger code field is read-only for new and existing ledgers.
2. New ledger codes continue to be generated from the account-type ranges by the existing generator.
3. Existing ledger codes are explicitly preserved on edit; changing a ledger name or parent does not renumber it.
4. Chart of Accounts ledger rows now visually indent child accounts and distinguish group rows from postable ledgers.
5. Opening balance posting now validates that the balancing ledger is active Equity.
6. Opening balance posting now validates every selected ledger exists, is active, and belongs to Asset, Liability or Equity. Income and Expense accounts are rejected.
7. Existing opening-balance voucher guard remains to prevent accidental duplicate opening balances.

## Important limitations still open

These are not claimed as complete:

- Database-enforced unique ledger code index and concurrent-safe code allocation. Before adding a unique index, legacy duplicate codes must be detected and resolved without changing voucher references.
- Full multi-level expandable Chart of Accounts with group totals, subtotals and tree navigation.
- Opening balance correction/replacement workflow for a previously posted opening voucher.
- Controlled adjustment vouchers for subsequent asset/liability/equity opening corrections.
- Normal-balance suggestions, debit/credit totals, balancing difference preview and date validation in the opening-balance UI.
- End-to-end automated tests for opening-balance validation and correction.
- Direct edit from every Ledger Statement row and every report drill-down.
- Full refund/reversal matching, canonical SMS/UPI/statement event matching and real-device SMS tests.
- Dashboard redesign and Compose UI consistency pass across all screens.
- Full Room migration tests from every supported historical schema and populated backup/restore round-trip tests.
- PIN/biometric lock, live database encryption, signed APK/AAB and Play Console policy review.

## Acceptance tests required before merge to main

1. Install upgrade over a copy of a populated V2 database and verify all existing ledger IDs, voucher IDs, journal lines, SMS drafts and balances remain unchanged.
2. Verify new ledger codes are generated, read-only and unique against every existing code; verify editing a ledger never changes its code.
3. Verify group rows cannot receive postings and child ledgers remain postable.
4. Verify opening balances accept only active Balance Sheet ledgers and active Equity balancing ledger.
5. Verify duplicate opening voucher is blocked without modifying historical vouchers.
6. Verify Trial Balance, Balance Sheet, P&L and Cash Flow remain reconciled after opening entries.
7. Verify dashboard/report drill-down lists the exact source vouchers and that corrections use reversal plus replacement.
8. Run JVM unit tests, Android debug build, migration tests and backup/restore tests.
9. Test SMS import, duplicate handling, EMI split, card purchase and own-account transfers on physical devices.
10. Produce and verify signed release APK and AAB.

## Release status

This branch is a V3 implementation candidate, not yet a production release. Do not merge into `main` or publish until the acceptance tests and release signing checks pass.
