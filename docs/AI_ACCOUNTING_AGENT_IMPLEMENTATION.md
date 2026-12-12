# AI Accounting Agent — implementation plan and release gates

## Product goal
Provide an always-available conversational AI assistant inside Family Personal Accounting without requiring a separate ChatGPT login. The app connects to an OpenAI API gateway. This is API usage, not an embedded ChatGPT consumer session; API billing and service limits are separate from ChatGPT plan limits.

## Required architecture
1. Android AI client with explicit online/offline state, bounded retries, cancellation, and graceful fallback to existing deterministic workflows.
2. Secure gateway: OpenAI API key only in server secrets, authenticated app requests, request-size limits, rate limiting, per-install enrollment, usage budget and abuse controls.
3. Conversation continuity: local bounded recent turns plus a compact structured summary (user preferences, confirmed mappings, unresolved questions, decisions, last task state). When context approaches the model budget, summarize and begin a fresh API request with the summary and recent turns. Do not claim to move or control the user's ChatGPT app chats.
4. Accounting safety: AI proposes and explains only. Existing posting service and deterministic accounting validation remain authoritative; explicit user confirmation is required for posting.
5. Diagnostics: export a versioned ZIP containing sanitized manifest, app/build/database versions, test and crash diagnostics, self-audit findings, report parity checks, feature inventory and a machine-readable JSON index. Raw SMS, account identifiers, names, UPI IDs and narration are excluded by default; user opt-in is required for any sensitive evidence.
6. ChatGPT-ready audit brief: include repository/commit/app version, reproducible issue details, severity, evidence, expected vs actual behavior, related module names, test results, known limitations, and a prompt asking ChatGPT to identify defects and propose safe changes. Never claim source-code static analysis was run on the phone.

## Context handover contract
The summary is structured, bounded and versioned. It must include:
- current task and status;
- confirmed user decisions and preferences;
- facts/evidence with timestamps and source;
- unresolved questions;
- next recommended action;
- last known app/repository version.
On compaction, preserve this summary before dropping old turns. If summarization fails, retain the existing transcript and ask for retry; never silently discard context.

## Privacy and security
- No API key or long-lived server secret in Android resources, BuildConfig, source, or APK.
- Do not use ChatGPT consumer login cookies or scrape the ChatGPT UI.
- TLS only; redact sensitive fields before upload; provide preview and consent for audit exports.
- No autonomous posting, ledger creation, deletion, reversal, or data repair from model output.
- Store conversation data locally with Android Keystore-backed encryption; provide clear/export/delete controls.
- Avoid logging request/response bodies or financial values in production logs.

## Acceptance criteria
- No ChatGPT login is requested inside the app.
- API usage is independent of ChatGPT consumer chat limits; provider API quotas, billing limits and outages are shown honestly.
- Context rollover preserves task continuity in tests and never loses unresolved work.
- No secrets are present in APK or repository.
- Offline/manual accounting remains functional.
- Every AI-proposed voucher is validated by existing posting rules and confirmed by the user.
- Export pack opens as ZIP and contains sanitized Markdown + JSON with a clear privacy manifest.
- Tests cover 401, 429, timeout, malformed response, oversized input, compaction, summary recovery, redaction, export integrity and no-auto-post behavior.

## External owner actions
The code can be prepared in GitHub, but only the repository/account owner can create Cloudflare/OpenAI accounts, accept terms, enable API billing, and add secrets. Never send API keys in chat or commit them. After provisioning, configure secrets in Cloudflare and GitHub Actions/Repository Secrets as appropriate.
