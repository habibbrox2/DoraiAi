import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index.js";
import {
  callWorker,
  installWorkerFetchMock,
  makeEnv,
  makeFirebaseToken,
} from "./helpers.js";

let token;

beforeEach(async () => {
  vi.spyOn(console, "log").mockImplementation(() => {});
  await installWorkerFetchMock(() => undefined);
  token = await makeFirebaseToken();
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("GET /v1/services", () => {
  it("reports which bindings are configured", async () => {
    let response = await callWorker(worker, "/v1/services", { token, env: makeEnv() });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      services: {
        workers_ai: false,
        kv: false,
        r2: false,
        d1: false,
        vectorize: false,
        queues: false,
        analytics_engine: false,
        firebase_data_connect: false,
        firebase_firestore: true,
        firebase_rtdb: false,
        nvidia: false,
        google_ai: false,
      },
    });

    const fullEnv = makeEnv({
      AI: { run: vi.fn() },
      KV: { get: vi.fn() },
      BUCKET: { get: vi.fn() },
      DB: { prepare: vi.fn() },
      VECTORIZE: { query: vi.fn() },
      QUEUE: { send: vi.fn() },
      ANALYTICS: { writeDataPoint: vi.fn() },
      FIREBASE_DATA_CONNECT_URL: "https://dataconnect.example.com",
      FIREBASE_RTDB_URL: "https://rtdb.example.com",
      NVIDIA_API_KEY: "nvidia-key",
      GOOGLE_AI_API_KEY: "google-key",
    });
    response = await callWorker(worker, "/v1/services", { token, env: fullEnv });
    expect((await response.json()).services).toEqual({
      workers_ai: true,
      kv: true,
      r2: true,
      d1: true,
      vectorize: true,
      queues: true,
      analytics_engine: true,
      firebase_data_connect: true,
      firebase_firestore: true,
      firebase_rtdb: true,
      nvidia: true,
      google_ai: true,
    });
  });

  it("accepts GEMINI_API_KEY as the Google AI credential", async () => {
    const response = await callWorker(worker, "/v1/services", {
      token,
      env: makeEnv({ GEMINI_API_KEY: "gemini-key" }),
    });
    expect((await response.json()).services.google_ai).toBe(true);
  });
});

describe("D1 status", () => {
  it("returns d1_not_configured when no DB binding exists", async () => {
    const response = await callWorker(worker, "/v1/d1/status", { token, env: makeEnv() });
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "d1_not_configured" });
  });

  it("returns ok when a DB binding exists", async () => {
    const response = await callWorker(worker, "/v1/d1/status", {
      token,
      env: makeEnv({ DB: { prepare: vi.fn() } }),
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true, service: "d1" });
  });
});

describe("Vectorize query", () => {
  it("returns vectorize_not_configured when the binding is missing", async () => {
    const response = await callWorker(worker, "/v1/vectorize/query", {
      method: "POST",
      token,
      env: makeEnv(),
      body: { vector: [0.1, 0.2] },
    });
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "vectorize_not_configured" });
  });

  it("requires a vector", async () => {
    const query = vi.fn();
    for (const body of [{}, { vector: "not-an-array" }, { vector: null }]) {
      const response = await callWorker(worker, "/v1/vectorize/query", {
        method: "POST",
        token,
        env: makeEnv({ VECTORIZE: { query } }),
        body,
      });
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "vector_required" });
    }
    expect(query).not.toHaveBeenCalled();
  });

  it("forwards clamped topK and metadata options and returns matches", async () => {
    const query = vi.fn(async () => ({ matches: [{ id: "doc-1", score: 0.9 }] }));
    const env = makeEnv({ VECTORIZE: { query } });

    let response = await callWorker(worker, "/v1/vectorize/query", {
      method: "POST",
      token,
      env,
      body: { vector: [0.5, 0.5] },
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ matches: [{ id: "doc-1", score: 0.9 }] });
    expect(query).toHaveBeenLastCalledWith([0.5, 0.5], {
      topK: 5,
      returnMetadata: "none",
      returnValues: false,
    });

    await callWorker(worker, "/v1/vectorize/query", {
      method: "POST",
      token,
      env,
      body: { vector: [1], topK: 999, returnMetadata: "indexed", returnValues: true },
    });
    expect(query).toHaveBeenLastCalledWith([1], {
      topK: 20,
      returnMetadata: "indexed",
      returnValues: true,
    });

    await callWorker(worker, "/v1/vectorize/query", {
      method: "POST",
      token,
      env,
      body: { vector: [1], topK: -3 },
    });
    expect(query).toHaveBeenLastCalledWith([1], {
      topK: 1,
      returnMetadata: "none",
      returnValues: false,
    });
  });

  it("returns an empty match list when the binding returns nothing", async () => {
    const response = await callWorker(worker, "/v1/vectorize/query", {
      method: "POST",
      token,
      env: makeEnv({ VECTORIZE: { query: vi.fn(async () => null) } }),
      body: { vector: [1] },
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ matches: [] });
  });
});

