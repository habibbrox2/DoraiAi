import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index.js";
import {
  callWorker,
  firebaseClaims,
  getTestKeys,
  installWorkerFetchMock,
  isUsageQuery,
  jsonResponse,
  KID_FIREBASE,
  makeEnv,
  makeFirebaseToken,
  makeServiceAccountJson,
  makeSupabaseToken,
  signJwt,
  SUPABASE_URL,
} from "./helpers.js";

beforeEach(() => {
  vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

async function mockUsageEmpty() {
  return installWorkerFetchMock((call) => {
    if (isUsageQuery(call)) return jsonResponse([]);
    return undefined;
  });
}

describe("routing, health and CORS", () => {
  it("serves /v1/health without authentication", async () => {
    const response = await callWorker(worker, "/v1/health");
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      ok: true,
      service: "dorai-cloud-api",
      version: "v1",
    });
    expect(response.headers.get("access-control-allow-origin")).toBe("*");
  });

  it("answers CORS preflight requests with 204", async () => {
    const response = await callWorker(worker, "/v1/embeddings", { method: "OPTIONS" });
    expect(response.status).toBe(204);
    expect(response.headers.get("access-control-allow-origin")).toBe("*");
    expect(response.headers.get("access-control-allow-methods")).toBe("GET,POST,PUT,DELETE,OPTIONS");
    expect(response.headers.get("access-control-allow-headers")).toBe("authorization,content-type");
  });

  it("returns 404 for non-v1 paths without requiring auth", async () => {
    const response = await callWorker(worker, "/health");
    expect(response.status).toBe(404);
    expect(await response.json()).toEqual({ error: "not_found" });
  });

  it("requires a bearer token before routing unknown v1 paths", async () => {
    const response = await callWorker(worker, "/v1/unknown");
    expect(response.status).toBe(401);
    expect((await response.json()).error).toBe("unauthorized");
    expect(response.headers.get("access-control-allow-origin")).toBe("*");
  });

  it("returns 404 for authenticated unknown v1 paths", async () => {
    await mockUsageEmpty();
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/unknown", { token });
    expect(response.status).toBe(404);
    expect(await response.json()).toEqual({ error: "not_found" });
  });

  it("wraps unexpected route errors as 500 internal_error", async () => {
    await installWorkerFetchMock((call) => {
      if (isUsageQuery(call)) return jsonResponse({ message: "upstream exploded" }, { status: 503 });
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "internal_error" });
  });
});

