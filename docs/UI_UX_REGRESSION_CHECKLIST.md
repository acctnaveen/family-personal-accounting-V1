# Mobile UI/UX Regression Checklist

This checklist is the acceptance gate for the consolidated mobile UX work. It supplements automated Android build and unit-test CI; it does not claim physical-device or TalkBack verification until those checks are performed on a device.

## Quick Entry and vouchers
- [ ] Transaction date is selected with the native date picker and persists as the selected calendar day in the voucher.
- [ ] Last-used payment account is restored only when that account is still active and eligible for the selected transaction type.
- [ ] Favourite payment accounts can be selected quickly and can be added/removed without changing ledger data.
- [ ] Save action remains visible while the form content scrolls.
- [ ] Save remains disabled while loading/saving and validation errors remain visible.
- [ ] Confirm the posted voucher still has equal debit and credit totals and the correct payment/receipt/contra classification.

## Dashboard
- [ ] Duplicate exceptions are presented before routine pending-draft guidance.
- [ ] Pending drafts are clearly distinguished from posted transactions.
- [ ] Bank cards remain readable at 320dp width and with large text.
- [ ] Book balance, bank-reported SMS snapshot and SMS activity estimate retain distinct labels; no UI implies a live bank feed.
- [ ] Bank card drill-down and Action Centre navigation remain reachable by touch and screen reader.

## Reports Centre
- [ ] Search and category filters work together.
- [ ] Favourites persist after leaving and reopening the Reports tab and can be removed.
- [ ] Recently opened reports are ordered newest-first, limited to five, and open the same report destination.
- [ ] Empty favourite/search results show a useful empty state.
- [ ] Report filters, drill-downs, accounting values and export calculations are unchanged.

## Accounts and Settings
- [ ] Account search finds the opening-balance, bank, credit-card, loan, asset and family sections; Clear resets the filter.
- [ ] Starting balances remain directly discoverable and open the existing opening-balance workflow.
- [ ] Settings groups expand/collapse independently and all existing controls remain available when expanded.
- [ ] Restore and recovery actions remain protected by their existing confirmation flows.

## Accessibility and responsive checks
- [ ] Verify at 320dp, 360dp and 412dp viewport widths; no clipped controls or horizontal overflow.
- [ ] Verify system font scale at 1.0x, 1.3x and 1.5x; text and buttons remain usable.
- [ ] Verify both light and dark themes, including error and warning contrast.
- [ ] Use TalkBack to confirm meaningful labels, logical focus order, and button roles for interactive controls.
- [ ] Confirm minimum practical touch targets, visible keyboard focus, and that the keyboard does not obscure the active field or primary action.
- [ ] Verify date picker, dropdowns, dialogs and system Back behavior.

## Accounting safety boundary
This change is presentation and preference-state only. It must not change voucher posting, journal lines, ledger balances, bank reconciliation, SMS matching, financial reports or export calculations.
