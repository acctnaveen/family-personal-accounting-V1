# AI Accounting Agent — single-PR implementation and release gates

## Product goal
Provide a live conversational AI assistant inside Family Personal Accounting without requiring a separate ChatGPT login. The app uses the OpenAI API through a server gateway. This is not an embedded ChatGPT consumer session: API billing, quotas and outages are separate from ChatGPT plan limits.

## Implemented in the current PR
- Cloudflare Worker gateway for OpenAI Responses API; provider key remains a Worker secret.
- Authenticated assistant endpoint, request byte-size checks, payload validation, bounded turns, no provider-side response storage and accounting safety instructions.\n- Cloudflare Durable Objects for per-install device enrollment/revocation and a 20 requests/minute, 300 requests/day ceiling per device-token+source-IP identity.
- Android Compose assistant screen reachable from Settings.
- Android Keystore AES-GCM encrypted storage for gateway URL, access credential and local conversation state.
- HTTPS-only gateway URL validation.
- Bounded transcript window and extractive local handover compaction with unit tests.
- Privacy-first versioned ZIP export with app/schema metadata, redacted transcript and coverage notes; raw SMS, database and bank statements are excluded by default.

## Remaining work before production
1. Replace the pilot shared bearer token with per-install enrollment, credential rotation and revocation. A shared token entered by the user is not an acceptable production device-identity design.
2. Add reliable distributed rate limiting, per-device quotas, monthly spend limits and usage reporting.
3. Replace extractive handover with model-generated structured summaries that preserve confirmed decisions, unresolved questions, current task and next action; add recovery tests.
4. Connect the assistant to selected SMS drafts and accounting diagnostics through explicit user-selected context. Do not silently upload SMS or financial records.
5. Extend the ZIP to include real app/database integrity results, report parity findings, feature inventory, CI evidence and crash diagnostics after privacy review.
6. Add explicit consent, data preview, retention/delete controls and comprehensive redaction tests.
7. Add Worker tests, Android network tests (401/429/timeout/malformed response), gateway integration tests and no-auto-post regression tests.
8. Deploy the Worker into the owner's Cloudflare account, configure secrets, and validate a real API round-trip.
9. Test on a physical Android device: chat UX, keyboard, network loss, token reset, long conversation rollover and ZIP export.

## Context handover contract
A versioned bounded handover must preserve current task, confirmed user decisions, evidence/source, unresolved questions, next action and app/repository version. It must never silently drop unresolved work. Current Android compaction is extractive and bounded; it is not yet a model-generated semantic summary.

## Privacy and accounting safety
- No OpenAI API key or shared server secret in Android resources, BuildConfig, source or APK.
- TLS only; never log request/response bodies or financial values.
- Raw SMS, account identifiers, UPI IDs, statements and full ledger exports are excluded by default.
- No autonomous posting, ledger creation, edit, reversal, deletion or data repair. Existing deterministic accounting services remain authoritative.
- Offline/manual accounting must remain functional when the AI service is unavailable.

## External owner actions
Only the repository/account owner can create Cloudflare/OpenAI accounts, accept terms, enable API billing and deploy into their accounts. The ChatGPT subscription does not include API credits. Never send API keys in chat or commit them.