describe("JWT authentication", () => {
  it("rejects requests without an Authorization header", async () => {
    const response = await callWorker(worker, "/v1/usage");
    expect(response.status).toBe(401);
    expect(await response.json()).toEqual({
      error: "unauthorized",
      message: "missing bearer token",
    });
  });

  it("rejects non-bearer Authorization schemes", async () => {
    const response = await callWorker(worker, "/v1/usage", {
      headers: { authorization: "Basic dXNlcjpwYXNz" },
    });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("missing bearer token");
  });

  it("rejects malformed tokens", async () => {
    const response = await callWorker(worker, "/v1/usage", { token: "not-a-jwt" });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("malformed token");
  });

  it("rejects tokens from an unknown issuer", async () => {
    await mockUsageEmpty();
    const keys = await getTestKeys();
    const now = Math.floor(Date.now() / 1000);
    const token = await signJwt({
      privateKey: keys.firebase.privateKey,
      alg: "RS256",
      kid: KID_FIREBASE,
      claims: {
        iss: "https://evil.example.com",
        aud: "dorai-ai-app",
        sub: "user-1",
        iat: now - 10,
        exp: now + 3600,
      },
    });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("invalid issuer");
  });

  it("rejects Firebase tokens with the wrong audience", async () => {
    await mockUsageEmpty();
    const token = await makeFirebaseToken({ aud: "some-other-project" });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("invalid audience");
  });

  it("rejects Supabase issuer prefix spoofing", async () => {
    await mockUsageEmpty();
    const token = await makeSupabaseToken({ iss: `${SUPABASE_URL}/auth/v1.evil.example` });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("invalid issuer");
  });

  it.each([
    ["missing", undefined],
    ["null", null],
    ["non-numeric", "9999999999"],
  ])("rejects tokens with a %s expiration claim", async (_label, exp) => {
    await mockUsageEmpty();
    const token = await makeFirebaseToken({ exp });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("token has no expiration");
  });

  it("rejects expired tokens", async () => {
    await mockUsageEmpty();
    const now = Math.floor(Date.now() / 1000);
    const token = await makeFirebaseToken({ iat: now - 7200, exp: now - 60 });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("token expired");
  });

  it("rejects tokens issued in the future", async () => {
    await mockUsageEmpty();
    const now = Math.floor(Date.now() / 1000);
    const token = await makeFirebaseToken({ iat: now + 600, exp: now + 3600 });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("token issued in future");
  });

  it("rejects Firebase tokens with a future auth_time", async () => {
    await mockUsageEmpty();
    const now = Math.floor(Date.now() / 1000);
    const token = await makeFirebaseToken({ auth_time: now + 600 });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("invalid auth_time");
  });

  it("rejects tokens without a subject", async () => {
    await mockUsageEmpty();
    const token = await makeFirebaseToken({ sub: "" });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("token has no subject");
  });

  it("rejects subjects containing path separators or control characters", async () => {
    await mockUsageEmpty();
    for (const sub of ["user/other", "user\\other", "user\u0000other"]) {
      const token = await makeFirebaseToken({ sub });
      const response = await callWorker(worker, "/v1/usage", { token });
      expect(response.status).toBe(401);
      expect((await response.json()).message).toBe("invalid subject");
    }
  });

  it("rejects tokens signed by an unknown key", async () => {
    await mockUsageEmpty();
    const keys = await getTestKeys();
    const token = await signJwt({
      privateKey: keys.rogue.privateKey,
      alg: "RS256",
      kid: KID_FIREBASE,
      claims: firebaseClaims(),
    });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("invalid signature");
  });

  it("rejects Firebase tokens whose kid is not in the JWKS", async () => {
    await mockUsageEmpty();
    const keys = await getTestKeys();
    const token = await signJwt({
      privateKey: keys.firebase.privateKey,
      alg: "RS256",
      kid: "unknown-kid",
      claims: firebaseClaims(),
    });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("signing key not found");
  });

  it("rejects unsupported signing algorithms", async () => {
    await mockUsageEmpty();
    const keys = await getTestKeys();
    const token = await signJwt({
      privateKey: keys.firebase.privateKey,
      alg: "HS256",
      kid: KID_FIREBASE,
      claims: firebaseClaims(),
    });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("unsupported token alg: HS256");
  });

  it("accepts Firebase RS256 tokens", async () => {
    await mockUsageEmpty();
    const token = await makeFirebaseToken({ sub: "firebase-user-abc" });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(200);
    expect((await response.json()).usage.embedding).toBe(0);
  });

  it("accepts Supabase ES256 tokens", async () => {
    await mockUsageEmpty();
    const token = await makeSupabaseToken({ sub: "supabase-user-xyz" });
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(200);
    expect((await response.json()).usage.embedding).toBe(0);
  });

  it("normalizes a trailing slash on SUPABASE_URL", async () => {
    await mockUsageEmpty();
    const token = await makeSupabaseToken({ sub: "supabase-slash-user" });
    const response = await callWorker(worker, "/v1/usage", {
      token,
      env: makeEnv({ SUPABASE_URL: `${SUPABASE_URL}/` }),
    });
    expect(response.status).toBe(200);
  });

  it("forwards the caller's own token to Supabase, never a service key", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (isUsageQuery(call)) return jsonResponse([]);
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(200);
    const usageCall = mock.calls.find((call) => isUsageQuery(call));
    expect(usageCall.headers.get("authorization")).toBe(`Bearer ${token}`);
    expect(usageCall.headers.get("apikey")).toBe("test-anon-key");
  });

  it("provisions the authenticated Firebase role when a service account is configured", async () => {
    const serviceAccountJson = await makeServiceAccountJson();

    const mock = await installWorkerFetchMock((call) => {
      if (call.url === "https://oauth2.googleapis.com/token") {
        return jsonResponse({ access_token: "google-access-token", expires_in: 3600 });
      }
      if (call.url === "https://identitytoolkit.googleapis.com/v1/projects/dorai-ai-app/accounts:update") {
        return jsonResponse({ localId: "firebase-user-role" });
      }
      if (isUsageQuery(call)) return jsonResponse([]);
      return undefined;
    });

    const token = await makeFirebaseToken({ sub: "firebase-user-role", role: "user" });
    const response = await callWorker(worker, "/v1/usage", {
      token,
      env: makeEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: serviceAccountJson }),
    });
    expect(response.status).toBe(200);

    const tokenCall = mock.calls.find((call) => call.url === "https://oauth2.googleapis.com/token");
    expect(tokenCall).toBeTruthy();
    expect(tokenCall.method).toBe("POST");
    expect(String(tokenCall.body)).toContain("grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer");

    const updateCall = mock.calls.find((call) => call.url.includes("accounts:update"));
    expect(updateCall).toBeTruthy();
    expect(updateCall.headers.get("authorization")).toBe("Bearer google-access-token");
    const updateBody = updateCall.json();
    expect(updateBody.localId).toBe("firebase-user-role");
    expect(JSON.parse(updateBody.customAttributes)).toEqual({ role: "authenticated" });
  });

  it("still serves requests when the Firebase service account JSON is malformed", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (isUsageQuery(call)) return jsonResponse([]);
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "firebase-user-role-fail", role: "user" });
    const response = await callWorker(worker, "/v1/usage", {
      token,
      env: makeEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: "{not-json" }),
    });
    expect(response.status).toBe(200);
    expect(mock.calls.some((call) => isUsageQuery(call))).toBe(true);
  });
});
