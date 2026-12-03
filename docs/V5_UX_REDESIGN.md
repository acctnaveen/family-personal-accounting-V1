# V5 UX Redesign — Navigation, Opening Balances and Reports

## Changes in this UX slice
- Accounts opens on an Overview with a prominent "Enter / View Opening Balances" action.
- Opening Balances is a dedicated top-level Accounts tab, no longer hidden under Chart of Accounts.
- Chart of Accounts, Banking, Assets, Family and Loans & Cards have separate named sections.
- The opening section explains the basic steps and retains the existing posting screen.
- Reports Centre has a searchable catalogue with category filters and clearly named report cards.
- Existing reports are routed to their actual existing screen; shared report sections are disclosed instead of pretending separate report engines exist.

## Important limits
- This navigation change exposes the existing opening-balance entry workflow. Editing an already-posted opening voucher is not implemented by this slice; it needs a preview/confirm correction screen wired to the V4 correction service and immutable audit history.
- The report catalogue lists existing outputs. It does not create additional report calculations that are not already implemented.
- Full device accessibility/usability testing remains required before release.
