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
  SUPABASE_URL,
  validEmbedding,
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

async function postJson(path, body, { token, env = makeEnv() } = {}) {
  return callWorker(worker, path, {
    method: "POST",
    token: token || (await makeFirebaseToken()),
    body,
    env,
  });
}

describe("GET /v1/me", () => {
  it("auto-provisions the profile from the verified token and returns usage", async () => {
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        usageRows: [
          { kind: "embedding", units: 3 },
          { kind: "memory_write", units: 2 },
        ],
        onRequest(call) {
          if (call.url === `${SUPABASE_URL}/rest/v1/profiles?on_conflict=id`) {
            return jsonResponse([
              {
                id: "user-me",
                plan: "pro",
                display_name: "Dorai User",
                created_at: "2026-01-01T00:00:00.000Z",
              },
            ]);
          }
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken({ sub: "user-me", email: "me@example.com" });
    const response = await callWorker(worker, "/v1/me", { token });
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload.user_id).toBe("user-me");
    expect(payload.email).toBe("me@example.com");
    expect(payload.plan).toBe("pro");
    expect(payload.display_name).toBe("Dorai User");
    expect(payload.created_at).toBe("2026-01-01T00:00:00.000Z");
    expect(payload.usage).toMatchObject({ embedding: 3, memory_write: 2, vault_write: 0 });

    const profileCall = mock.calls.find((call) => call.url.includes("/rest/v1/profiles"));
    expect(profileCall.method).toBe("POST");
    expect(profileCall.headers.get("authorization")).toBe(`Bearer ${token}`);
    expect(profileCall.headers.get("prefer")).toBe("resolution=merge-duplicates,return=representation");
    const profileBody = profileCall.json();
    expect(profileBody.id).toBe("user-me");
    expect(typeof profileBody.updated_at).toBe("string");
  });

  it("defaults to the free plan when no profile row is returned", async () => {
    await installWorkerFetchMock(supabaseRouter({ onRequest: (call) => {
      if (call.url.includes("/rest/v1/profiles")) return jsonResponse([]);
      return undefined;
    } }));
    const token = await makeFirebaseToken({ sub: "user-new" });
    const response = await callWorker(worker, "/v1/me", { token });
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload.plan).toBe("free");
    expect(payload.display_name).toBeNull();
    expect(payload.created_at).toBeNull();
  });
});

describe("GET /v1/usage", () => {
  it("returns the aggregated usage and free-tier quotas", async () => {
    await installWorkerFetchMock(
      supabaseRouter({
        usageRows: [
          { kind: "embedding", units: 4 },
          { kind: "rag_search", units: 2 },
        ],
      }),
    );
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      usage: {
        embedding: 4,
        memory_write: 0,
        vault_write: 0,
        rag_search: 2,
        rag_ai_search: 0,
      },
      quota: {
        embedding: 2000,
        memory_write: 500,
        vault_write: 50,
        rag_search: 500,
        rag_ai_search: 200,
      },
    });
  });
});

