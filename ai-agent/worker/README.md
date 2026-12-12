# Family Accounting AI Agent — Cloudflare Worker

The Worker is the server-side gateway between the Android app and the OpenAI Responses API. The OpenAI API key is stored only as a Cloudflare Worker secret and must never be shipped in the APK.

## Endpoints
- GET /health — deployment/configuration health only.
- POST /v1/assistant — authenticated AI request.

The assistant receives a user-submitted message, an optional bounded handover summary, up to 12 recent turns and non-sensitive app metadata. It returns advisory text. The deterministic accounting engine remains authoritative; the AI cannot post or mutate books.

## Required secrets
- OPENAI_API_KEY — OpenAI API key.
- AI_AGENT_ENROLLMENT_SECRET — owner-controlled one-time device enrollment and revocation secret.

Never commit these values or paste them into ChatGPT. The app calls POST /v1/enroll using the owner-controlled secret once. The Worker returns a random per-install device credential and stores only its hash in the Durable Object registry. POST /v1/revoke can revoke a device credential when called with the owner secret. The Worker applies 20 requests/minute and 300/day per device-token+source-IP identity. Monthly USD spend budgets and owner-level usage reporting remain release gates.

## Deploy after owner authorization
```sh
cd ai-agent/worker
npm install --save-dev wrangler
npx wrangler login
npx wrangler secret put OPENAI_API_KEY
npx wrangler secret put AI_AGENT_ENROLLMENT_SECRET
npx wrangler deploy
```

The repository cannot create third-party accounts, accept terms, enable billing or deploy into the owner's Cloudflare account. OpenAI API billing is separate from a ChatGPT subscription.

## Current limitations
- Android app includes a Compose assistant screen, Keystore-backed encrypted configuration and local conversation state, bounded transcript compaction and a privacy-first audit ZIP.
- The local handover compaction is extractive, not a model-generated structured summary.
- The Worker uses separate Cloudflare Durable Objects for device enrollment/revocation and request limiting. Per-install device identity is supported; monthly USD spend budgets and owner-level usage reporting remain future release gates.
- The audit ZIP currently contains app/schema metadata, redacted conversation and coverage notes. It does not yet contain automated database integrity results, financial report parity checks, raw SMS, bank statements or the database.
- No real API connection is active until the Worker is deployed and the owner configures credentials. The Durable Object binding and migration are declared in wrangler.toml and are created on deployment.

The Worker uses store=false for Responses API requests. Do not send raw SMS, account identifiers or full ledger exports unless the user explicitly chooses to share the relevant content.
