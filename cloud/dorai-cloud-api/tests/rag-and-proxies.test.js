import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index.js";
import {
  callWorker,
  installWorkerFetchMock,
  isUsageInsert,
  isUsageQuery,
  jsonResponse,
  makeEnv,
  makeFirebaseToken,
  textResponse,
} from "./helpers.js";

beforeEach(() => {
  vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

function supabaseRouter({ usageRows = [], onRequest } = {}) {
  return (call) => {
    if (isUsageQuery(call)) return jsonResponse(usageRows);
    if (isUsageInsert(call)) return jsonResponse([], { status: 201 });
    if (onRequest) return onRequest(call);
    return undefined;
  };
}

function ragEnv(overrides = {}) {
  return makeEnv({
    CLOUDFLARE_ACCOUNT_ID: "acct-rag",
    CLOUDFLARE_API_TOKEN: "cf-rag-token",
    AUTORAG_ID: "rag-instance",
    ...overrides,
  });
}

async function postWithToken(path, body, env, token) {
  return callWorker(worker, path, {
    method: "POST",
    token: token || (await makeFirebaseToken()),
    body,
    env,
  });
}

describe("AutoRAG proxy", () => {
  it("requires a non-empty query", async () => {
    await installWorkerFetchMock(() => undefined);
    const env = ragEnv();
    for (const path of ["/v1/rag/search", "/v1/rag/ai-search"]) {
      for (const body of [{}, { query: "" }, { query: "   " }, { query: 42 }]) {
        const response = await postWithToken(path, body, env);
        expect(response.status).toBe(400);
        expect(await response.json()).toEqual({ error: "query_required" });
      }
    }
  });

  it("enforces per-route RAG quotas", async () => {
    let mock = await installWorkerFetchMock(
      supabaseRouter({ usageRows: [{ kind: "rag_search", units: 500 }] }),
    );
    let response = await postWithToken("/v1/rag/search", { query: "hello" }, ragEnv());
    expect(response.status).toBe(429);
    expect(await response.json()).toEqual({ error: "quota_exceeded", limit: 500 });
    expect(mock.calls.some((call) => call.url.includes("autorag/rags"))).toBe(false);

    vi.unstubAllGlobals();
    mock = await installWorkerFetchMock(
      supabaseRouter({ usageRows: [{ kind: "rag_ai_search", units: 200 }] }),
    );
    response = await postWithToken("/v1/rag/ai-search", { query: "hello" }, ragEnv());
    expect(response.status).toBe(429);
    expect(await response.json()).toEqual({ error: "quota_exceeded", limit: 200 });
    expect(mock.calls.some((call) => call.url.includes("autorag/rags"))).toBe(false);
  });

  it("reports missing Cloudflare AutoRAG configuration", async () => {
    await installWorkerFetchMock(supabaseRouter());
    let response = await postWithToken(
      "/v1/rag/search",
      { query: "hello" },
      makeEnv({ AUTORAG_ID: "rag" }),
    );
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({
      error: "autorag_failed",
      detail: "cloudflare credentials not configured",
    });

    response = await postWithToken(
      "/v1/rag/search",
      { query: "hello" },
      ragEnv({ AUTORAG_ID: undefined, CLOUDFLARE_AUTORAG_ID: undefined }),
    );
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({
      error: "autorag_failed",
      detail: "autorag id not configured",
    });
  });

  it("forwards search requests to AutoRAG and unwraps the result", async () => {
    const upstreamUrl =
      "https://api.cloudflare.com/client/v4/accounts/acct-rag/autorag/rags/rag-instance/search";
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.url === upstreamUrl) {
            return jsonResponse({
              success: true,
              result: { data: [{ content: "doc snippet" }] },
            });
          }
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken({ sub: "rag-user" });
    const response = await postWithToken(
      "/v1/rag/search",
      { query: "find docs", extra: { top_k: 3 } },
      ragEnv(),
      token,
    );
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ data: [{ content: "doc snippet" }] });

    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.method).toBe("POST");
    expect(upstream.headers.get("authorization")).toBe("Bearer cf-rag-token");
    expect(upstream.headers.get("content-type")).toBe("application/json");
    expect(upstream.json()).toEqual({ query: "find docs", extra: { top_k: 3 } });

    const usageCall = mock.calls.find((call) => isUsageInsert(call));
    expect(usageCall.json()).toEqual({ user_id: "rag-user", kind: "rag_search", units: 1 });
  });

  it("supports the CLOUDFLARE_AUTORAG_ID fallback and ai-search action", async () => {
    const upstreamUrl =
      "https://api.cloudflare.com/client/v4/accounts/acct-rag/autorag/rags/fallback-rag/ai-search";
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.url === upstreamUrl) return jsonResponse({ result: { answer: "42" } });
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken();
    const response = await postWithToken(
      "/v1/rag/ai-search",
      { query: "meaning of life" },
      ragEnv({ AUTORAG_ID: undefined, CLOUDFLARE_AUTORAG_ID: "fallback-rag" }),
      token,
    );
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ answer: "42" });
    const usageCall = mock.calls.find((call) => isUsageInsert(call));
    expect(usageCall.json().kind).toBe("rag_ai_search");
  });

  it("surfaces AutoRAG upstream errors with status and detail", async () => {
    await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.url.includes("autorag/rags")) {
            return jsonResponse({ errors: [{ message: "bad query" }] }, { status: 400 });
          }
          return undefined;
        },
      }),
    );
    const response = await postWithToken("/v1/rag/search", { query: "x" }, ragEnv());
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "autorag_failed", detail: "bad query" });

    vi.unstubAllGlobals();
    await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.url.includes("autorag/rags")) {
            return textResponse("upstream down", { status: 503 });
          }
          return undefined;
        },
      }),
    );
    const second = await postWithToken("/v1/rag/search", { query: "x" }, ragEnv());
    expect(second.status).toBe(503);
    expect(await second.json()).toEqual({ error: "autorag_failed", detail: "http 503" });
  });
});

