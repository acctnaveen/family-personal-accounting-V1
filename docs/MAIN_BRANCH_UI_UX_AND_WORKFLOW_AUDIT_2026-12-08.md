# Main Branch UI/UX and Workflow Audit — 8 December 2026

## Baseline and method

- Audited the repository's `main` branch after PR #126 was merged.
- Reviewed the navigation shell, Dashboard, Activity/Voucher Form, Quick Add, SMS Review, Voucher History, Accounts, ledger pickers, Reports Centre, Financial Reports, Loans & Cards, and the UI/UX design and roadmap documents.
- This is a source-code audit. It does not claim physical-device verification, screenshot comparison, touch-target testing, or keyboard/IME overlap testing.

## Confirmed usability issues and changes in this branch

### 1. Quick Add was overloaded with loan entry

- Before this change, `QuickLoanTransactionSection` was rendered at the top of `QuickEntryScreen`, before Expense, Income, Transfer and Card Payment.
- This made the ordinary Quick Add flow longer and placed a specialist loan workflow in a less discoverable location.
- Change: moved the loan transaction form to Accounts → Loans & Cards, beside the personal-loan register and EMI planner. Quick Add now starts with the four everyday transaction types.

### 2. Voucher History had no search

- Voucher History loaded and displayed all validated posted ledger rows but offered only Refresh and export controls.
- The Reports Centre description called the Voucher Register searchable, but the destination had no search field.
- Change: added search across voucher number and ledger/particulars/description text, a filtered-row count, and a no-match state. Export and table use the same filtered result.
- Follow-up: for very large books, replace client-side filtering of the fully loaded history with a repository/DAO query and paging.

### 3. Quick Add and Loan entry did not expose common voucher metadata

- Both posted through the canonical `VoucherPostingService`, but their initial-entry forms exposed only their basic transaction fields.
- Change: added a shared, collapsed-by-default `VoucherMetadataFields` component to both workflows. It captures book/family name, document reference and date, bank/UTR reference, Prepared By and Approved By, and persists these fields in `VoucherEntity`.
- Reference-date text is parsed as a date before posting; invalid input is rejected by the existing save error handling.
- Core transaction fields remain visible while secondary audit metadata stays behind one disclosure to reduce form clutter.

### 4. Manual Voucher Form had duplicated and cramped UI

- The AUTO VOUCHER NO. preview appeared twice.
- In single-entry mode, ledger, debit, credit and remove controls were squeezed into one weighted row. On a typical phone this left narrow text fields and a high risk of clipped labels/input.
- Change: removed the duplicate preview and changed each particular to a full-width ledger selector with debit/credit fields on the next row.

### 5. Quick Add transaction-type chips could exceed phone width

- Four long transaction-type chips were placed in a non-scrolling Row.
- Change: made this row horizontally scrollable so every transaction type remains reachable on narrow displays.

## Remaining issues / implementation work

### SMS Review metadata parity is still incomplete

- SMS review has multiple posting paths: ordinary debit/credit, manual mapping, credit-card purchase, EMI split, and paired own-account transfer.
- Those paths construct vouchers inside `DraftTransactionPostingService` and related transaction logic, rather than the Quick Add/Loan UI posting path.
- The shared metadata component has not yet been wired into those SMS posting paths. SMS vouchers currently retain source reference/narration fields, but do not consistently collect book name, document reference/date, Prepared By and Approved By.
- Next implementation should pass a typed metadata object through every SMS posting path and persist it in the same voucher transaction. The paired-transfer flow needs a defined policy for whether metadata belongs to the combined voucher or each source draft. Do not silently add non-atomic UI-only metadata.

### Search and findability

- There is no app-wide search entry point.
- Existing search is fragmented: Reports Centre searches report names/descriptions; Chart of Accounts searches ledger name/code; ledger pickers search account name/code/type; Voucher History now searches voucher number and particulars.
- Quick Loan selectors and SMS draft lists do not yet provide a consistent cross-list search experience.
- Recommended global search scope: posted voucher number/narration/ledger, ledger name/code, party/merchant, and SMS draft merchant/reference. Search results must show status (draft/posted/ignored), date and amount, and open the correct detail screen.
- Search should not return unposted drafts as if they were posted transactions.

### Navigation and screen hierarchy

- Main navigation has five destinations: Home, Activity, Accounts, Reports and More. This is a coherent top-level structure.
- Activity contains Quick Add, Voucher Form, Voucher History and SMS Review as tabs. Tabs are scrollable, but the first-time user may not know which path to choose. Add a short "Choose how to record" explanation and clear default entry action in a later UX pass.
- Accounts contains several horizontally scrollable sections. This is functionally dense; consider a searchable Accounts index or category landing page rather than relying on tab scrolling alone.
- Loan entry is now grouped with Loans & Cards instead of appearing inside Quick Add.

### Reports and mobile layout

- Reports Centre provides a report-name/description search and category chips. It also explains that some reports are grouped in Financial Statements.
- Financial Reports includes horizontal filter chips and dense ledger tables. The Ledger Balances table uses a 690dp content width and horizontal scrolling. This is acceptable for a dense accounting table only if the UI makes horizontal scrolling obvious and preserves readable columns; device validation is still needed.
- Dashboard bank-account cards use horizontal scrolling; this should be checked on small screens for discoverability.
- No app-wide search currently finds a report and a transaction/ledger from one place.

