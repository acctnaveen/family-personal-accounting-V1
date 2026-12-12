import { afterEach, describe, expect, it, vi } from "vitest";
import worker, { AiDeviceRegistry, type Env } from "../src/index";

const registry = {
  idFromName: () => ({}) as never,
  get: () => ({
    fetch: async (input: RequestInfo | URL) => {
      const path = new URL(input.toString()).pathname;
      if (path === "/verify") return new Response(JSON.stringify({ active: true }), { status: 200 });
      if (path === "/register") return new Response(JSON.stringify({ registered: true }), { status: 200 });
      if (path === "/revoke") return new Response(JSON.stringify({ revoked: true }), { status: 200 });
      return new Response("Not found", { status: 404 });
    }
  })
};

const env: Env = {
  OPENAI_API_KEY: "test-provider-key",
  AI_AGENT_ENROLLMENT_SECRET: "test-enrollment-secret-with-enough-entropy",
  DEVICE_REGISTRY: registry,
  RATE_LIMITER: {
    idFromName: () => ({}) as never,
    get: () => ({
      fetch: async () => new Response(JSON.stringify({ allowed: true }), { status: 200 })
    })
  }
};

afterEach(() => vi.unstubAllGlobals());

describe("AI gateway", () => {
  it("supports registering, verifying and revoking a device token hash", async () => {
    const values = new Map<string, unknown>();
    const state = {
      storage: {
        get: async (key: string) => values.get(key),
        put: async (key: string, value: unknown) => { values.set(key, value); }
      },
      blockConcurrencyWhile: async <T>(callback: () => Promise<T>) => callback()
    };
    const registryObject = new AiDeviceRegistry(state as never);
    const tokenHash = "a".repeat(64);
    const call = (path: string) => registryObject.fetch(new Request("https://registry" + path, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ tokenHash })
    }));
    expect((await (await call("/register")).json())).toMatchObject({ registered: true });
    expect((await (await call("/verify")).json())).toMatchObject({ active: true });
    expect((await (await call("/revoke")).json())).toMatchObject({ revoked: true });
    expect((await (await call("/verify")).json())).toMatchObject({ active: false });
  });

  it("issues a unique device credential only with the owner enrollment secret", async () => {
    const response = await worker.fetch(
      new Request("https://agent.example/v1/enroll", {
        method: "POST",
        headers: { authorization: `Bearer ${env.AI_AGENT_ENROLLMENT_SECRET}` },
        body: "{}"
      }),
      env
    );
    expect(response.status).toBe(200);
    const result = await response.json() as { deviceToken?: string };
    expect(result.deviceToken).toBeTruthy();
    expect(result.deviceToken!.length).toBeGreaterThanOrEqual(32);
  });

  it("rejects missing or incorrect device credentials", async () => {
    const response = await worker.fetch(
      new Request("https://agent.example/v1/assistant", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ message: "hello" })
      }),
      env
    );
    expect(response.status).toBe(401);
  });

  it("rejects malformed JSON", async () => {
    const response = await worker.fetch(
      new Request("https://agent.example/v1/assistant", {
        method: "POST",
        headers: { authorization: "Bearer test-device-token-with-enough-length" },
        body: "{"
      }),
      env
    );
    expect(response.status).toBe(400);
  });

  it("rejects a missing message before contacting the provider", async () => {
    const provider = vi.fn();
    vi.stubGlobal("fetch", provider);
    const response = await worker.fetch(
      new Request("https://agent.example/v1/assistant", {
        method: "POST",
        headers: {
          authorization: "Bearer test-device-token-with-enough-length",
          "content-type": "application/json"
        },
        body: JSON.stringify({ recentMessages: [] })
      }),
      env
    );
    expect(response.status).toBe(400);
    expect(provider).not.toHaveBeenCalled();
  });

  it("forwards a bounded request without provider-side storage", async () => {
    const provider = vi.fn().mockResolvedValue(new Response(JSON.stringify({
      output: [{ content: [{ type: "output_text", text: "Review the bank ledger." }] }]
    }), { status: 200 }));
    vi.stubGlobal("fetch", provider);
    const response = await worker.fetch(
      new Request("https://agent.example/v1/assistant", {
        method: "POST",
        headers: {
          authorization: "Bearer test-device-token-with-enough-length",
          "content-type": "application/json"
        },
        body: JSON.stringify({ message: "Explain this difference", recentMessages: [] })
      }),
      env
    );
    expect(response.status).toBe(200);
    expect(await response.json()).toMatchObject({ reply: "Review the bank ledger." });
    const sent = JSON.parse(provider.mock.calls[0][1].body as string);
    expect(sent.store).toBe(false);
    expect(sent.max_output_tokens).toBe(1200);
  });

  it("enforces the durable gateway usage limit before provider calls", async () => {
    const provider = vi.fn();
    vi.stubGlobal("fetch", provider);
    const limitedEnv: Env = {
      ...env,
      RATE_LIMITER: {
        idFromName: () => ({}) as never,
        get: () => ({
          fetch: async () => new Response(JSON.stringify({ error: "limited" }), { status: 429 })
        })
      }
    };
    const response = await worker.fetch(
      new Request("https://agent.example/v1/assistant", {
        method: "POST",
        headers: {
          authorization: "Bearer test-device-token-with-enough-length",
          "content-type": "application/json"
        },
        body: JSON.stringify({ message: "hello" })
      }),
      limitedEnv
    );
    expect(response.status).toBe(429);
    expect(provider).not.toHaveBeenCalled();
  });

  it("maps provider rate limiting to a safe response", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response("{}", { status: 429 })));
    const response = await worker.fetch(
      new Request("https://agent.example/v1/assistant", {
        method: "POST",
        headers: {
          authorization: "Bearer test-device-token-with-enough-length",
          "content-type": "application/json"
        },
        body: JSON.stringify({ message: "hello" })
      }),
      env
    );
    expect(response.status).toBe(429);
  });
});
