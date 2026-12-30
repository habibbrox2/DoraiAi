import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index.js";
import {
  callWorker,
  EMBEDDING_DIMENSIONS,
  installWorkerFetchMock,
  isUsageInsert,
  isUsageQuery,
  jsonResponse,
  makeEnv,
  makeFirebaseToken,
  validEmbedding,
} from "./helpers.js";

beforeEach(() => {
  vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

async function installEmbeddingMocks({ usageRows = [], onRequest, recordUsageStatus = 201 } = {}) {
  return installWorkerFetchMock(async (call) => {
    if (isUsageQuery(call)) return jsonResponse(usageRows);
    if (isUsageInsert(call)) return jsonResponse([], { status: recordUsageStatus });
    if (onRequest) return onRequest(call);
    return undefined;
  });
}

function fakeAi(result = { data: [validEmbedding()] }) {
  return { run: vi.fn(async () => result) };
}

async function postEmbedding(env, body, { token } = {}) {
  return callWorker(worker, "/v1/embeddings", {
    method: "POST",
    token: token || (await makeFirebaseToken()),
    body,
    env,
  });
}

describe("POST /v1/embeddings validation", () => {
  it("rejects missing or blank text", async () => {
    await installEmbeddingMocks();
    for (const body of [{}, { text: "" }, { text: "   " }, { text: 42 }, { text: null }]) {
      const response = await postEmbedding(makeEnv(), body);
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "text_required" });
    }
  });

  it("rejects unparseable JSON bodies", async () => {
    await installEmbeddingMocks();
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/embeddings", {
      method: "POST",
      token,
      body: "{not-json",
      env: makeEnv(),
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "text_required" });
  });

  it("rejects text longer than 8000 characters and accepts the boundary", async () => {
    await installEmbeddingMocks();
    const ai = fakeAi();
    const env = makeEnv({ AI: ai });

    const tooLong = await postEmbedding(env, { text: "a".repeat(8001) });
    expect(tooLong.status).toBe(400);
    expect(await tooLong.json()).toEqual({ error: "text_too_long" });
    expect(ai.run).not.toHaveBeenCalled();

    const boundary = await postEmbedding(env, { text: `  ${"a".repeat(8000)}  ` });
    expect(boundary.status).toBe(200);
    expect(ai.run).toHaveBeenCalledTimes(1);
  });
});

describe("POST /v1/embeddings quota", () => {
  it("returns 429 when the daily embedding quota is exhausted", async () => {
    const rows = [{ kind: "embedding", units: 2000 }];
    const mock = await installEmbeddingMocks({ usageRows: rows });
    const ai = fakeAi();
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "hello" });
    expect(response.status).toBe(429);
    expect(await response.json()).toEqual({ error: "quota_exceeded", limit: 2000 });
    expect(ai.run).not.toHaveBeenCalled();
    expect(mock.calls.some((call) => isUsageInsert(call))).toBe(false);
  });

  it("allows requests below the quota boundary", async () => {
    await installEmbeddingMocks({ usageRows: [{ kind: "embedding", units: 1999 }] });
    const ai = fakeAi();
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "hello" });
    expect(response.status).toBe(200);
    expect(ai.run).toHaveBeenCalledTimes(1);
  });

  it("aggregates usage across multiple events in the 24h window", async () => {
    await installEmbeddingMocks({
      usageRows: [
        { kind: "embedding", units: 1200 },
        { kind: "embedding", units: 800 },
        { kind: "memory_write", units: 1 },
      ],
    });
    const ai = fakeAi();
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "hello" });
    expect(response.status).toBe(429);
    expect(ai.run).not.toHaveBeenCalled();
  });
});