### Keyboard, overlap and accessibility

- Source review found scroll containers but no consistent explicit IME inset handling on the main transaction forms. This is a device-validation risk, not proof that a keyboard overlap occurs on every device.
- Verify on small Android phones with keyboard open: date, amount, ledger picker, save/post buttons, dropdown search and dialogs must remain reachable and scroll into view.
- Check font scaling, landscape, long ledger names, large currency values, touch targets, TalkBack labels, and light/dark theme contrast.
- No physical-device UI test is claimed by this audit.

## Accounting and workflow observations

- Quick Add, personal loan posting and SMS posting already use the canonical voucher posting boundary; the current work standardises metadata/UI rather than creating separate ledger engines.
- The SMS screen is a large, multi-workflow composable and needs decomposition into reusable draft panels and typed posting actions. Refactor without changing posting semantics or duplicate/contra handling.
- Financial-year close/reopen: close and carry-forward exist; approval-based reopen/correction/re-close is not implemented. Do not reopen by changing a status flag only.
- Personal invoice details: Sales/Purchase mode/reference exists, but item/quantity/rate/discount/tax calculation entities and posting rules are not implemented. Keep any new feature personal bill/receipt-focused unless business ERP scope is explicitly approved.
- Reports use validated posted GL projections; add integrated fixtures covering opening balances, FY close/carry-forward, corrected vouchers, reversals, P&L, TB, BS, Cash Flow, ledger drill-down and export parity.

## Validation still required

1. CI compile, unit tests and Android debug build on this branch.
2. Compose UI tests for navigation, search filtering, small-width voucher entry and expanded/collapsed metadata fields.
3. Physical-device tests for keyboard/IME, long content, accessibility, screen rotation and navigation state.
4. SMS metadata parity tests across ordinary, manual, card, EMI and paired-transfer posting paths.
5. Reconcile on-screen and exported rows against the same validated GL result.

## Scope guard

This remains a personal/family accounting app. Do not add inventory, supplier/customer ERP, GST returns, e-invoicing or business tax-invoice workflows as part of this UI pass.


---

## Follow-up regression audit — PR #128

This addendum records the follow-up implementation and source-level regression review. It supersedes the earlier "still incomplete" statements above where explicitly noted.

### SMS metadata parity — implemented in this PR

- A typed `SmsVoucherMetadata` payload is passed into the voucher transaction boundary.
- Metadata is persisted in the existing `VoucherEntity` columns: book/family name, document reference/date, Prepared By and Approved By. The bank/UTR reference uses the existing unique `externalReference` field; if the user leaves it unchanged, the original SMS reference is retained.
- The payload is wired through ordinary debit/credit posting (including grouped similar drafts), manual Dr/Cr mapping, card purchase, EMI split and paired own-account Contra.
- Grouped SMS posting uses a per-draft metadata map so one draft's document number or UTR is not copied onto another draft's voucher.
- A paired own-account transfer remains one balanced Contra voucher. Its metadata belongs to the combined voucher; both source SMS rows continue to link to that voucher.
- No Room schema migration was needed because the voucher metadata columns already existed. No journal-line, amount, ledger-selection, duplicate-detection or Contra balancing rules were changed by this metadata work.

### Global search — implemented in this PR

- Added a search action to the app-wide top bar.
- Searches posted voucher number, narration and references; ledger name/code; and SMS merchant, narration, reference and original message.
- Results distinguish posted vouchers, posted SMS evidence, pending drafts, ignored drafts and duplicates. A posted SMS result opens its linked posted voucher when available.
- Search currently loads the local voucher, ledger and draft lists when opened and filters them in memory. It is appropriate for current personal-book scale, but large books will need DAO-backed filtering and paging.
- Ledger results open Accounts rather than a selected ledger detail. Unposted draft results open SMS Review rather than jumping to one exact draft. Direct result-to-record navigation remains a usability improvement.

### Regression risks and validation boundaries

- A user-edited bank/UTR reference is stored in the unique `externalReference` column. A duplicate reference is therefore rejected by the existing uniqueness rule; the UI should surface that posting error rather than silently overwrite an earlier reference.
- Reference-date input is optional and uses ISO `YYYY-MM-DD` parsing. Confirm invalid-date feedback in UI testing; do not treat a silently empty parsed date as a valid supplied date.
- Search is a discovery layer only. It does not change posting status, ledger balances, or report calculations.
- Source-level review confirms that the SMS metadata change adds voucher header fields without changing Dr/Cr construction. CI is the compile/unit-test gate; physical-device validation remains separate.
- Still required on a real phone: keyboard/IME reachability, scrolling through multiple SMS cards while retaining metadata, search dialog sizing, large result sets, touch targets and TalkBack.

### Follow-up priorities

1. Add DAO-backed paginated global search and deep links to the exact ledger/draft result.
2. Add Compose UI tests for metadata disclosure, state retention across SMS list scrolling, search status labels and navigation targets.
3. Validate the same posted GL rows across Trial Balance, Ledger, P&L, Balance Sheet, Cash Flow and exports after SMS ordinary/manual/card/EMI/Contra posting.
4. Complete physical-device checks for small-width and large-font layouts.
