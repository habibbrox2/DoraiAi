import { env as miniflareEnv } from "cloudflare:test";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index.js";
import {
  callWorker,
  encodeBase64,
  fakeBucket,
  fakeKv,
  installWorkerFetchMock,
  makeEnv,
  makeFirebaseToken,
} from "./helpers.js";

beforeEach(() => {
  vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

async function installEmptyFetchMock() {
  return installWorkerFetchMock(() => undefined);
}

const INVALID_KEYS = [
  "/absolute",
  "../escape",
  "a/../b",
  "a/./b",
  ".",
  "..",
  "a\\b",
  "bad\u0000key",
  "a//b",
  "a/",
  "a//",
];

describe("KV routes", () => {
  it("reports kv_not_configured when the KV binding is missing", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken();
    for (const options of [
      { path: "/v1/kv?key=notes", method: "GET" },
      { path: "/v1/kv", method: "PUT", body: { key: "notes", value: "v" } },
      { path: "/v1/kv?key=notes", method: "DELETE" },
    ]) {
      const response = await callWorker(worker, options.path, { ...options, token, env: makeEnv() });
      expect(response.status).toBe(500);
      expect(await response.json()).toEqual({ error: "kv_not_configured" });
    }
  });

  it("validates key and value for KV writes", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken();
    const env = makeEnv({ KV: fakeKv() });

    let response = await callWorker(worker, "/v1/kv", { method: "PUT", token, env, body: { value: "v" } });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "key_required" });

    response = await callWorker(worker, "/v1/kv", { method: "PUT", token, env, body: { key: "k" } });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "value_required" });

    response = await callWorker(worker, "/v1/kv", {
      method: "PUT",
      token,
      env,
      body: { key: "k", value: 42 },
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "value_required" });

    response = await callWorker(worker, "/v1/kv", { method: "GET", token, env });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "key_required" });

    response = await callWorker(worker, "/v1/kv", { method: "DELETE", token, env });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "key_required" });
  });

  it("round-trips KV values under a per-user key prefix", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken({ sub: "kv-user" });
    const kv = fakeKv();
    const env = makeEnv({ KV: kv });

    let response = await callWorker(worker, "/v1/kv?key=missing", { token, env });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ found: false, key: "missing", value: null });

    response = await callWorker(worker, "/v1/kv", {
      method: "PUT",
      token,
      env,
      body: { key: "notes/today", value: "hello" },
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true });
    expect([...kv.store.keys()]).toEqual(["users/kv-user/notes/today"]);
    expect(kv.store.has("notes/today")).toBe(false);

    response = await callWorker(worker, "/v1/kv?key=notes%2Ftoday", { token, env });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ found: true, key: "notes/today", value: "hello" });

    response = await callWorker(worker, "/v1/kv?key=notes%2Ftoday", { method: "DELETE", token, env });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true });
    expect(kv.store.size).toBe(0);

    response = await callWorker(worker, "/v1/kv?key=notes%2Ftoday", { token, env });
    expect((await response.json()).found).toBe(false);
  });

  it("isolates KV entries between users", async () => {
    await installEmptyFetchMock();
    const kv = fakeKv();
    const env = makeEnv({ KV: kv });
    const tokenA = await makeFirebaseToken({ sub: "user-a" });
    const tokenB = await makeFirebaseToken({ sub: "user-b" });

    await callWorker(worker, "/v1/kv", { method: "PUT", token: tokenA, env, body: { key: "doc", value: "from-a" } });
    const responseB = await callWorker(worker, "/v1/kv?key=doc", { token: tokenB, env });
    expect(await responseB.json()).toEqual({ found: false, key: "doc", value: null });

    const responseA = await callWorker(worker, "/v1/kv?key=doc", { token: tokenA, env });
    expect(await responseA.json()).toEqual({ found: true, key: "doc", value: "from-a" });
  });

  it.each(INVALID_KEYS)("rejects unsafe KV key %j", async (key) => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken();
    const kv = fakeKv();
    const env = makeEnv({ KV: kv });
    const query = encodeURIComponent(key);

    let response = await callWorker(worker, `/v1/kv?key=${query}`, { token, env });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "invalid_key" });

    response = await callWorker(worker, "/v1/kv", {
      method: "PUT",
      token,
      env,
      body: { key, value: "v" },
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "invalid_key" });

    response = await callWorker(worker, `/v1/kv?key=${query}`, { method: "DELETE", token, env });
    expect(response.status).toBe(400);
    expect(kv.store.size).toBe(0);
  });

  it("caps the final scoped key at 512 UTF-8 bytes while allowing exact-boundary keys", async () => {
    await installEmptyFetchMock();
    const sub = "kv-size-user";
    const token = await makeFirebaseToken({ sub });
    const kv = fakeKv();
    const env = makeEnv({ KV: kv });
    const prefixBytes = new TextEncoder().encode(`users/${sub}/`).byteLength;

    for (const key of [
      "a".repeat(513 - prefixBytes),
      "क".repeat(Math.floor((512 - prefixBytes) / 3) + 1),
      "a".repeat(513),
    ]) {
      const response = await callWorker(worker, "/v1/kv", {
        method: "PUT",
        token,
        env,
        body: { key, value: "v" },
      });
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "invalid_key" });
    }
    expect(kv.store.size).toBe(0);

    const allowedKey = "ক".repeat(Math.floor((512 - prefixBytes) / 3));
    const put = await callWorker(worker, "/v1/kv", {
      method: "PUT",
      token,
      env,
      body: { key: allowedKey, value: "বাংলা" },
    });
    expect(put.status).toBe(200);
    const storedKey = [...kv.store.keys()][0];
    expect(new TextEncoder().encode(storedKey).byteLength).toBeLessThanOrEqual(512);
    const get = await callWorker(worker, `/v1/kv?key=${encodeURIComponent(allowedKey)}`, {
      token,
      env,
    });
    expect(await get.json()).toEqual({ found: true, key: allowedKey, value: "বাংলা" });
  });

  it("works against the Miniflare KV binding", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken({ sub: "miniflare-kv-user" });
    const env = makeEnv({ KV: miniflareEnv.KV });

    let response = await callWorker(worker, "/v1/kv", {
      method: "PUT",
      token,
      env,
      body: { key: "integration", value: "stored" },
    });
    expect(response.status).toBe(200);

    response = await callWorker(worker, "/v1/kv?key=integration", { token, env });
    expect(await response.json()).toEqual({ found: true, key: "integration", value: "stored" });

    response = await callWorker(worker, "/v1/kv?key=integration", { method: "DELETE", token, env });
    expect(response.status).toBe(200);

    response = await callWorker(worker, "/v1/kv?key=integration", { token, env });
    expect((await response.json()).found).toBe(false);
  });
});