describe("POST /v1/embeddings Workers AI binding", () => {
  it.each([
    ["nested data", (vector) => ({ data: [vector] })],
    ["flat data", (vector) => ({ data: vector })],
    ["wrapped embedding", (vector) => ({ data: [{ embedding: vector }] })],
    ["top-level embedding", (vector) => ({ embedding: vector })],
  ])("accepts the %s response shape", async (_label, buildResult) => {
    const vector = validEmbedding(2);
    const mock = await installEmbeddingMocks();
    const ai = fakeAi(buildResult(vector));
    const token = await makeFirebaseToken({ sub: "embed-user" });
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "  hello world  " }, { token });

    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload.embedding).toEqual(vector);
    expect(payload.model).toBe("@cf/baai/bge-small-en-v1.5");
    expect(payload.dimensions).toBe(EMBEDDING_DIMENSIONS);

    expect(ai.run).toHaveBeenCalledWith("@cf/baai/bge-small-en-v1.5", { text: ["hello world"] });

    const usageCall = mock.calls.find((call) => isUsageInsert(call));
    expect(usageCall).toBeTruthy();
    expect(usageCall.json()).toEqual({
      user_id: "embed-user",
      kind: "embedding",
      units: 1,
    });
    expect(usageCall.headers.get("prefer")).toBe("return=minimal");
    expect(usageCall.headers.get("authorization")).toBe(`Bearer ${token}`);
  });

  it("rejects vectors with the wrong dimension", async () => {
    const mock = await installEmbeddingMocks();
    const ai = fakeAi({ data: [validEmbedding().slice(0, 383)] });
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "hello" });
    expect(response.status).toBe(502);
    expect(await response.json()).toEqual({
      error: "embedding_invalid_dimension",
      expected: 384,
    });
    expect(mock.calls.some((call) => isUsageInsert(call))).toBe(false);
  });

  it("rejects vectors containing non-finite numbers", async () => {
    await installEmbeddingMocks();
    const vector = validEmbedding();
    vector[10] = Number.NaN;
    const ai = fakeAi({ data: [vector] });
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "hello" });
    expect(response.status).toBe(502);
    expect((await response.json()).error).toBe("embedding_invalid_dimension");
  });

  it("rejects vectors containing non-numeric entries", async () => {
    await installEmbeddingMocks();
    const vector = validEmbedding();
    vector[0] = "0.1";
    const ai = fakeAi({ data: [vector] });
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "hello" });
    expect(response.status).toBe(502);
    expect((await response.json()).error).toBe("embedding_invalid_dimension");
  });

  it("surfaces AI binding errors as 502 embedding_failed", async () => {
    await installEmbeddingMocks();
    const ai = { run: vi.fn(async () => { throw new Error("ai down"); }) };
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "hello" });
    expect(response.status).toBe(502);
    const payload = await response.json();
    expect(payload).toEqual({ error: "embedding_failed" });
  });
});

describe("POST /v1/embeddings REST fallback", () => {
  it("falls back to the Workers AI REST API when the binding is unavailable", async () => {
    const vector = validEmbedding(3);
    const mock = await installEmbeddingMocks({
      onRequest(call) {
        if (call.url.includes("/ai/run/")) {
          return jsonResponse({ result: { data: [vector] } });
        }
        return undefined;
      },
    });
    const env = makeEnv({
      CLOUDFLARE_ACCOUNT_ID: "acct-1",
      CLOUDFLARE_API_TOKEN: "cf-api-token",
    });
    const response = await postEmbedding(env, { text: "fallback text" });
    expect(response.status).toBe(200);
    expect((await response.json()).embedding).toEqual(vector);

    const restCall = mock.calls.find((call) => call.url.includes("/ai/run/"));
    expect(restCall.url).toBe(
      "https://api.cloudflare.com/client/v4/accounts/acct-1/ai/run/%40cf%2Fbaai%2Fbge-small-en-v1.5",
    );
    expect(restCall.headers.get("authorization")).toBe("Bearer cf-api-token");
    expect(restCall.json()).toEqual({ text: ["fallback text"] });
  });

  it("falls back when the AI binding throws", async () => {
    const vector = validEmbedding(4);
    await installEmbeddingMocks({
      onRequest(call) {
        if (call.url.includes("/ai/run/")) return jsonResponse({ result: { data: [vector] } });
        return undefined;
      },
    });
    const ai = { run: vi.fn(async () => { throw new Error("binding missing"); }) };
    const env = makeEnv({
      AI: ai,
      CLOUDFLARE_ACCOUNT_ID: "acct-1",
      CLOUDFLARE_API_TOKEN: "cf-api-token",
    });
    const response = await postEmbedding(env, { text: "fallback text" });
    expect(response.status).toBe(200);
    expect(ai.run).toHaveBeenCalledTimes(1);
  });

  it("returns 502 embedding_failed when both AI paths fail", async () => {
    await installEmbeddingMocks({
      onRequest(call) {
        if (call.url.includes("/ai/run/")) return jsonResponse({ errors: [] }, { status: 500 });
        return undefined;
      },
    });
    const env = makeEnv({
      CLOUDFLARE_ACCOUNT_ID: "acct-1",
      CLOUDFLARE_API_TOKEN: "cf-api-token",
    });
    const response = await postEmbedding(env, { text: "hello" });
    expect(response.status).toBe(502);
    expect(await response.json()).toEqual({ error: "embedding_failed" });
  });

  it("returns 502 embedding_failed when no AI path is configured", async () => {
    await installEmbeddingMocks();
    const response = await postEmbedding(makeEnv(), { text: "hello" });
    expect(response.status).toBe(502);
    expect(await response.json()).toEqual({ error: "embedding_failed" });
  });

  it("does not fail the request when usage accounting fails", async () => {
    await installEmbeddingMocks({
      recordUsageStatus: 500,
    });
    const ai = fakeAi();
    const response = await postEmbedding(makeEnv({ AI: ai }), { text: "hello" });
    expect(response.status).toBe(200);
  });
});