describe("Queue send", () => {
  it("returns queue_not_configured when the binding is missing", async () => {
    const response = await callWorker(worker, "/v1/queue/send", {
      method: "POST",
      token,
      env: makeEnv(),
      body: { message: { job: 1 } },
    });
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "queue_not_configured" });
  });

  it("requires a message", async () => {
    const send = vi.fn();
    const response = await callWorker(worker, "/v1/queue/send", {
      method: "POST",
      token,
      env: makeEnv({ QUEUE: { send } }),
      body: {},
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "message_required" });
    expect(send).not.toHaveBeenCalled();
  });

  it("sends the message payload", async () => {
    const send = vi.fn(async () => {});
    const response = await callWorker(worker, "/v1/queue/send", {
      method: "POST",
      token,
      env: makeEnv({ QUEUE: { send } }),
      body: { message: { job: 1, id: "abc" } },
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true });
    expect(send).toHaveBeenCalledWith({ job: 1, id: "abc" });
  });
});

describe("Analytics Engine", () => {
  it("returns analytics_engine_not_configured when the binding is missing", async () => {
    const response = await callWorker(worker, "/v1/analytics/event", {
      method: "POST",
      token,
      env: makeEnv(),
      body: { event: "opened" },
    });
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "analytics_engine_not_configured" });
  });

  it("writes a user-scoped data point with defaults", async () => {
    const writeDataPoint = vi.fn();
    const tokenWithSub = await makeFirebaseToken({ sub: "analytics-user" });
    const response = await callWorker(worker, "/v1/analytics/event", {
      method: "POST",
      token: tokenWithSub,
      env: makeEnv({ ANALYTICS: { writeDataPoint } }),
      body: { event: "opened" },
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true });
    expect(writeDataPoint).toHaveBeenCalledTimes(1);
    const point = writeDataPoint.mock.calls[0][0];
    expect(point.blobs).toEqual(["analytics-user", "opened"]);
    expect(point.indexes).toEqual(["analytics-user"]);
    expect(point.doubles).toHaveLength(1);
    expect(typeof point.doubles[0]).toBe("number");
  });

  it("stringifies and coerces caller-supplied blobs, doubles and indexes", async () => {
    const writeDataPoint = vi.fn();
    const response = await callWorker(worker, "/v1/analytics/event", {
      method: "POST",
      token,
      env: makeEnv({ ANALYTICS: { writeDataPoint } }),
      body: { blobs: ["a", 2], doubles: ["3.5", "nope"], indexes: [7] },
    });
    expect(response.status).toBe(200);
    expect(writeDataPoint).toHaveBeenCalledWith({
      blobs: ["a", "2"],
      doubles: [3.5, 0],
      indexes: ["7"],
    });
  });
});
