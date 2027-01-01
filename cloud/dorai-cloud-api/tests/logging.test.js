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
  validEmbedding,
} from "./helpers.js";

let logSpy;

beforeEach(() => {
  logSpy = vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

function logEntries() {
  return logSpy.mock.calls.map(([line]) => JSON.parse(line));
}

describe("request logging and redaction", () => {
  it("logs only request metadata for a successful memory write", async () => {
    const ciphertext = "cipher-secret-value-do-not-log";
    const iv = "iv-secret-value";
    const embedding = validEmbedding(7);
    await installWorkerFetchMock(async (call) => {
      if (isUsageQuery(call)) return jsonResponse([]);
      if (isUsageInsert(call)) return jsonResponse([], { status: 201 });
      if (call.method === "POST" && call.url.includes("/rest/v1/memories")) {
        return jsonResponse([call.json()]);
      }
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "log-user" });
    const response = await callWorker(worker, "/v1/memories", {
      method: "POST",
      token,
      env: makeEnv(),
      headers: { "cf-ray": "ray-12345" },
      body: {
        key: "log-key",
        content_ciphertext: ciphertext,
        content_iv: iv,
        embedding,
      },
    });
    expect(response.status).toBe(200);

    const entries = logEntries();
    expect(entries).toHaveLength(1);
    const entry = entries[0];
    expect(entry).toEqual({
      app: "dorai-cloud-api",
      requestId: "ray-12345",
      userId: "log-user",
      path: "/v1/memories",
      method: "POST",
      status: 200,
      ms: expect.any(Number),
    });
    expect(entry.ms).toBeGreaterThanOrEqual(0);

    const serialized = JSON.stringify(entries);
    expect(serialized).not.toContain(token);
    expect(serialized).not.toContain(ciphertext);
    expect(serialized).not.toContain(iv);
    expect(serialized).not.toContain("log-key");
  });

  it("generates a request id when cf-ray is absent", async () => {
    await installWorkerFetchMock((call) => {
      if (isUsageQuery(call)) return jsonResponse([]);
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/usage", { token, env: makeEnv() });
    expect(response.status).toBe(200);
    const [entry] = logEntries();
    expect(typeof entry.requestId).toBe("string");
    expect(entry.requestId.length).toBeGreaterThan(10);
  });

  it("does not log unauthenticated requests or health probes", async () => {
    const response = await callWorker(worker, "/v1/usage", { env: makeEnv() });
    expect(response.status).toBe(401);
    expect(logEntries()).toHaveLength(0);

    const health = await callWorker(worker, "/v1/health", { env: makeEnv() });
    expect(health.status).toBe(200);
    expect(logEntries()).toHaveLength(0);
  });

  it("logs authenticated 404s with metadata and no credentials", async () => {
    await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken({ sub: "log-404-user" });
    const response = await callWorker(worker, "/v1/does-not-exist?secret=value", {
      token,
      env: makeEnv(),
    });
    expect(response.status).toBe(404);
    const entries = logEntries();
    expect(entries).toHaveLength(1);
    expect(entries[0]).toMatchObject({
      path: "/v1/does-not-exist",
      method: "GET",
      status: 404,
      userId: "log-404-user",
    });
    expect(JSON.stringify(entries[0])).not.toContain(token);
    expect(JSON.stringify(entries[0])).not.toContain("secret=value");
  });

  it("logs 500 errors without leaking the caller token or request body", async () => {
    await installWorkerFetchMock((call) => {
      if (isUsageQuery(call)) {
        return jsonResponse({ message: "database unavailable" }, { status: 503 });
      }
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "log-500-user" });
    const response = await callWorker(worker, "/v1/memories", {
      method: "POST",
      token,
      env: makeEnv(),
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        key: "log-key",
        content_ciphertext: "cipher-secret-do-not-log",
        content_iv: "iv-secret",
      }),
    });
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "internal_error" });

    const entries = logEntries();
    expect(entries).toHaveLength(1);
    expect(entries[0]).toMatchObject({
      path: "/v1/memories",
      method: "POST",
      status: 500,
      userId: "log-500-user",
    });
    const serialized = JSON.stringify(entries);
    expect(serialized).not.toContain(token);
    expect(serialized).not.toContain("cipher-secret-do-not-log");
    expect(serialized).not.toContain("iv-secret");
  });

  it("does not log failed authentication details", async () => {
    const response = await callWorker(worker, "/v1/usage", {
      token: "malformed-token-value",
      env: makeEnv(),
    });
    expect(response.status).toBe(401);
    expect(logEntries()).toHaveLength(0);
  });
});
