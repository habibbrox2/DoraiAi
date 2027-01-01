import { vi } from "vitest";

export const SUPABASE_URL = "https://test-project.supabase.co";
export const FIREBASE_PROJECT_ID = "dorai-ai-app";
export const EMBEDDING_DIMENSIONS = 384;
export const KID_FIREBASE = "test-firebase-kid";
export const KID_SUPABASE = "test-supabase-kid";
export const GOOGLE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
export const SUPABASE_JWKS_URL = `${SUPABASE_URL}/auth/v1/.well-known/jwks.json`;

let keyMaterialPromise = null;

function toBase64Url(bytes) {
  const view = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let binary = "";
  for (const byte of view) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function fromBase64Url(value) {
  const padded = value.replace(/-/g, "+").replace(/_/g, "/");
  const binary = atob(padded + "=".repeat((4 - (padded.length % 4)) % 4));
  return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}

function encodeJson(value) {
  return toBase64Url(new TextEncoder().encode(JSON.stringify(value)));
}

async function generateRsaKeyPair() {
  return crypto.subtle.generateKey(
    {
      name: "RSASSA-PKCS1-v1_5",
      modulusLength: 2048,
      publicExponent: new Uint8Array([1, 0, 1]),
      hash: "SHA-256",
    },
    true,
    ["sign", "verify"],
  );
}

async function generateEcKeyPair() {
  return crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]);
}

async function exportPublicJwk(publicKey, kid, alg) {
  const jwk = await crypto.subtle.exportKey("jwk", publicKey);
  return { ...jwk, kid, alg, use: "sig" };
}

export async function getTestKeys() {
  if (!keyMaterialPromise) {
    keyMaterialPromise = (async () => {
      const firebasePair = await generateRsaKeyPair();
      const supabasePair = await generateEcKeyPair();
      const roguePair = await generateRsaKeyPair();
      const firebaseJwk = await exportPublicJwk(firebasePair.publicKey, KID_FIREBASE, "RS256");
      const supabaseJwk = await exportPublicJwk(supabasePair.publicKey, KID_SUPABASE, "ES256");
      return {
        firebase: { ...firebasePair, jwk: firebaseJwk },
        supabase: { ...supabasePair, jwk: supabaseJwk },
        rogue: roguePair,
      };
    })();
  }
  return keyMaterialPromise;
}

export async function signJwt({ privateKey, alg, kid, claims, header = {} }) {
  const signingInput = `${encodeJson({ alg, typ: "JWT", kid, ...header })}.${encodeJson(claims)}`;
  const data = new TextEncoder().encode(signingInput);
  const signature =
    alg === "ES256"
      ? await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, privateKey, data)
      : await crypto.subtle.sign("RSASSA-PKCS1-v1_5", privateKey, data);
  return `${signingInput}.${toBase64Url(new Uint8Array(signature))}`;
}

export function firebaseClaims(overrides = {}) {
  const now = Math.floor(Date.now() / 1000);
  return {
    iss: `https://securetoken.google.com/${FIREBASE_PROJECT_ID}`,
    aud: FIREBASE_PROJECT_ID,
    sub: "firebase-user-123",
    email: "user@example.com",
    role: "authenticated",
    iat: now - 10,
    exp: now + 3600,
    auth_time: now - 10,
    ...overrides,
  };
}

export function supabaseClaims(overrides = {}) {
  const now = Math.floor(Date.now() / 1000);
  return {
    iss: `${SUPABASE_URL}/auth/v1`,
    sub: "supabase-user-456",
    email: "supabase@example.com",
    role: "authenticated",
    iat: now - 10,
    exp: now + 3600,
    ...overrides,
  };
}

export async function makeFirebaseToken(overrides = {}, options = {}) {
  const keys = await getTestKeys();
  const { claims = {}, ...signOptions } = options;
  return signJwt({
    privateKey: keys.firebase.privateKey,
    alg: "RS256",
    kid: KID_FIREBASE,
    claims: firebaseClaims({ ...overrides, ...claims }),
    ...signOptions,
  });
}

export async function makeSupabaseToken(overrides = {}, options = {}) {
  const keys = await getTestKeys();
  return signJwt({
    privateKey: keys.supabase.privateKey,
    alg: "ES256",
    kid: KID_SUPABASE,
    claims: supabaseClaims(overrides),
    ...options,
  });
}

export function makeEnv(overrides = {}) {
  return {
    SUPABASE_URL,
    SUPABASE_ANON_KEY: "test-anon-key",
    FIREBASE_PROJECT_ID,
    ...overrides,
  };
}

export function jsonResponse(payload, { status = 200, headers = {} } = {}) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { "content-type": "application/json", ...headers },
  });
}

export function textResponse(text, { status = 200, headers = {} } = {}) {
  return new Response(text, {
    status,
    headers: { "content-type": "text/plain", ...headers },
  });
}

