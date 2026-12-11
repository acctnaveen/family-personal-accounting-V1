# Account Classification and Posting Integrity Audit

## Scope of this change

This audit adds a validation boundary for every ledger selected by the canonical voucher posting service.

The posting boundary now checks:
- Account group is recognized.
- Account subtype is valid for its account group.
- Normal balance is blank or one of DEBIT/CREDIT. Credit-normal contra assets and debit-normal contra liabilities remain possible; the validator does not force the default normal balance.
- Cash Flow Classification is one of AUTO, OPERATING, INVESTING, FINANCING, or UNCLASSIFIED.
- Every parent in the hierarchy exists, is active, belongs to the same account group, and the chain contains no cycle.

Bank reconciliation now rejects asset ledgers that do not resolve to BANK subtype. The subtype resolver retains the existing legacy compatibility inference, so a legacy HDFC Bank ledger with GENERAL metadata is not suddenly excluded. An explicitly configured non-bank subtype always wins over a misleading bank-like name.

Cash Flow regression coverage confirms that an explicitly non-cash asset is not treated as a cash/bank ledger merely because its name contains the word "Bank".

## Deliberately not migrated in this change

The app supports existing custom ledgers created before explicit Account Subtype and Cash Flow Classification fields were introduced. A blanket conversion of GENERAL/AUTO values would silently change existing report classification and could move transactions between Cash Flow sections.

Therefore this change does not rewrite user ledger metadata and does not remove the compatibility path for legacy GENERAL/AUTO ledgers. The default Chart of Accounts seeder already writes explicit values for its canonical ledgers. A safe removal of remaining name/code inference requires a read-only inventory of existing custom ledgers and a reviewed mapping before a migration can be applied. Until that inventory exists, retaining the compatibility behavior is safer than silently reclassifying historical books.

## Acceptance tests added

- Valid explicit and legacy-compatible configurations remain accepted.
- Group/subtype mismatches, invalid classification values, missing/inactive parents, cross-group parents, and cycles are rejected.
- Bank reconciliation rejects a non-bank asset even when its name contains "Bank".
- Cash Flow excludes an explicitly non-cash asset with a bank-like name from cash equivalents.
