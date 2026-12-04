# Main-branch reference adoption audit — 4 December 2026

## Scope and baseline

- Main branch baseline reviewed: `51dbe18a2e45f0315399c254ec1b402e864fde9f`.
- Baseline GitHub Actions runs #963 and #964 completed successfully on that commit.
- Repository inventory at audit time: 211 tracked files, including 160 Kotlin files and 36 Kotlin test files.
- Product boundary remains offline-first personal/family accounting. Business sales, purchase, inventory, GST invoicing, payroll and supplier/customer workflows are excluded.
- Reference ZIP: `expensemanager-main(1).zip`. Its modular architecture, reusable Compose patterns, test discipline and backup patterns are guidance only; its expense-tracking model is not substituted for the journal ledger.

## Existing foundations confirmed on main

| Area | Main-branch status |
|---|---|
| Architecture | Kotlin + Compose + MVVM-style feature/data/domain packages; repositories and domain services already exist |
| Database | Room v10 with explicit migrations 1→10 and migration regression tests |
| Transactions | Voucher posting and backup restore use Room transactions; journal amounts use integer paise |
| Reports | Trial Balance, P&L, Balance Sheet, Day Book, ledger, cash flow, drill-down and exports exist |
| Dashboard | Reactive Room invalidation observers, monthly summaries, bank balance comparison and recent activity exist |
| Backup | Versioned JSON, AES-GCM authenticated encryption, PBKDF2 key derivation, restore validation and transactional replacement exist |
| Security | Optional salted PBKDF2 PIN, lockout, biometric unlock, Android backup disabled |
| Performance | Coroutines/IO dispatching, Flow and Room invalidation; further query/index tuning remains appropriate |
| Tests | 36 Kotlin test files covering accounting, SMS, reconciliation, backup, app lock and migrations |

## Verified defects fixed on this branch

### 1. Financial report snapshot consistency

Before this change, `FinancialReportRepository` read ledgers, vouchers, journal entries and journal lines using separate DAO calls without a single read transaction. A voucher posting between those reads could make a report combine different committed database states.

Both financial statements and cash-flow reports now load all source tables inside one Room `withTransaction` snapshot, then calculate from that immutable in-memory snapshot after releasing the database transaction.

### 2. Cash-flow gross movement calculation

Before this change, `CashFlowCalculator` calculated the net cash movement for a journal entry and proportionally distributed that net amount across all non-cash counterpart lines. For a compound voucher containing both cash receipts and payments, this could suppress gross inflows/outflows and assign a payment as an inflow.

The calculator now:
- uses each non-cash journal line's actual debit or credit amount;
- treats counterpart credits as cash inflows and counterpart debits as cash outflows;
- classifies each actual line to operating, investing, financing or unclassified;
- excludes internal cash/bank transfers where no non-cash counterpart exists;
- retains both inflow and outflow references when a compound voucher contains both;
- verifies that the net counterpart movement reconciles to the cash-ledger movement.

A regression test covers a single balanced compound voucher with ₹100 cash inflow and ₹40 cash outflow, expecting ₹100 gross inflow, ₹40 gross outflow and ₹60 net movement.

## Important boundaries and remaining work

1. **Cash-flow classification:** category selection still uses the existing account-type/name classification rules. Explicit user-configurable cash-flow categories on ledgers require a reviewed schema migration, backup-format upgrade and UI workflow; this is not silently inferred in this patch.
2. **Live database encryption:** the portable backup is encrypted, but the active Room database is not encrypted at rest by SQLCipher. Do not describe backup encryption as live-database encryption. SQLCipher requires a separate key lifecycle, migration and recovery design.
3. **Dependency injection:** the code is already separated into feature, data and domain packages, but it does not currently use Koin. Avoid introducing a DI framework as a cosmetic dependency; migrate service/repository construction gradually with tests.
4. **Room schema artifacts:** no Room schema JSON snapshots are checked into the repository at this baseline. Keep generated schema snapshots as versioned source artifacts and ensure migration tests compare actual Room schemas, not only table existence.
5. **Restore UX:** restore is an atomic replacement after codec validation. A pre-restore summary, explicit recovery-backup workflow and populated-device restore acceptance remain release gates.
6. **Android/Play policy:** SMS permissions and the exported SMS receiver require policy/declaration review for Play distribution. Manual entry and CSV import must remain usable without SMS access.
7. **Release acceptance:** CI success is not a substitute for testing upgrade from a populated previous installation, restore on-device, biometric/app-lock behavior, accessibility and small-screen report navigation.

## Verification status

- The existing main baseline was green in Actions #963 and #964.
- This branch's latest source changes require a fresh pull-request CI run. Do not merge until unit tests and debug APK build pass.
- No production branch, release artifact, user database or signing key was changed by this audit.