export function installFetchMock(handler) {
  const calls = [];
  const fetchSpy = vi.fn(async (input, init = {}) => {
    const url = typeof input === "string" ? input : input.url;
    const method = (
      init.method ||
      (typeof input === "string" ? "GET" : input.method) ||
      "GET"
    ).toUpperCase();
    const headers = new Headers(
      init.headers || (typeof input === "string" ? undefined : input.headers) || undefined,
    );
    let body = init.body;
    if (body === undefined && typeof input !== "string" && input.body) {
      body = await input.clone().text();
    } else if (body instanceof ArrayBuffer) {
      body = new TextDecoder().decode(body);
    } else if (body instanceof Uint8Array) {
      body = new TextDecoder().decode(body);
    }
    const call = {
      url,
      method,
      headers,
      body,
      json() {
        return JSON.parse(String(body));
      },
    };
    calls.push(call);
    return handler(call, calls.length - 1);
  });
  vi.stubGlobal("fetch", fetchSpy);
  return { calls, fetch: fetchSpy };
}

/**
 * Installs a fetch mock that always serves the test JWKS documents and
 * delegates every other request to `onRequest`. Unhandled requests fail loudly
 * so tests never reach the network.
 */
export async function installWorkerFetchMock(onRequest) {
  const keys = await getTestKeys();
  return installFetchMock(async (call) => {
    if (call.url === GOOGLE_JWKS_URL) {
      return jsonResponse({ keys: [keys.firebase.jwk] });
    }
    if (call.url === SUPABASE_JWKS_URL) {
      return jsonResponse({ keys: [keys.supabase.jwk] });
    }
    const result = await onRequest(call);
    if (result instanceof Response) return result;
    throw new Error(`Unexpected fetch: ${call.method} ${call.url}`);
  });
}

export function isUsageQuery(call) {
  return (
    call.method === "GET" &&
    call.url.startsWith(`${SUPABASE_URL}/rest/v1/usage_events?select=kind,units`)
  );
}

export function isUsageInsert(call) {
  return call.method === "POST" && call.url === `${SUPABASE_URL}/rest/v1/usage_events`;
}

export function makeRequest(path, { method = "GET", token, body, headers = {} } = {}) {
  const requestHeaders = new Headers(headers);
  if (token) requestHeaders.set("authorization", `Bearer ${token}`);
  const init = { method, headers: requestHeaders };
  if (body !== undefined) {
    if (typeof body === "string") {
      init.body = body;
    } else {
      init.body = JSON.stringify(body);
      requestHeaders.set("content-type", "application/json");
    }
  }
  return new Request(`https://api.dorai.test${path}`, init);
}

export async function callWorker(worker, path, options = {}) {
  const { env = makeEnv(), ...requestOptions } = options;
  return worker.fetch(makeRequest(path, requestOptions), env);
}

export function validEmbedding(seed = 1) {
  return Array.from({ length: EMBEDDING_DIMENSIONS }, (_, index) => (index + seed) / 1000);
}

export function fakeKv() {
  const store = new Map();
  return {
    store,
    async get(key) {
      return store.has(key) ? store.get(key) : null;
    },
    async put(key, value) {
      store.set(key, String(value));
    },
    async delete(key) {
      store.delete(key);
    },
  };
}

export function fakeBucket() {
  const objects = new Map();
  return {
    objects,
    async get(key) {
      return objects.get(key) || null;
    },
    async put(key, bytes, options = {}) {
      objects.set(key, {
        bytes: new Uint8Array(bytes),
        httpMetadata: options.httpMetadata || {},
        async arrayBuffer() {
          return this.bytes.buffer.slice(
            this.bytes.byteOffset,
            this.bytes.byteOffset + this.bytes.byteLength,
          );
        },
      });
    },
    async delete(key) {
      objects.delete(key);
    },
  };
}

export function encodeBase64(text) {
  let binary = "";
  for (const byte of new TextEncoder().encode(text)) binary += String.fromCharCode(byte);
  return btoa(binary);
}

export async function makeServiceAccountJson(overrides = {}) {
  const keys = await crypto.subtle.generateKey(
    {
      name: "RSASSA-PKCS1-v1_5",
      modulusLength: 2048,
      publicExponent: new Uint8Array([1, 0, 1]),
      hash: "SHA-256",
    },
    true,
    ["sign", "verify"],
  );
  const pkcs8 = new Uint8Array(await crypto.subtle.exportKey("pkcs8", keys.privateKey));
  let binary = "";
  for (const byte of pkcs8) binary += String.fromCharCode(byte);
  const pem = `-----BEGIN PRIVATE KEY-----\n${btoa(binary)}\n-----END PRIVATE KEY-----\n`;
  return JSON.stringify({
    project_id: FIREBASE_PROJECT_ID,
    client_email: "provisioner@dorai-ai-app.iam.gserviceaccount.com",
    private_key: pem,
    ...overrides,
  });
}