describe("memories", () => {
  it("validates upsert input", async () => {
    await installWorkerFetchMock(supabaseRouter());
    const token = await makeFirebaseToken();
    const base = {
      key: "pref-1",
      content_ciphertext: "ciphertext",
      content_iv: "iv",
    };
    const cases = [
      [{ ...base, key: "" }, "key_required"],
      [{ ...base, key: "   " }, "key_required"],
      [{ ...base, content_ciphertext: "" }, "encrypted_content_required"],
      [{ ...base, content_iv: undefined }, "encrypted_content_required"],
    ];
    for (const [body, expectedError] of cases) {
      const response = await postJson("/v1/memories", body, { token });
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: expectedError });
    }

    for (const embedding of [
      validEmbedding().slice(0, 10),
      [...validEmbedding().slice(0, 383), "not-a-number"],
      Array.from({ length: 384 }, () => null),
    ]) {
      const response = await postJson("/v1/memories", { ...base, embedding }, { token });
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({
        error: "embedding_invalid_dimension",
        expected: 384,
      });
    }
  });

  it("upserts a memory scoped to the token subject and ignores body user_id", async () => {
    const embedding = validEmbedding(5);
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.method === "POST" && call.url.startsWith(`${SUPABASE_URL}/rest/v1/memories?on_conflict=`)) {
            const body = call.json();
            return jsonResponse([{ ...body, stored: true }]);
          }
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken({ sub: "owner-user" });
    const response = await postJson(
      "/v1/memories",
      {
        key: "  pref-1  ",
        category: "PROFILE",
        content_ciphertext: "ciphertext-1",
        content_iv: "iv-1",
        embedding,
        hit_count: 4,
        source: "chat",
        user_id: "victim-user",
      },
      { token },
    );
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload.ok).toBe(true);
    expect(payload.memory.stored).toBe(true);
    expect(payload.memory.user_id).toBe("owner-user");

    const upsertCall = mock.calls.find(
      (call) => call.method === "POST" && call.url.includes("/rest/v1/memories?on_conflict="),
    );
    expect(upsertCall.url).toBe(`${SUPABASE_URL}/rest/v1/memories?on_conflict=user_id,key`);
    expect(upsertCall.headers.get("prefer")).toBe("resolution=merge-duplicates,return=representation");
    expect(upsertCall.headers.get("authorization")).toBe(`Bearer ${token}`);
    const row = upsertCall.json();
    expect(row).toMatchObject({
      user_id: "owner-user",
      key: "pref-1",
      category: "PROFILE",
      content_ciphertext: "ciphertext-1",
      content_iv: "iv-1",
      embedding,
      hit_count: 4,
      source: "chat",
    });
    expect(typeof row.created_at).toBe("number");
    expect(row.created_at).toBe(row.updated_at);

    const usageCall = mock.calls.find((call) => isUsageInsert(call));
    expect(usageCall.json()).toEqual({ user_id: "owner-user", kind: "memory_write", units: 1 });
  });

  it("applies defaults and allows a null embedding", async () => {
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.method === "POST" && call.url.includes("/rest/v1/memories")) {
            return jsonResponse([call.json()]);
          }
          return undefined;
        },
      }),
    );
    const response = await postJson("/v1/memories", {
      key: "no-embedding",
      content_ciphertext: "c",
      content_iv: "i",
      hit_count: "many",
    });
    expect(response.status).toBe(200);
    const row = mock.calls.find((call) => call.method === "POST" && call.url.includes("/rest/v1/memories")).json();
    expect(row.embedding).toBeNull();
    expect(row.category).toBe("LEARNINGS");
    expect(row.hit_count).toBe(1);
    expect(row.source).toBeNull();
  });

  it("enforces the memory write quota", async () => {
    const mock = await installWorkerFetchMock(
      supabaseRouter({ usageRows: [{ kind: "memory_write", units: 500 }] }),
    );
    const response = await postJson("/v1/memories", {
      key: "quota-hit",
      content_ciphertext: "c",
      content_iv: "i",
    });
    expect(response.status).toBe(429);
    expect(await response.json()).toEqual({ error: "quota_exceeded", limit: 500 });
    expect(mock.calls.some((call) => call.method === "POST" && call.url.includes("/rest/v1/memories"))).toBe(false);
  });

  it("validates search input and clamps limit and threshold", async () => {
    const embedding = validEmbedding(6);
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.url === `${SUPABASE_URL}/rest/v1/rpc/match_user_memories`) {
            return jsonResponse([{ key: "m1" }]);
          }
          return undefined;
        },
      }),
    );

    for (const body of [{}, { embedding: [1, 2, 3] }, { embedding: null }]) {
      const bad = await postJson("/v1/memories/search", body);
      expect(bad.status).toBe(400);
      expect(await bad.json()).toEqual({ error: "embedding_required" });
    }

    const rpcCalls = () =>
      mock.calls.filter((call) => call.url === `${SUPABASE_URL}/rest/v1/rpc/match_user_memories`);

    let response = await postJson("/v1/memories/search", { embedding });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ memories: [{ key: "m1" }] });
    expect(rpcCalls()[0].json()).toEqual({
      p_query_embedding: embedding,
      p_match_threshold: 0.5,
      p_match_count: 5,
    });
    expect(rpcCalls()[0].headers.get("authorization")).toMatch(/^Bearer /);

    await postJson("/v1/memories/search", { embedding, limit: 1, threshold: 0.7 });
    expect(rpcCalls()[1].json()).toEqual({
      p_query_embedding: embedding,
      p_match_threshold: 0.7,
      p_match_count: 1,
    });

    await postJson("/v1/memories/search", { embedding, limit: 999 });
    expect(rpcCalls()[2].json().p_match_count).toBe(20);

    await postJson("/v1/memories/search", { embedding, limit: -5 });
    expect(rpcCalls()[3].json().p_match_count).toBe(1);

    await postJson("/v1/memories/search", { embedding, limit: 0 });
    expect(rpcCalls()[4].json().p_match_count).toBe(5);
  });

  it("returns an empty memories array when the RPC returns no rows", async () => {
    await installWorkerFetchMock(
      supabaseRouter({
        onRequest: (call) => {
          if (call.url.includes("/rest/v1/rpc/match_user_memories")) return jsonResponse(null);
          return undefined;
        },
      }),
    );
    const response = await postJson("/v1/memories/search", { embedding: validEmbedding() });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ memories: [] });
  });

  it("deletes a memory by key using the caller token", async () => {
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.method === "DELETE" && call.url.startsWith(`${SUPABASE_URL}/rest/v1/memories?key=eq.`)) {
            return new Response(null, { status: 204 });
          }
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken();

    const missing = await callWorker(worker, "/v1/memories", { method: "DELETE", token });
    expect(missing.status).toBe(400);
    expect(await missing.json()).toEqual({ error: "key_required" });

    const response = await callWorker(worker, "/v1/memories?key=a%2Fb%20c", {
      method: "DELETE",
      token,
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true });
    const deleteCall = mock.calls.find((call) => call.method === "DELETE");
    expect(deleteCall.url).toBe(`${SUPABASE_URL}/rest/v1/memories?key=eq.a%2Fb%20c`);
    expect(deleteCall.headers.get("authorization")).toBe(`Bearer ${token}`);
  });
});