describe("NVIDIA proxy", () => {
  const baseUrl = "https://nvidia.test/v1";
  const nvidiaEnv = (overrides = {}) =>
    makeEnv({ NVIDIA_API_KEY: "nv-secret", NVIDIA_API_BASE_URL: `${baseUrl}/`, ...overrides });

  it("returns nvidia_not_configured without an API key", async () => {
    await installWorkerFetchMock(() => undefined);
    const response = await postWithToken(
      "/v1/nvidia/chat/completions",
      { model: "m" },
      makeEnv(),
    );
    expect(response.status).toBe(500);
    expect((await response.json()).error).toBe("nvidia_not_configured");
  });

  it("proxies chat completions with the server API key and forwards failures", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${baseUrl}/chat/completions`) {
        return jsonResponse(
          { choices: [{ message: { content: "hi" } }] },
          { status: 200, headers: { "x-upstream": "yes" } },
        );
      }
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/nvidia/chat/completions", {
      method: "POST",
      token,
      env: nvidiaEnv(),
      headers: { accept: "application/json", "content-type": "application/json" },
      body: { model: "nvidia/chat", messages: [{ role: "user", content: "hi" }] },
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ choices: [{ message: { content: "hi" } }] });
    expect(response.headers.get("content-type")).toBe("application/json");
    expect(response.headers.get("access-control-allow-origin")).toBe("*");

    const upstream = mock.calls.find((call) => call.url === `${baseUrl}/chat/completions`);
    expect(upstream.method).toBe("POST");
    expect(upstream.headers.get("authorization")).toBe("Bearer nv-secret");
    expect(upstream.headers.get("authorization")).not.toContain(token);
    expect(upstream.headers.get("content-type")).toBe("application/json");
    expect(upstream.headers.get("accept")).toBe("application/json");
    expect(upstream.json()).toEqual({
      model: "nvidia/chat",
      messages: [{ role: "user", content: "hi" }],
    });

    vi.unstubAllGlobals();
    await installWorkerFetchMock((call) => {
      if (call.url === `${baseUrl}/chat/completions`) {
        return jsonResponse({ error: "rate limited" }, { status: 429 });
      }
      return undefined;
    });
    const limited = await callWorker(worker, "/v1/nvidia/chat/completions", {
      method: "POST",
      token,
      env: nvidiaEnv(),
      body: { model: "nvidia/chat" },
    });
    expect(limited.status).toBe(429);
    expect(await limited.json()).toEqual({ error: "rate limited" });
  });

  it("uses the default NVIDIA base URL and forwards binary responses", async () => {
    const bytes = Uint8Array.from([137, 80, 78, 71, 0, 255]);
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === "https://integrate.api.nvidia.com/v1/images/generations") {
        return new Response(bytes, {
          status: 200,
          headers: { "content-type": "image/png" },
        });
      }
      return undefined;
    });
    const response = await callWorker(worker, "/v1/nvidia/images/generations", {
      method: "POST",
      token: await makeFirebaseToken(),
      env: makeEnv({ NVIDIA_API_KEY: "nv-secret" }),
      body: { prompt: "a cat" },
    });
    expect(response.status).toBe(200);
    expect(response.headers.get("content-type")).toBe("image/png");
    expect(new Uint8Array(await response.arrayBuffer())).toEqual(bytes);
    const upstream = mock.calls.find((call) =>
      call.url.endsWith("/images/generations"),
    );
    expect(upstream.url).toBe("https://integrate.api.nvidia.com/v1/images/generations");
    expect(upstream.json()).toEqual({ prompt: "a cat" });
  });

  it("proxies audio routes and the models listing", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${baseUrl}/audio/speech`) {
        return new Response(Uint8Array.from([1, 2, 3]), { headers: { "content-type": "audio/mpeg" } });
      }
      if (call.url === `${baseUrl}/audio/transcriptions`) {
        return jsonResponse({ text: "transcribed" });
      }
      if (call.url === `${baseUrl}/models`) {
        return jsonResponse({ data: [{ id: "model-1" }] });
      }
      return undefined;
    });
    const token = await makeFirebaseToken();
    let response = await callWorker(worker, "/v1/nvidia/audio/speech", {
      method: "POST",
      token,
      env: nvidiaEnv(),
      body: { input: "hello", voice: "alloy" },
    });
    expect(response.status).toBe(200);
    expect(response.headers.get("content-type")).toBe("audio/mpeg");
    expect(new Uint8Array(await response.arrayBuffer())).toEqual(Uint8Array.from([1, 2, 3]));

    response = await callWorker(worker, "/v1/nvidia/audio/transcriptions", {
      method: "POST",
      token,
      env: nvidiaEnv(),
      body: { file: "base64-audio" },
    });
    expect(await response.json()).toEqual({ text: "transcribed" });

    response = await callWorker(worker, "/v1/nvidia/models", { token, env: nvidiaEnv() });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ data: [{ id: "model-1" }] });
    const modelsCall = mock.calls.find((call) => call.url === `${baseUrl}/models`);
    expect(modelsCall.method).toBe("GET");
    expect(modelsCall.headers.get("authorization")).toBe("Bearer nv-secret");
  });

  it("returns nvidia_not_configured for models without a key", async () => {
    await installWorkerFetchMock(() => undefined);
    const response = await callWorker(worker, "/v1/nvidia/models", {
      token: await makeFirebaseToken(),
      env: makeEnv(),
    });
    expect(response.status).toBe(500);
    expect((await response.json()).error).toBe("nvidia_not_configured");
  });
});

