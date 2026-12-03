# UI/UX Design System

## Product experience
The app is a personal and family finance product. It should feel clear, calm and trustworthy, not like a business ERP. Users should find daily actions, account balances, opening balances and reports without knowing accounting terminology.

## Primary navigation
Keep five predictable destinations:
- Home: financial position, quick actions, account balances and pending reviews.
- Activity: transactions, SMS drafts, vouchers and duplicates.
- Accounts: chart of accounts, opening balances, banks, loans, cards and assets.
- Reports: searchable report catalogue, filters, drill-down and exports.
- Settings: family, automation, backup, security and preferences.

## Visual principles
- Use Material 3 theme tokens; avoid hard-coded colours except semantic income/expense accents.
- Use consistent spacing, typography, card shape, form labels and button hierarchy.
- Amounts use Indian locale formatting and explicit Dr/Cr where relevant.
- Use neutral surface cards for normal information and semantic error/warning containers only for actual issues.
- Every screen must include a clear title and short explanation of its purpose.
- Every long list needs search/filter or a useful empty state.
- Empty states should explain what is missing and offer the next safe action.
- Loading, permission-denied, validation-error and retry states must be visible.
- Preserve accessible touch targets, content descriptions, text scaling and light/dark theme contrast.

## Shared Compose components
- FinanceSectionHeader: standard title and optional explanatory subtitle.
- FinancialMetricCard: consistent label, value, semantic accent and optional click action.
- FinanceEmptyStateCard: consistent empty state and optional next action.

Add further shared components only when at least two screens need the same interaction. Do not create unused component libraries.

## Screen acceptance
- Home: financial position, monthly income/expense, bank balances, pending review count, recent activity and quick actions.
- Activity: clear status, date/search filters, source details, voucher preview and correction path.
- Accounts: opening balance entry/correction visible from Accounts and ledger details; searchable ledger groups and balances.
- Reports: each catalogue entry opens a relevant screen; every report has a date basis, filters, drill-down and export where applicable.
- Settings: clear security/backup/automation permissions and privacy controls.

## Interaction rules
- Never make a card look clickable if it has no action.
- Confirm destructive actions and show the accounting effect before posting or reversing.
- Do not hide features in Professional mode; modes may adjust density, not data access.
- Never auto-post an ambiguous SMS or bank transaction.