describe("vault", () => {
  const envelope = { iv: "iv", ciphertext: "ciphertext", checksum: "checksum" };

  it("validates the vault envelope", async () => {
    await installWorkerFetchMock(supabaseRouter());
    for (const body of [{}, { iv: "iv" }, { ...envelope, checksum: "" }]) {
      const response = await callWorker(worker, "/v1/vault", { method: "PUT", token: await makeFirebaseToken(), body });
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "envelope_required" });
    }
  });

  it("enforces the vault write quota", async () => {
    await installWorkerFetchMock(supabaseRouter({ usageRows: [{ kind: "vault_write", units: 50 }] }));
    const response = await callWorker(worker, "/v1/vault", {
      method: "PUT",
      token: await makeFirebaseToken(),
      body: envelope,
    });
    expect(response.status).toBe(429);
    expect(await response.json()).toEqual({ error: "quota_exceeded", limit: 50 });
  });

  it("stores the envelope scoped to the caller token", async () => {
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.method === "POST" && call.url.includes("/rest/v1/vault_records")) {
            return new Response(null, { status: 201 });
          }
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken({ sub: "vault-owner" });
    const response = await callWorker(worker, "/v1/vault", {
      method: "PUT",
      token,
      body: {
        ...envelope,
        device_id: "device-1",
        payload_version: "3",
        user_id: "victim",
      },
    });
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload.ok).toBe(true);
    expect(typeof payload.updated_at).toBe("number");

    const vaultCall = mock.calls.find((call) => call.url.includes("/rest/v1/vault_records"));
    expect(vaultCall.method).toBe("POST");
    expect(vaultCall.headers.get("prefer")).toBe("return=minimal");
    const row = vaultCall.json();
    expect(row).toMatchObject({
      user_id: "vault-owner",
      device_id: "device-1",
      payload_version: 3,
      iv: "iv",
      ciphertext: "ciphertext",
      checksum: "checksum",
    });
    expect(typeof row.updated_at).toBe("number");
    const usageCall = mock.calls.find((call) => isUsageInsert(call));
    expect(usageCall.json()).toEqual({ user_id: "vault-owner", kind: "vault_write", units: 1 });
  });

  it("returns found=false when no vault row exists and the envelope otherwise", async () => {
    let rows = [];
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.url.startsWith(`${SUPABASE_URL}/rest/v1/vault_records?select=`)) return jsonResponse(rows);
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken();

    let response = await callWorker(worker, "/v1/vault", { token });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ found: false });

    rows = [{ iv: "iv", ciphertext: "ciphertext", checksum: "sum", payload_version: 2, device_id: "d1", updated_at: 123 }];
    response = await callWorker(worker, "/v1/vault", { token });
    expect(await response.json()).toEqual({ found: true, envelope: rows[0] });

    const getCall = mock.calls.find((call) => call.url.includes("/rest/v1/vault_records?select="));
    expect(getCall.url).toContain("order=updated_at.desc");
    expect(getCall.url).toContain("limit=1");
  });
});