describe("Google AI proxy", () => {
  const baseUrl = "https://google.test/v1beta/openai";
  const googleEnv = (overrides = {}) =>
    makeEnv({ GOOGLE_AI_API_KEY: "google-secret", GOOGLE_AI_API_BASE_URL: baseUrl, ...overrides });

  it("returns google_not_configured without a key", async () => {
    await installWorkerFetchMock(() => undefined);
    const response = await postWithToken(
      "/v1/google/chat/completions",
      { model: "gemini" },
      makeEnv(),
    );
    expect(response.status).toBe(500);
    expect((await response.json()).error).toBe("google_not_configured");
  });

  it("proxies OpenAI-compatible chat and models requests", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${baseUrl}/chat/completions`) {
        return jsonResponse({ choices: [{ message: { content: "hello" } }] });
      }
      if (call.url === `${baseUrl}/models`) {
        return jsonResponse({ data: [{ id: "gemini" }] });
      }
      return undefined;
    });
    const token = await makeFirebaseToken();
    let response = await callWorker(worker, "/v1/google/chat/completions", {
      method: "POST",
      token,
      env: googleEnv(),
      body: { model: "gemini", messages: [] },
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ choices: [{ message: { content: "hello" } }] });
    let upstream = mock.calls.find((call) => call.url === `${baseUrl}/chat/completions`);
    expect(upstream.headers.get("authorization")).toBe("Bearer google-secret");
    expect(upstream.json()).toEqual({ model: "gemini", messages: [] });

    response = await callWorker(worker, "/v1/google/models", {
      token,
      env: googleEnv({ GEMINI_API_KEY: "gemini-secret", GOOGLE_AI_API_KEY: undefined }),
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ data: [{ id: "gemini" }] });
    upstream = mock.calls.find((call) => call.url === `${baseUrl}/models`);
    expect(upstream.headers.get("authorization")).toBe("Bearer gemini-secret");
  });

  it("proxies generateContent with the x-goog-api-key header", async () => {
    const upstreamUrl =
      "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent";
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) {
        return jsonResponse({ candidates: [{ content: { parts: [{ text: "ok" }] } }] });
      }
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await callWorker(
      worker,
      "/v1/google/generate/models/gemini-2.5-flash:generateContent",
      {
        method: "POST",
        token,
        env: makeEnv({ GOOGLE_AI_API_KEY: "google-secret" }),
        body: { contents: [{ parts: [{ text: "hi" }] }] },
      },
    );
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      candidates: [{ content: { parts: [{ text: "ok" }] } }],
    });
    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.method).toBe("POST");
    expect(upstream.headers.get("x-goog-api-key")).toBe("google-secret");
    expect(upstream.headers.get("content-type")).toBe("application/json");
    expect(upstream.json()).toEqual({ contents: [{ parts: [{ text: "hi" }] }] });
  });

  it("rejects generateContent paths that are not model paths", async () => {
    const mock = await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken();
    for (const path of ["/v1/google/generate/not-models", "/v1/google/generate/"]) {
      const response = await callWorker(worker, path, {
        method: "POST",
        token,
        env: makeEnv({ GOOGLE_AI_API_KEY: "google-secret" }),
        body: {},
      });
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "invalid_model_path" });
    }
    expect(mock.calls.some((call) => call.url.includes("generativelanguage"))).toBe(false);
  });
});
