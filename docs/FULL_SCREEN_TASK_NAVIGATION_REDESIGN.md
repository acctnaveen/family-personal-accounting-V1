# Full-Screen Task Navigation Redesign

## Objective

Make the personal accounting app usable on compact and large phones by giving each substantial task its own full-height workspace. The redesign changes presentation and navigation only; it must not alter accounting calculations, posting rules, Room records, or voucher audit history.

## Navigation model

- Primary destinations remain Dashboard, Activity, Accounts, Reports, and Settings.
- Activity becomes a task launcher rather than embedding Quick Add, Voucher Form, Voucher History, and SMS Review as four competing tabs.
- Quick Add, New Voucher, Voucher History, and SMS Review open as dedicated navigation destinations.
- The app's primary bottom navigation is hidden while a task is active. A compact task app bar provides a Back action.
- Reports Centre and Money Outflow Analysis use the available full-height workspace. Reports Centre handles Android Back from an individual report to its catalogue.
- The floating add action opens Quick Add directly.

## SMS review workflow

1. SMS Review opens to an inbox of compact message summaries.
2. Selecting a message filters the workspace to that one draft and opens its complete review form, including original SMS, amount/date/party, purpose, bank and category selection, manual Dr/Cr mapping, and posting preview.
3. Android Back or the in-screen Back action returns to the SMS inbox.
4. A successful post or ignore changes the draft status. Once the draft leaves the pending-review query, the screen automatically returns to the refreshed inbox.
5. Contra, EMI, card-purchase, duplicate, and similar-transaction accounting flows continue to use their existing posting services and validations. The redesign must not silently turn suggestions into automatic postings.

## Voucher and report detail

- The common voucher form remains a full-screen dialog workspace and is used by manual, SMS, opening-balance, and correction flows.
- Posted voucher details now occupy a full-screen workspace and retain the validated journal-line source, exports, correction, and reversal actions.
- Report drill-down details now occupy a full-screen workspace and retain validated report snapshot data, standard ledger rows, Excel export, and voucher drill-down.
- Voucher correction continues to use the common voucher form and existing correction services.

## Small-screen interaction requirements

- One primary vertically scrolling surface per task.
- Hide the primary bottom navigation while editing or reviewing a task.
- Keep a visible Back action and support Android system Back.
- Preserve draft edits when a save fails; retain existing Room and posting validation behaviour.
- Keep long forms scrollable and allow the system to resize for the keyboard.
- Use compact inbox summaries before showing the full transaction form.

## Accounting and data safety

- No database schema migration is introduced by this UI work.
- No posted voucher, journal line, opening balance, or SMS source record is rewritten by navigation changes.
- Existing accounting services, integrity validation, duplicate detection, report snapshot calculations, and audit trail remain authoritative.
- Existing report and export calculations must continue to use the same validated data sources.

## Verification checklist

- [ ] Build and unit tests pass.
- [ ] Activity opens each task in its own destination.
- [ ] Bottom navigation is absent during Quick Add, New Voucher, Voucher History, SMS Review, Reports, and Money Outflow Analysis workspaces.
- [ ] Android Back returns from SMS draft form to the inbox and from report detail to the report catalogue.
- [ ] Successful SMS posting/ignoring returns to the refreshed inbox without a stale selected draft.
- [ ] Common voucher form remains full-screen with keyboard visible and save actions reachable.
- [ ] Posted voucher and report drill-down details use full-screen layouts.
- [ ] No accounting service, database schema, or report calculation changes are introduced.
- [ ] Test on at least one compact and one large phone, including large font scale and keyboard-open states.

## Scope note

This is a presentation/navigation refactor. It does not claim that source-level changes alone prove physical-device compatibility. The final compact/large-phone checks require installing the PR build on real devices.