describe("settings", () => {
  const snapshot = { iv: "iv", ciphertext: "ciphertext", checksum: "checksum" };

  it("validates the settings snapshot", async () => {
    await installWorkerFetchMock(supabaseRouter());
    const response = await callWorker(worker, "/v1/settings", {
      method: "PUT",
      token: await makeFirebaseToken(),
      body: { iv: "iv", ciphertext: "ciphertext" },
    });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "envelope_required" });
  });

  it("upserts the settings snapshot for the token subject", async () => {
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.method === "POST" && call.url.includes("/rest/v1/settings_snapshots")) {
            return new Response(null, { status: 201 });
          }
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken({ sub: "settings-owner" });
    const response = await callWorker(worker, "/v1/settings", {
      method: "PUT",
      token,
      body: { ...snapshot, user_id: "victim" },
    });
    expect(response.status).toBe(200);
    expect((await response.json()).ok).toBe(true);

    const putCall = mock.calls.find((call) => call.url.includes("/rest/v1/settings_snapshots"));
    expect(putCall.url).toBe(`${SUPABASE_URL}/rest/v1/settings_snapshots?on_conflict=user_id`);
    expect(putCall.headers.get("prefer")).toBe("resolution=merge-duplicates,return=minimal");
    const row = putCall.json();
    expect(row).toMatchObject({
      user_id: "settings-owner",
      iv: "iv",
      ciphertext: "ciphertext",
      checksum: "checksum",
    });
    expect(typeof row.updated_at).toBe("number");
  });

  it("reads find-or-not-found settings snapshots", async () => {
    let rows = [];
    await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.url.startsWith(`${SUPABASE_URL}/rest/v1/settings_snapshots?select=`)) return jsonResponse(rows);
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken();
    let response = await callWorker(worker, "/v1/settings", { token });
    expect(await response.json()).toEqual({ found: false });

    rows = [{ iv: "iv", ciphertext: "c", checksum: "s", updated_at: 42 }];
    response = await callWorker(worker, "/v1/settings", { token });
    expect(await response.json()).toEqual({ found: true, snapshot: rows[0] });
  });
});

describe("devices", () => {
  it("requires a platform", async () => {
    await installWorkerFetchMock(supabaseRouter());
    const response = await postJson("/v1/devices", { label: "my laptop" });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "platform_required" });
  });

  it("registers a device scoped to the token subject", async () => {
    const mock = await installWorkerFetchMock(
      supabaseRouter({
        onRequest(call) {
          if (call.url.includes("/rest/v1/devices?on_conflict=")) return jsonResponse([call.json()]);
          return undefined;
        },
      }),
    );
    const token = await makeFirebaseToken({ sub: "device-owner" });
    let response = await postJson(
      "/v1/devices",
      { platform: "android", push_token: "push-token", user_id: "victim" },
      { token },
    );
    expect(response.status).toBe(200);
    let payload = await response.json();
    expect(payload.ok).toBe(true);
    expect(payload.device.user_id).toBe("device-owner");
    expect(payload.device.label).toBe("android");
    expect(payload.device.push_token).toBe("push-token");
    const call = mock.calls.find((c) => c.url.includes("/rest/v1/devices?on_conflict="));
    expect(call.url).toBe(`${SUPABASE_URL}/rest/v1/devices?on_conflict=user_id,platform,label`);
    expect(call.json()).toMatchObject({
      user_id: "device-owner",
      platform: "android",
      label: "android",
      push_token: "push-token",
    });

    response = await postJson("/v1/devices", { platform: "ios", label: "iPhone" }, { token });
    expect(response.status).toBe(200);
    payload = await response.json();
    expect(payload.device.label).toBe("iPhone");
    expect(payload.device.push_token).toBeNull();
  });
});
