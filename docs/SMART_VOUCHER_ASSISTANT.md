# Smart Voucher Assistant

## Purpose

The Smart Voucher Assistant guides a person from an imported SMS draft to a user-confirmed voucher. It is a presentation and explanation layer over the existing SMS review and posting workflows. It is not a second accounting engine and it never posts automatically.

## User experience

- Shows a short, ordered checklist for the selected SMS draft.
- Re-evaluates the next useful step when the draft details or ledger selections change.
- Provides in-screen "Open" links that bring the relevant details, purpose, bank, category or posting-preview section into view.
- Provides a primary "Next" action that opens the next incomplete section.
- When a selected value is ready for review, asks "Is this correct?" with explicit "Yes — continue" and "No — change it" actions.
- A Yes confirms only that review step; a No clears that step confirmation and opens its editable field. Changing any underlying value resets the guided confirmations so stale approvals cannot carry over.
- Once the required steps are confirmed, offers "Yes — review voucher" or "No — edit details"; the existing final Post Voucher action still requires the user to confirm posting.
- Explains why a step is needed and gives a suggested correction when a posting error is returned.
- Keeps the original SMS available for comparison and preserves the existing editable draft fields.
- Keeps final posting behind the existing confirmation action and canonical posting service.

## Guidance rules

1. Verify extracted amount, date and narration.
2. Ask for purpose only when the draft needs confirmation; never infer a loan or gift only from UPI direction or a person's name.
3. Require a mapped bank/cash ledger for bank movements, but do not require a bank ledger for a credit-card purchase or manual Dr/Cr mapping.
4. Require the correct counterpart ledger. A credit-card purchase needs both a card-liability ledger and an expense ledger.
5. EMI principal, interest and charges must reconcile exactly to the SMS total; principal is not inferred from the total.
6. Own-account transfers require a confirmed two-message Contra workflow. Refunds and reversals require the original voucher to be identified.
7. Reminders, failed payments, balance information and mandate/non-financial messages remain non-postable.
8. A ready state means "ready for final review", not "posted". The posting service still performs the authoritative accounting validations.
9. Step confirmations are temporary UI acknowledgements, not accounting approvals or stored audit signatures. They reset whenever a reviewed field changes.

## Error assistance

Posting errors are mapped to the most relevant editable section: transaction details, purpose, bank account, category/Dr-Cr mapping, or final preview. The assistant explains a safe next action. It must never recommend changing an amount merely to force a balanced voucher, bypassing ledger validation, or silently converting an uncertain event into an expense.

## Flexibility and safety

- Bank name, merchant name, SMS wording and narration are not strict prerequisites for creating a reviewable draft.
- Suggestions remain editable; fuzzy merchant similarity is not approval.
- User corrections remain possible before posting.
- Duplicate candidates are warnings/evidence, not an excuse to discard a legitimate unmatched SMS.
- The assistant does not create ledgers or change accounting data by itself.
- The assistant does not modify the canonical posting, reversal, correction, reconciliation or loan side-effect services.

## Automated coverage

SmsVoucherAssistantGuideTest covers readiness, ambiguous purpose, unknown bank mapping, non-postable evidence, EMI split mismatch, manual mapping, card purchase ledger requirements, Contra review and contextual error routing.

Physical-device testing is still required for scroll-to-section navigation, TalkBack, small-screen layout and the full SMS-to-posted-voucher journey.
