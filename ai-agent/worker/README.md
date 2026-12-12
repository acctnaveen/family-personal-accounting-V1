# Family Accounting AI Agent (Cloudflare Worker)

This is the server-side AI gateway scaffold for the Android app. It keeps the OpenAI API key out of the APK and exposes a small authenticated endpoint.

## Endpoints

- `GET /health`: deployment/configuration health only; never exposes secrets.
- `POST /v1/assistant`: authenticated assistant request.

Request body:
```json
{
  "message": "Explain this reconciliation difference",
  "conversationSummary": "Optional compact handover from older context",
  "recentMessages": [{"role":"user","content":"..."},{"role":"assistant","content":"..."}],
  "appContext": {"appVersion":"1.0.x","databaseVersion":1,"activeFeature":"reports","locale":"hi-IN"}
}
```

Response: `{"reply":"...","model":"..."}`

## Required setup (not performed automatically)

A repository cannot create third-party accounts, accept billing terms, or provision credentials on the owner's behalf. The owner must create a Cloudflare account and an OpenAI API account, enable API billing, and add the two secrets below. A ChatGPT subscription does not include API credits.

Set Worker secrets (never commit them):
- `OPENAI_API_KEY`
- `AI_AGENT_ACCESS_TOKEN` (long random token)

Deploy:
```sh
cd ai-agent/worker
npm install --save-dev wrangler
npx wrangler login
npx wrangler secret put OPENAI_API_KEY
npx wrangler secret put AI_AGENT_ACCESS_TOKEN
npx wrangler deploy
```

## Important current scope

This worker is a gateway foundation, not yet the complete in-app agent. The Android client, secure token enrollment/storage, durable conversation summary/compaction, diagnostics export ZIP, privacy controls, usage budgets, retries and end-to-end tests must be completed before calling the feature production-ready.

The Worker uses `store: false` for Responses API requests and does not persist chat history. The client must maintain the recent transcript and periodically create a compact handover summary. Do not send raw SMS, bank identifiers or full ledger exports unless the user explicitly chooses to share them.