describe("blob routes", () => {
  it("reports r2_not_configured when the R2 binding is missing", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken();
    for (const options of [
      { path: "/v1/blob?key=file", method: "GET" },
      { path: "/v1/blob", method: "PUT", body: { key: "file", valueBase64: encodeBase64("x") } },
      { path: "/v1/blob?key=file", method: "DELETE" },
    ]) {
      const response = await callWorker(worker, options.path, { ...options, token, env: makeEnv() });
      expect(response.status).toBe(500);
      expect(await response.json()).toEqual({ error: "r2_not_configured" });
    }
  });

  it("validates blob keys and base64 contents", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken();
    const env = makeEnv({ BUCKET: fakeBucket() });

    let response = await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token,
      env,
      body: { valueBase64: encodeBase64("x") },
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "key_required" });

    response = await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token,
      env,
      body: { key: "file" },
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "value_base64_required" });

    response = await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token,
      env,
      body: { key: "file", valueBase64: "!!!not-valid-base64!!!" },
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "invalid_value_base64" });

    response = await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token,
      env,
      body: { key: "file", valueBase64: "-_8=" },
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "invalid_value_base64" });

    response = await callWorker(worker, "/v1/blob", { method: "GET", token, env });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "key_required" });
  });

  it("round-trips binary blob contents with content type", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken({ sub: "blob-user" });
    const bucket = fakeBucket();
    const env = makeEnv({ BUCKET: bucket });
    const rawBytes = [0, 1, 2, 127, 128, 255];
    let binary = "";
    for (const byte of rawBytes) binary += String.fromCharCode(byte);
    const valueBase64 = btoa(binary);

    let response = await callWorker(worker, "/v1/blob?key=dir%2Ffile.bin", { token, env });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ found: false });

    response = await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token,
      env,
      body: { key: "dir/file.bin", valueBase64, contentType: "application/octet-stream" },
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true });
    expect([...bucket.objects.keys()]).toEqual(["users/blob-user/dir/file.bin"]);

    response = await callWorker(worker, "/v1/blob?key=dir%2Ffile.bin", { token, env });
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload).toEqual({
      found: true,
      key: "dir/file.bin",
      valueBase64,
      contentType: "application/octet-stream",
    });

    response = await callWorker(worker, "/v1/blob?key=dir%2Ffile.bin", { method: "DELETE", token, env });
    expect(response.status).toBe(200);
    expect(bucket.objects.size).toBe(0);

    response = await callWorker(worker, "/v1/blob?key=dir%2Ffile.bin", { token, env });
    expect(await response.json()).toEqual({ found: false });
  });

  it("omits contentType when the blob was stored without one", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken();
    const env = makeEnv({ BUCKET: fakeBucket() });
    await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token,
      env,
      body: { key: "plain.txt", valueBase64: encodeBase64("hello") },
    });
    const response = await callWorker(worker, "/v1/blob?key=plain.txt", { token, env });
    const payload = await response.json();
    expect(payload).toEqual({
      found: true,
      key: "plain.txt",
      valueBase64: encodeBase64("hello"),
      contentType: null,
    });
  });

  it("accepts an empty base64 value as a zero-byte blob", async () => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken();
    const bucket = fakeBucket();
    const env = makeEnv({ BUCKET: bucket });
    let response = await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token,
      env,
      body: { key: "empty.bin", valueBase64: "" },
    });
    expect(response.status).toBe(200);
    expect([...bucket.objects.keys()]).toEqual(["users/firebase-user-123/empty.bin"]);

    response = await callWorker(worker, "/v1/blob?key=empty.bin", { token, env });
    expect(await response.json()).toEqual({
      found: true,
      key: "empty.bin",
      valueBase64: "",
      contentType: null,
    });
  });

  it("isolates blobs between users", async () => {
    await installEmptyFetchMock();
    const bucket = fakeBucket();
    const env = makeEnv({ BUCKET: bucket });
    const tokenA = await makeFirebaseToken({ sub: "blob-a" });
    const tokenB = await makeFirebaseToken({ sub: "blob-b" });

    await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token: tokenA,
      env,
      body: { key: "doc.txt", valueBase64: encodeBase64("secret") },
    });
    const response = await callWorker(worker, "/v1/blob?key=doc.txt", { token: tokenB, env });
    expect(await response.json()).toEqual({ found: false });
  });

  it.each(INVALID_KEYS)("rejects unsafe blob key %j", async (key) => {
    await installEmptyFetchMock();
    const token = await makeFirebaseToken();
    const bucket = fakeBucket();
    const env = makeEnv({ BUCKET: bucket });
    const query = encodeURIComponent(key);

    let response = await callWorker(worker, `/v1/blob?key=${query}`, { token, env });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "invalid_key" });

    response = await callWorker(worker, "/v1/blob", {
      method: "PUT",
      token,
      env,
      body: { key, valueBase64: encodeBase64("x") },
    });
    expect(response.status).toBe(400);
    expect(bucket.objects.size).toBe(0);

    response = await callWorker(worker, `/v1/blob?key=${query}`, { method: "DELETE", token, env });
    expect(response.status).toBe(400);
  });
});
