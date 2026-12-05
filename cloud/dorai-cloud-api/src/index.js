/**
 * DORAI AI Cloud API — edge facade in front of Supabase.
 *
 * Responsibilities:
 *  - verify the end-user's Supabase Auth JWT (RS256, JWKS)
 *  - expose a small, versioned surface (/v1/*) the app can call
 *  - keep the Workers AI credential server-side
 *  - enforce per-user quotas and never log bodies, tokens or ciphertext
 *
 * Authorization model: the Worker never holds a Supabase service-role key. It
 * forwards the caller's own access token to PostgREST, so RLS stays the single
 * isolation boundary and the database can never be reached with elevated rights
 * from this code path. The caller's user id is taken only from the verified
 * token — never from a request body.
 */

const API_VERSION = "v1";
const EMBEDDING_MODEL = "@cf/baai/bge-small-en-v1.5";
const EMBEDDING_DIMENSIONS = 384;
const FIREBASE_PROJECT_ID = "dorai-ai-app";
const AGENT_MEMORY_PROFILE_PREFIX = "dorai-user-";

/** Free-tier guardrails (per user, rolling 24h). */
const QUOTA = {
  embedding: 2000,
  memory_write: 500,
  vault_write: 50,
  rag_search: 500,
  rag_ai_search: 200,
  agent_memory_recall: 500,
  agent_memory_ingest: 200,
  agent_memory_remember: 500,
};

const CORS_HEADERS = {
  "access-control-allow-origin": "*",
  "access-control-allow-headers": "authorization,content-type",
  "access-control-allow-methods": "GET,POST,PUT,DELETE,OPTIONS",
};

export default {
  async fetch(request, env) {
    const startedAt = Date.now();
    const requestId = request.headers.get("cf-ray") || crypto.randomUUID();
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    if (!url.pathname.startsWith(`/${API_VERSION}/`)) {
      return json({ error: "not_found" }, 404);
    }

    if (url.pathname === `/${API_VERSION}/health`) {
      return json({ ok: true, service: "dorai-cloud-api", version: API_VERSION }, 200);
    }

    let session;
    try {
      const token = extractBearerToken(request);
      session = await verifyJwt(token, env);
      await ensureFirebaseAuthenticatedRole(session, env);
    } catch (error) {
      return json({ error: "unauthorized", message: String(error.message || error) }, 401);
    }

    try {
      const response = await route(request, url, env, session);
      log({
        requestId,
        userId: session.sub,
        path: url.pathname,
        method: request.method,
        status: response.status,
        ms: Date.now() - startedAt,
      });
      return response;
    } catch (error) {
      log({
        requestId,
        userId: session.sub,
        path: url.pathname,
        method: request.method,
        status: 500,
        ms: Date.now() - startedAt,
        error: String(error.message || error),
      });
      return json({ error: "internal_error" }, 500);
    }
  },
};

async function route(request, url, env, session) {
  const path = url.pathname.replace(`/${API_VERSION}/`, "");
  const userId = session.sub;

  if (path === "me" && request.method === "GET") return handleMe(env, session);
  if (path === "embeddings" && request.method === "POST") return handleEmbeddings(request, env, session);
  if (path === "memories" && request.method === "POST") return handleMemoryUpsert(request, env, session);
  if (path === "memories/search" && request.method === "POST") return handleMemorySearch(request, env, session);
  if (path === "memories" && request.method === "DELETE") return handleMemoryDelete(request, env, session);
  if (path === "vault" && request.method === "PUT") return handleVaultPut(request, env, session);
  if (path === "vault" && request.method === "GET") return handleVaultGet(env, session);
  if (path === "settings" && request.method === "PUT") return handleSettingsPut(request, env, session);
  if (path === "settings" && request.method === "GET") return handleSettingsGet(env, session);
  if (path === "devices" && request.method === "POST") return handleDeviceRegister(request, env, session);
  if (path === "rag/search" && request.method === "POST") return handleRagSearch(request, env, session);
  if (path === "rag/ai-search" && request.method === "POST") return handleRagAiSearch(request, env, session);
  if (path === "agent-memory/recall" && request.method === "POST") return handleAgentMemoryRecall(request, env, session);
  if (path === "agent-memory/ingest" && request.method === "POST") return handleAgentMemoryIngest(request, env, session);
  if (path === "agent-memory/remember" && request.method === "POST") return handleAgentMemoryRemember(request, env, session);
  if (path === "agent-memory/memories" && request.method === "GET") return handleAgentMemoryList(request, env, session);
  if (path === "agent-memory/summary" && request.method === "GET") return handleAgentMemorySummary(request, env, session);
  if (path === "agent-memory/delete-session" && request.method === "POST") return handleAgentMemoryDeleteSession(request, env, session);
  if (path === "agent-memory/profile" && request.method === "DELETE") return handleAgentMemoryDeleteProfile(env, session);
  if (path.startsWith("agent-memory/memories/")) {
    const memoryId = decodeURIComponent(path.slice("agent-memory/memories/".length));
    if (!memoryId) return json({ error: "memory_id_required" }, 400);
    if (request.method === "GET") return handleAgentMemoryGet(env, session, memoryId);
    if (request.method === "DELETE") return handleAgentMemoryDelete(env, session, memoryId);
  }
  if (path === "kv" && request.method === "GET") return handleKvGet(url, env, session);
  if (path === "kv" && request.method === "PUT") return handleKvPut(request, env, session);
  if (path === "kv" && request.method === "DELETE") return handleKvDelete(url, env, session);
  if (path === "blob" && request.method === "GET") return handleBlobGet(url, env, session);
  if (path === "blob" && request.method === "PUT") return handleBlobPut(request, env, session);
  if (path === "blob" && request.method === "DELETE") return handleBlobDelete(url, env, session);
  if (path === "services" && request.method === "GET") return handleServices(env);
  if (path === "d1/status" && request.method === "GET") return handleD1Status(env);
  if (path === "vectorize/query" && request.method === "POST") return handleVectorizeQuery(request, env);
  if (path === "queue/send" && request.method === "POST") return handleQueueSend(request, env);
  if (path === "analytics/event" && request.method === "POST") return handleAnalyticsEvent(request, env, session);
  if (path === "firebase/dataconnect" && request.method === "POST") return handleFirebaseDataConnect(request, env, session);
  if (path === "firebase/firestore" && ["GET","PUT","DELETE"].includes(request.method)) return handleFirebaseFirestore(request, url, env, session);
  if (path === "firebase/rtdb" && ["GET","PUT","DELETE"].includes(request.method)) return handleFirebaseRtdb(request, url, env, session);
  if (path === "nvidia/chat/completions" && request.method === "POST") return handleNvidiaProxy(request, env, "chat/completions");
  if (path === "nvidia/images/generations" && request.method === "POST") return handleNvidiaProxy(request, env, "images/generations");
  if (path === "nvidia/audio/transcriptions" && request.method === "POST") return handleNvidiaProxy(request, env, "audio/transcriptions");
  if (path === "nvidia/audio/speech" && request.method === "POST") return handleNvidiaProxy(request, env, "audio/speech");
  if (path === "nvidia/models" && request.method === "GET") return handleNvidiaModels(env);
  if (path === "google/chat/completions" && request.method === "POST") return handleGoogleProxy(request, env, "chat/completions");
  if (path === "google/models" && request.method === "GET") return handleGoogleModels(env);
  if (path.startsWith("google/generate/") && request.method === "POST") return handleGoogleGenerateContent(request, env, path.slice("google/generate/".length));
  if (path === "ai/chat/completions" && request.method === "POST") return handleAiChatAuto(request, env, session);
  if (path === "ai/images/generations" && request.method === "POST") return handleAiImageAuto(request, env);
  if (path === "ai/audio/speech" && request.method === "POST") return handleAiSpeechAuto(request, env);
  if (path === "ai/audio/transcriptions" && request.method === "POST") return handleAiTranscribeAuto(request, env);
  if (path === "ai/omni/generate" && request.method === "POST") return handleAiOmniAuto(request, env);
  if (path === "usage" && request.method === "GET") return handleUsage(env, session);

  return json({ error: "not_found" }, 404);
}

/* ------------------------------------------------------------------ auth */

function extractBearerToken(request) {
  const header = request.headers.get("authorization") || "";
  const match = /^Bearer\s+(.+)$/i.exec(header.trim());
  if (!match) throw new Error("missing bearer token");
  return match[1];
}

const jwksCache = new Map();

async function verifyJwt(token, env) {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("malformed token");

  const header = JSON.parse(base64UrlDecode(parts[0]));
  const claims = JSON.parse(base64UrlDecode(parts[1]));
  const firebaseProject = env.FIREBASE_PROJECT_ID || FIREBASE_PROJECT_ID;
  const firebaseIssuer = `https://securetoken.google.com/${firebaseProject}`;
  const supabaseIssuer = `${env.SUPABASE_URL}/auth/v1`;
  const isFirebase = String(claims.iss || "") === firebaseIssuer;
  const isSupabase = String(claims.iss || "").startsWith(supabaseIssuer);
  if (!isFirebase && !isSupabase) throw new Error("invalid issuer");
  if (isFirebase && claims.aud !== firebaseProject) throw new Error("invalid audience");

  const key = await resolveKey(header.kid, header.alg, env, isFirebase ? "firebase" : "supabase");

  // Supabase may issue ES256 (ECDSA P-256) or RS256; Firebase issues RS256.
  const algorithm =
    header.alg === "ES256"
      ? { name: "ECDSA", hash: "SHA-256" }
      : header.alg === "RS256"
        ? { name: "RSASSA-PKCS1-v1_5" }
        : null;
  if (!algorithm) throw new Error(`unsupported token alg: ${header.alg}`);

  const verified = await crypto.subtle.verify(
    algorithm,
    key,
    base64UrlToBytes(parts[2]),
    new TextEncoder().encode(`${parts[0]}.${parts[1]}`),
  );
  if (!verified) throw new Error("invalid signature");

  const now = Math.floor(Date.now() / 1000);
  if (typeof claims.exp === "number" && claims.exp < now) throw new Error("token expired");
  if (typeof claims.iat === "number" && claims.iat > now + 300) throw new Error("token issued in future");
  if (isFirebase && claims.auth_time && Number(claims.auth_time) > now + 300) throw new Error("invalid auth_time");
  if (!claims.sub) throw new Error("token has no subject");
  return {
    sub: String(claims.sub),
    token,
    email: claims.email || null,
    provider: isFirebase ? "firebase" : "supabase",
    role: claims.role || null,
  };
}

async function resolveKey(kid, alg, env, provider) {
  const cacheKey = provider;
  const now = Date.now();
  const cached = jwksCache.get(cacheKey);
  if (!cached || now > cached.expiresAt) {
    const url =
      provider === "firebase"
        ? "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"
        : `${env.SUPABASE_URL}/auth/v1/.well-known/jwks.json`;
    const response = await fetch(url, {
      headers: provider === "firebase" ? {} : { apikey: env.SUPABASE_ANON_KEY || "" },
    });
    if (!response.ok) throw new Error("jwks fetch failed");
    const body = await response.json();
    jwksCache.set(cacheKey, { keys: body.keys || [], expiresAt: now + 10 * 60 * 1000 });
  }
  const entry = jwksCache.get(cacheKey);
  const jwk = entry.keys.find((k) => k.kid === kid) || (provider === "firebase" ? null : entry.keys[0]);
  if (!jwk) throw new Error("signing key not found");
  const importAlgorithm =
    alg === "ES256"
      ? { name: "ECDSA", namedCurve: "P-256" }
      : { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" };
  return crypto.subtle.importKey("jwk", jwk, importAlgorithm, false, ["verify"]);
}

function base64UrlToBytes(value) {
  const padded = value.replace(/-/g, "+").replace(/_/g, "/");
  const binary = atob(padded + "=".repeat((4 - (padded.length % 4)) % 4));
  return Uint8Array.from(binary, (c) => c.charCodeAt(0));
}

function base64UrlDecode(value) {
  return new TextDecoder().decode(base64UrlToBytes(value));
}

/* ---------------------------------------------------------------- routes */

async function handleMe(env, session) {
  const profiles = await supabase(env, session, "/rest/v1/profiles?on_conflict=id", {
    method: "POST",
    headers: { Prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify({ id: session.sub, updated_at: new Date().toISOString() }),
  });
  const row = Array.isArray(profiles) ? profiles[0] : profiles;
  return json({
    user_id: session.sub,
    email: session.email,
    plan: row?.plan || "free",
    display_name: row?.display_name || null,
    created_at: row?.created_at || null,
    usage: await usageSummary(env, session),
  });
}

async function handleEmbeddings(request, env, session) {
  const body = await readJson(request);
  const text = typeof body?.text === "string" ? body.text.trim() : "";
  if (!text) return json({ error: "text_required" }, 400);
  if (text.length > 8000) return json({ error: "text_too_long" }, 400);

  const quota = await enforceDailyQuota(env, session, "embedding", QUOTA.embedding);
  if (!quota.ok) return json({ error: "quota_exceeded", limit: quota.limit }, 429);

  const embedding = await embed(env, text).catch((error) => {
    log({ event: "embedding_failed", detail: String(error?.message || error) });
    return null;
  });
  if (!embedding) return json({ error: "embedding_failed" }, 502);
  await recordUsage(env, session, "embedding");
  return json({ embedding, model: EMBEDDING_MODEL, dimensions: EMBEDDING_DIMENSIONS });
}

async function handleMemoryUpsert(request, env, session) {
  const body = await readJson(request);
  const key = typeof body?.key === "string" ? body.key.trim() : "";
  if (!key) return json({ error: "key_required" }, 400);
  if (!body?.content_ciphertext || !body?.content_iv) return json({ error: "encrypted_content_required" }, 400);

  const quota = await enforceDailyQuota(env, session, "memory_write", QUOTA.memory_write);
  if (!quota.ok) return json({ error: "quota_exceeded", limit: quota.limit }, 429);

  const now = Date.now();
  const row = {
    user_id: session.sub,
    key,
    category: typeof body.category === "string" ? body.category : "LEARNINGS",
    content_ciphertext: String(body.content_ciphertext),
    content_iv: String(body.content_iv),
    embedding: Array.isArray(body.embedding) ? body.embedding : null,
    hit_count: Number.isFinite(body.hit_count) ? body.hit_count : 1,
    source: typeof body.source === "string" ? body.source : null,
    created_at: now,
    updated_at: now,
  };

  const result = await supabase(env, session, "/rest/v1/memories?on_conflict=user_id,key", {
    method: "POST",
    headers: { Prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify(row),
  });
  await recordUsage(env, session, "memory_write");
  return json({ ok: true, memory: Array.isArray(result) ? result[0] : result });
}

async function handleMemorySearch(request, env, session) {
  const body = await readJson(request);
  const embedding = Array.isArray(body?.embedding) ? body.embedding : null;
  if (!embedding || embedding.length !== EMBEDDING_DIMENSIONS) {
    return json({ error: "embedding_required" }, 400);
  }
  const limit = clamp(Number(body?.limit) || 5, 1, 20);
  const threshold = typeof body?.threshold === "number" ? body.threshold : 0.5;

  const rows = await supabase(env, session, "/rest/v1/rpc/match_user_memories", {
    method: "POST",
    body: JSON.stringify({
      p_query_embedding: embedding,
      p_match_threshold: threshold,
      p_match_count: limit,
    }),
  });
  return json({ memories: Array.isArray(rows) ? rows : [] });
}

async function handleMemoryDelete(request, env, session) {
  const url = new URL(request.url);
  const key = url.searchParams.get("key");
  if (!key) return json({ error: "key_required" }, 400);
  await supabase(env, session, `/rest/v1/memories?key=eq.${encodeURIComponent(key)}`, {
    method: "DELETE",
  });
  return json({ ok: true });
}

async function handleVaultPut(request, env, session) {
  const body = await readJson(request);
  if (!body?.iv || !body?.ciphertext || !body?.checksum) return json({ error: "envelope_required" }, 400);

  const quota = await enforceDailyQuota(env, session, "vault_write", QUOTA.vault_write);
  if (!quota.ok) return json({ error: "quota_exceeded", limit: quota.limit }, 429);

  const row = {
    user_id: session.sub,
    device_id: body.device_id || null,
    payload_version: Number(body.payload_version) || 1,
    iv: String(body.iv),
    ciphertext: String(body.ciphertext),
    checksum: String(body.checksum),
    updated_at: Date.now(),
  };
  await supabase(env, session, "/rest/v1/vault_records", {
    method: "POST",
    headers: { Prefer: "return=minimal" },
    body: JSON.stringify(row),
  });
  await recordUsage(env, session, "vault_write");
  return json({ ok: true, updated_at: row.updated_at });
}

async function handleVaultGet(env, session) {
  const rows = await supabase(
    env,
    session,
    "/rest/v1/vault_records?select=iv,ciphertext,checksum,payload_version,device_id,updated_at&order=updated_at.desc&limit=1",
  );
  const row = Array.isArray(rows) ? rows[0] : null;
  if (!row) return json({ found: false });
  return json({ found: true, envelope: row });
}

async function handleSettingsPut(request, env, session) {
  const body = await readJson(request);
  if (!body?.iv || !body?.ciphertext || !body?.checksum) return json({ error: "envelope_required" }, 400);
  await supabase(env, session, "/rest/v1/settings_snapshots?on_conflict=user_id", {
    method: "POST",
    headers: { Prefer: "resolution=merge-duplicates,return=minimal" },
    body: JSON.stringify({
      user_id: session.sub,
      iv: String(body.iv),
      ciphertext: String(body.ciphertext),
      checksum: String(body.checksum),
      updated_at: Date.now(),
    }),
  });
  return json({ ok: true, updated_at: Date.now() });
}

async function handleSettingsGet(env, session) {
  const rows = await supabase(env, session, "/rest/v1/settings_snapshots?select=iv,ciphertext,checksum,updated_at&limit=1");
  const row = Array.isArray(rows) ? rows[0] : null;
  if (!row) return json({ found: false });
  return json({ found: true, snapshot: row });
}

async function handleDeviceRegister(request, env, session) {
  const body = await readJson(request);
  const platform = typeof body?.platform === "string" ? body.platform : "";
  if (!platform) return json({ error: "platform_required" }, 400);
  const label = typeof body?.label === "string" ? body.label : platform;
  const now = Date.now();
  const rows = await supabase(env, session, "/rest/v1/devices?on_conflict=user_id,platform,label", {
    method: "POST",
    headers: { Prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify({
      user_id: session.sub,
      platform,
      label,
      push_token: typeof body?.push_token === "string" ? body.push_token : null,
      last_seen_at: now,
      created_at: now,
    }),
  });
  return json({ ok: true, device: Array.isArray(rows) ? rows[0] : rows });
}

async function handleUsage(env, session) {
  return json({ usage: await usageSummary(env, session), quota: QUOTA });
}

async function handleRagSearch(request, env, session) {
  const body = await readJson(request);
  const query = typeof body?.query === "string" ? body.query.trim() : "";
  if (!query) return json({ error: "query_required" }, 400);

  const quota = await enforceDailyQuota(env, session, "rag_search", QUOTA.rag_search);
  if (!quota.ok) return json({ error: "quota_exceeded", limit: quota.limit }, 429);

  const result = await autoragRequest(env, "search", body);
  if (!result.ok) return json({ error: "autorag_failed", detail: result.detail }, result.status || 502);
  await recordUsage(env, session, "rag_search");
  return json(result.data);
}

async function handleRagAiSearch(request, env, session) {
  const body = await readJson(request);
  const query = typeof body?.query === "string" ? body.query.trim() : "";
  if (!query) return json({ error: "query_required" }, 400);

  const quota = await enforceDailyQuota(env, session, "rag_ai_search", QUOTA.rag_ai_search);
  if (!quota.ok) return json({ error: "quota_exceeded", limit: quota.limit }, 429);

  const result = await autoragRequest(env, "ai-search", body);
  if (!result.ok) return json({ error: "autorag_failed", detail: result.detail }, result.status || 502);
  await recordUsage(env, session, "rag_ai_search");
  return json(result.data);
}

async function autoragRequest(env, action, body) {
  const accountId = env.CLOUDFLARE_ACCOUNT_ID;
  const token = env.CLOUDFLARE_API_TOKEN;
  const autoragId = env.AUTORAG_ID || env.CLOUDFLARE_AUTORAG_ID;
  if (!accountId || !token) return { ok: false, status: 500, detail: "cloudflare credentials not configured" };
  if (!autoragId) return { ok: false, status: 500, detail: "autorag id not configured" };

  const response = await fetch(
    `https://api.cloudflare.com/client/v4/accounts/${encodeURIComponent(accountId)}/autorag/rags/${encodeURIComponent(autoragId)}/${action}`,
    {
      method: "POST",
      headers: {
        authorization: `Bearer ${token}`,
        "content-type": "application/json",
      },
      body: JSON.stringify(body || {}),
    },
  );

  const text = await response.text();
  let payload = null;
  try {
    payload = text ? JSON.parse(text) : null;
  } catch {
    payload = null;
  }

  if (!response.ok) {
    return {
      ok: false,
      status: response.status,
      detail: payload?.errors?.[0]?.message || payload?.error || `http ${response.status}`,
    };
  }

  // Cloudflare API wraps responses as { success, result, ... }.
  const data = payload && typeof payload === "object" && "result" in payload ? payload.result : payload;
  return { ok: true, data };
}

async function handleAgentMemoryRecall(request, env, session) {
  const body = await readJson(request);
  const query = typeof body?.query === "string" ? body.query.trim() : "";
  if (!query) return json({ error: "query_required" }, 400);

  const quota = await enforceDailyQuota(env, session, "agent_memory_recall", QUOTA.agent_memory_recall);
  if (!quota.ok) return json({ error: "quota_exceeded", limit: quota.limit }, 429);

  const profile = await getAgentMemoryProfile(env, session);
  if (!profile.ok) return json({ error: "agent_memory_not_configured", detail: profile.detail }, 500);

  const options = {};
  if (body?.thinkingLevel) options.thinkingLevel = String(body.thinkingLevel);
  if (body?.responseLength) options.responseLength = String(body.responseLength);
  if (body?.referenceDate) options.referenceDate = String(body.referenceDate);
  const result = await profile.profile.recall(query, options);
  await recordUsage(env, session, "agent_memory_recall");
  return json(result || { count: 0, answer: "", candidates: [] });
}

async function handleAgentMemoryIngest(request, env, session) {
  const body = await readJson(request);
  const messages = Array.isArray(body?.messages) ? body.messages : null;
  if (!messages || messages.length === 0) return json({ error: "messages_required" }, 400);
  if (messages.length > 500) return json({ error: "too_many_messages" }, 400);

  const normalized = [];
  for (const message of messages) {
    const role = typeof message?.role === "string" ? message.role : "";
    const content = typeof message?.content === "string" ? message.content : "";
    if (!content || !["system", "user", "assistant"].includes(role)) {
      return json({ error: "invalid_message" }, 400);
    }
    if (new TextEncoder().encode(content).length > 32768) return json({ error: "message_too_large" }, 400);
    const entry = { role, content };
    if (message?.timestamp) entry.timestamp = new Date(message.timestamp);
    normalized.push(entry);
  }

  const quota = await enforceDailyQuota(env, session, "agent_memory_ingest", QUOTA.agent_memory_ingest);
  if (!quota.ok) return json({ error: "quota_exceeded", limit: quota.limit }, 429);

  const profile = await getAgentMemoryProfile(env, session);
  if (!profile.ok) return json({ error: "agent_memory_not_configured", detail: profile.detail }, 500);

  const options = {};
  if (body?.sessionId !== undefined) options.sessionId = body.sessionId === null ? null : String(body.sessionId);
  await profile.profile.ingest(normalized, options);
  await recordUsage(env, session, "agent_memory_ingest");
  return json({ ok: true, ingested: normalized.length });
}

async function handleAgentMemoryRemember(request, env, session) {
  const body = await readJson(request);
  const content = typeof body?.content === "string" ? body.content.trim() : "";
  if (!content) return json({ error: "content_required" }, 400);

  const quota = await enforceDailyQuota(env, session, "agent_memory_remember", QUOTA.agent_memory_remember);
  if (!quota.ok) return json({ error: "quota_exceeded", limit: quota.limit }, 429);

  const profile = await getAgentMemoryProfile(env, session);
  if (!profile.ok) return json({ error: "agent_memory_not_configured", detail: profile.detail }, 500);

  const memory = { content };
  if (body?.sessionId !== undefined) memory.sessionId = body.sessionId === null ? null : String(body.sessionId);
  const result = await profile.profile.remember(memory);
  await recordUsage(env, session, "agent_memory_remember");
  return json({ ok: true, memory: result });
}

async function handleAgentMemoryList(request, env, session) {
  const profile = await getAgentMemoryProfile(env, session);
  if (!profile.ok) return json({ error: "agent_memory_not_configured", detail: profile.detail }, 500);

  const url = new URL(request.url);
  const options = {};
  const limit = Number(url.searchParams.get("limit"));
  if (Number.isFinite(limit) && limit > 0) options.limit = clamp(limit, 1, 500);
  const cursor = url.searchParams.get("cursor");
  if (cursor) options.cursor = cursor;
  const sessionId = url.searchParams.get("sessionId");
  if (sessionId) options.sessionId = sessionId;
  const type = url.searchParams.get("type");
  if (type) options.type = type;

  const result = await profile.profile.list(options);
  return json(result || { memories: [] });
}

async function handleAgentMemoryGet(env, session, memoryId) {
  const profile = await getAgentMemoryProfile(env, session);
  if (!profile.ok) return json({ error: "agent_memory_not_configured", detail: profile.detail }, 500);
  try {
    const result = await profile.profile.get(memoryId);
    return json({ memory: result });
  } catch (error) {
    return json({ error: "not_found", message: String(error?.message || error) }, 404);
  }
}

async function handleAgentMemoryDelete(env, session, memoryId) {
  const profile = await getAgentMemoryProfile(env, session);
  if (!profile.ok) return json({ error: "agent_memory_not_configured", detail: profile.detail }, 500);
  try {
    const result = await profile.profile.delete(memoryId);
    return json({ ok: true, memory: result });
  } catch (error) {
    return json({ error: "not_found", message: String(error?.message || error) }, 404);
  }
}

async function handleAgentMemoryDeleteSession(request, env, session) {
  const body = await readJson(request);
  const sessionId = typeof body?.sessionId === "string" ? body.sessionId.trim() : "";
  if (!sessionId) return json({ error: "session_id_required" }, 400);
  if (sessionId.length > 64) return json({ error: "session_id_too_long" }, 400);

  const profile = await getAgentMemoryProfile(env, session);
  if (!profile.ok) return json({ error: "agent_memory_not_configured", detail: profile.detail }, 500);

  await profile.profile.deleteSession(sessionId);
  return json({ ok: true, sessionId });
}

async function handleAgentMemorySummary(request, env, session) {
  const profile = await getAgentMemoryProfile(env, session);
  if (!profile.ok) return json({ error: "agent_memory_not_configured", detail: profile.detail }, 500);

  const url = new URL(request.url);
  const options = {};
  const sessionId = url.searchParams.get("sessionId");
  if (sessionId) options.sessionId = sessionId;
  const result = await profile.profile.getSummary(options);
  return json(result || { summary: "" });
}

async function handleAgentMemoryDeleteProfile(env, session) {
  const binding = env.AGENT_MEMORY || env.MEMORY;
  if (!binding || typeof binding.deleteProfile !== "function") {
    return json({ error: "agent_memory_not_configured", detail: "AGENT_MEMORY binding not configured" }, 500);
  }
  const profileName = `${AGENT_MEMORY_PROFILE_PREFIX}${session.sub}`;
  await binding.deleteProfile(profileName);
  return json({ ok: true, deleted: profileName });
}

async function getAgentMemoryProfile(env, session) {
  const binding = env.AGENT_MEMORY || env.MEMORY;
  if (!binding || typeof binding.getProfile !== "function") {
    return { ok: false, detail: "AGENT_MEMORY binding not configured" };
  }
  const profileName = `${AGENT_MEMORY_PROFILE_PREFIX}${session.sub}`;
  try {
    const profile = await binding.getProfile(profileName);
    return { ok: true, profile, profileName };
  } catch (error) {
    return { ok: false, detail: String(error?.message || error) };
  }
}

function scopedKey(session, key) {
  const safe = String(key || "").trim();
  if (!safe) return null;
  return `u/${session.sub}/${safe}`;
}

async function handleKvGet(url, env, session) {
  if (!env.KV || typeof env.KV.get !== "function") return json({ error: "kv_not_configured" }, 500);
  const key = scopedKey(session, url.searchParams.get("key"));
  if (!key) return json({ error: "key_required" }, 400);
  const value = await env.KV.get(key);
  return json({ found: value !== null, key: url.searchParams.get("key"), value });
}

async function handleKvPut(request, env, session) {
  if (!env.KV || typeof env.KV.put !== "function") return json({ error: "kv_not_configured" }, 500);
  const body = await readJson(request);
  const key = scopedKey(session, body?.key);
  const value = typeof body?.value === "string" ? body.value : null;
  if (!key) return json({ error: "key_required" }, 400);
  if (value === null) return json({ error: "value_required" }, 400);
  await env.KV.put(key, value);
  return json({ ok: true });
}

async function handleKvDelete(url, env, session) {
  if (!env.KV || typeof env.KV.delete !== "function") return json({ error: "kv_not_configured" }, 500);
  const key = scopedKey(session, url.searchParams.get("key"));
  if (!key) return json({ error: "key_required" }, 400);
  await env.KV.delete(key);
  return json({ ok: true });
}

async function handleBlobGet(url, env, session) {
  if (!env.BUCKET || typeof env.BUCKET.get !== "function") return json({ error: "r2_not_configured" }, 500);
  const key = scopedKey(session, url.searchParams.get("key"));
  if (!key) return json({ error: "key_required" }, 400);
  const object = await env.BUCKET.get(key);
  if (!object) return json({ found: false });
  const valueBase64 = arrayBufferToBase64(await object.arrayBuffer());
  return json({ found: true, key: url.searchParams.get("key"), valueBase64, contentType: object.httpMetadata?.contentType || null });
}

async function handleBlobPut(request, env, session) {
  if (!env.BUCKET || typeof env.BUCKET.put !== "function") return json({ error: "r2_not_configured" }, 500);
  const body = await readJson(request);
  const key = scopedKey(session, body?.key);
  const valueBase64 = typeof body?.valueBase64 === "string" ? body.valueBase64 : null;
  if (!key) return json({ error: "key_required" }, 400);
  if (valueBase64 === null) return json({ error: "value_base64_required" }, 400);
  const bytes = base64ToUint8Array(valueBase64);
  await env.BUCKET.put(key, bytes, { httpMetadata: body?.contentType ? { contentType: String(body.contentType) } : undefined });
  return json({ ok: true });
}

async function handleBlobDelete(url, env, session) {
  if (!env.BUCKET || typeof env.BUCKET.delete !== "function") return json({ error: "r2_not_configured" }, 500);
  const key = scopedKey(session, url.searchParams.get("key"));
  if (!key) return json({ error: "key_required" }, 400);
  await env.BUCKET.delete(key);
  return json({ ok: true });
}

function arrayBufferToBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary);
}

function base64ToUint8Array(value) {
  const binary = atob(String(value));
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

async function handleServices(env) {
  return json({
    services: {
      workers_ai: Boolean(env.AI && typeof env.AI.run === "function"),
      agent_memory: Boolean((env.AGENT_MEMORY || env.MEMORY) && typeof (env.AGENT_MEMORY || env.MEMORY).getProfile === "function"),
      kv: Boolean(env.KV && typeof env.KV.get === "function"),
      r2: Boolean(env.BUCKET && typeof env.BUCKET.get === "function"),
      d1: Boolean(env.DB && typeof env.DB.prepare === "function"),
      vectorize: Boolean(env.VECTORIZE && typeof env.VECTORIZE.query === "function"),
      queues: Boolean(env.QUEUE && typeof env.QUEUE.send === "function"),
      analytics_engine: Boolean(env.ANALYTICS && typeof env.ANALYTICS.writeDataPoint === "function"),
      firebase_data_connect: Boolean(env.FIREBASE_DATA_CONNECT_URL),
      firebase_firestore: Boolean(env.FIREBASE_PROJECT_ID || FIREBASE_PROJECT_ID),
      firebase_rtdb: Boolean(env.FIREBASE_RTDB_URL),
      nvidia: Boolean(env.NVIDIA_API_KEY),
      google_ai: Boolean(env.GOOGLE_AI_API_KEY || env.GEMINI_API_KEY),
    },
  });
}

async function handleD1Status(env) {
  if (!env.DB || typeof env.DB.prepare !== "function") return json({ error: "d1_not_configured" }, 500);
  return json({ ok: true, service: "d1" });
}

async function handleVectorizeQuery(request, env) {
  if (!env.VECTORIZE || typeof env.VECTORIZE.query !== "function") return json({ error: "vectorize_not_configured" }, 500);
  const body = await readJson(request);
  const vector = Array.isArray(body?.vector) ? body.vector : null;
  if (!vector) return json({ error: "vector_required" }, 400);
  const topK = clamp(Number(body?.topK) || 5, 1, 20);
  const result = await env.VECTORIZE.query(vector, {
    topK,
    returnMetadata: body?.returnMetadata || "none",
    returnValues: Boolean(body?.returnValues),
  });
  return json(result || { matches: [] });
}

async function handleQueueSend(request, env) {
  if (!env.QUEUE || typeof env.QUEUE.send !== "function") return json({ error: "queue_not_configured" }, 500);
  const body = await readJson(request);
  if (!body || body.message === undefined) return json({ error: "message_required" }, 400);
  await env.QUEUE.send(body.message);
  return json({ ok: true });
}

async function handleAnalyticsEvent(request, env, session) {
  if (!env.ANALYTICS || typeof env.ANALYTICS.writeDataPoint !== "function") return json({ error: "analytics_engine_not_configured" }, 500);
  const body = await readJson(request);
  const blobs = Array.isArray(body?.blobs) ? body.blobs.map((v) => String(v)) : [session.sub, String(body?.event || "event")];
  const doubles = Array.isArray(body?.doubles) ? body.doubles.map((v) => Number(v) || 0) : [Date.now()];
  const indexes = Array.isArray(body?.indexes) ? body.indexes.map((v) => String(v)) : [String(body?.index || session.sub)];
  env.ANALYTICS.writeDataPoint({ blobs, doubles, indexes });
  return json({ ok: true });
}

async function handleFirebaseDataConnect(request, env, session) {
  const baseUrl = env.FIREBASE_DATA_CONNECT_URL;
  if (!baseUrl) return json({ error: "firebase_data_connect_not_configured", detail: "Set FIREBASE_DATA_CONNECT_URL" }, 500);

  const body = await readJson(request);
  const operationName = typeof body?.operationName === "string" ? body.operationName : undefined;
  const query = typeof body?.query === "string" ? body.query : undefined;
  const variables = body?.variables && typeof body.variables === "object" ? body.variables : undefined;
  if (!operationName && !query) return json({ error: "operation_required" }, 400);

  const response = await fetch(String(baseUrl), {
    method: "POST",
    headers: {
      "content-type": "application/json",
      authorization: `Bearer ${session.token}`,
      "x-dorai-user-id": session.sub,
    },
    body: JSON.stringify({ operationName, query, variables }),
  });
  const text = await response.text();
  let payload = null;
  try { payload = text ? JSON.parse(text) : null; } catch { payload = { raw: text.slice(0, 500) }; }
  return json({ ok: response.ok, status: response.status, data: payload }, response.ok ? 200 : 502);
}

function firebaseUserPath(session, path) {
  const clean = String(path || "").replace(/^\/+/, "").trim();
  if (!clean) return null;
  const prefix = `users/${session.sub}`;
  if (clean === prefix || clean.startsWith(prefix + "/")) return clean;
  return null;
}

async function handleFirebaseFirestore(request, url, env, session) {
  const projectId = env.FIREBASE_PROJECT_ID || FIREBASE_PROJECT_ID;
  const docPath = firebaseUserPath(session, url.searchParams.get("path"));
  if (!docPath) return json({ error: "invalid_path", detail: "path must start with users/{your_uid}" }, 400);
  const endpoint = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents/${docPath.split("/").map(encodeURIComponent).join("/")}`;
  const method = request.method;
  const init = { method, headers: { authorization: `Bearer ${session.token}` } };
  if (method === "PUT") {
    const body = await readJson(request);
    init.headers["content-type"] = "application/json";
    init.body = JSON.stringify(body || {});
  }
  const response = await fetch(endpoint, init);
  const text = await response.text();
  let payload = null;
  try { payload = text ? JSON.parse(text) : null; } catch { payload = { raw: text.slice(0, 500) }; }
  return json({ ok: response.ok, status: response.status, data: payload }, response.ok ? 200 : 502);
}

async function handleFirebaseRtdb(request, url, env, session) {
  const base = env.FIREBASE_RTDB_URL;
  if (!base) return json({ error: "firebase_rtdb_not_configured", detail: "Set FIREBASE_RTDB_URL" }, 500);
  const path = firebaseUserPath(session, url.searchParams.get("path"));
  if (!path) return json({ error: "invalid_path", detail: "path must start with users/{your_uid}" }, 400);
  const endpoint = `${String(base).replace(/\/+$/, "")}/${path.split("/").map(encodeURIComponent).join("/")}.json?auth=${encodeURIComponent(session.token)}`;
  const method = request.method;
  const init = { method };
  if (method === "PUT") {
    const body = await readJson(request);
    init.headers = { "content-type": "application/json" };
    init.body = JSON.stringify(body ?? {});
  }
  const response = await fetch(endpoint, init);
  const text = await response.text();
  let payload = null;
  try { payload = text ? JSON.parse(text) : null; } catch { payload = { raw: text.slice(0, 500) }; }
  return json({ ok: response.ok, status: response.status, data: payload }, response.ok ? 200 : 502);
}

async function handleNvidiaProxy(request, env, subpath) {
  const apiKey = env.NVIDIA_API_KEY;
  if (!apiKey) return json({ error: "nvidia_not_configured", detail: "Set NVIDIA_API_KEY" }, 500);
  const base = (env.NVIDIA_API_BASE_URL || "https://integrate.api.nvidia.com/v1").replace(/\/+$/, "");
  const upstream = `${base}/${subpath}`;

  const headers = {
    authorization: `Bearer ${apiKey}`,
    "content-type": request.headers.get("content-type") || "application/json",
    accept: request.headers.get("accept") || "application/json",
  };

  const body = await request.arrayBuffer();
  const response = await fetch(upstream, {
    method: "POST",
    headers,
    body: body.byteLength > 0 ? body : undefined,
  });

  const contentType = response.headers.get("content-type") || "";
  if (contentType.includes("application/json") || contentType.includes("text/")) {
    const text = await response.text();
    return new Response(text, {
      status: response.status,
      headers: { "content-type": contentType || "application/json", ...CORS_HEADERS },
    });
  }
  const bytes = await response.arrayBuffer();
  return new Response(bytes, {
    status: response.status,
    headers: { "content-type": contentType || "application/octet-stream", ...CORS_HEADERS },
  });
}

async function handleNvidiaModels(env) {
  const apiKey = env.NVIDIA_API_KEY;
  if (!apiKey) return json({ error: "nvidia_not_configured", detail: "Set NVIDIA_API_KEY" }, 500);
  const base = (env.NVIDIA_API_BASE_URL || "https://integrate.api.nvidia.com/v1").replace(/\/+$/, "");
  const response = await fetch(`${base}/models`, {
    headers: { authorization: `Bearer ${apiKey}` },
  });
  const text = await response.text();
  return new Response(text, {
    status: response.status,
    headers: { "content-type": response.headers.get("content-type") || "application/json", ...CORS_HEADERS },
  });
}

async function handleGoogleProxy(request, env, subpath) {
  const apiKey = env.GOOGLE_AI_API_KEY || env.GEMINI_API_KEY;
  if (!apiKey) return json({ error: "google_not_configured", detail: "Set GOOGLE_AI_API_KEY" }, 500);
  const base = (env.GOOGLE_AI_API_BASE_URL || "https://generativelanguage.googleapis.com/v1beta/openai").replace(/\/+$/, "");
  const upstream = `${base}/${subpath}`;
  const body = await request.arrayBuffer();
  const response = await fetch(upstream, {
    method: "POST",
    headers: {
      authorization: `Bearer ${apiKey}`,
      "content-type": request.headers.get("content-type") || "application/json",
    },
    body: body.byteLength > 0 ? body : undefined,
  });
  const text = await response.text();
  return new Response(text, { status: response.status, headers: { "content-type": response.headers.get("content-type") || "application/json", ...CORS_HEADERS } });
}

async function handleGoogleModels(env) {
  const apiKey = env.GOOGLE_AI_API_KEY || env.GEMINI_API_KEY;
  if (!apiKey) return json({ error: "google_not_configured", detail: "Set GOOGLE_AI_API_KEY" }, 500);
  const base = (env.GOOGLE_AI_API_BASE_URL || "https://generativelanguage.googleapis.com/v1beta/openai").replace(/\/+$/, "");
  const response = await fetch(`${base}/models`, { headers: { authorization: `Bearer ${apiKey}` } });
  const text = await response.text();
  return new Response(text, { status: response.status, headers: { "content-type": response.headers.get("content-type") || "application/json", ...CORS_HEADERS } });
}

/**
 * Generic Google Gemini generateContent proxy.
 * Path segment is the model+method, e.g. "models/gemini-2.5-flash:generateContent".
 * Keeps API key server-side.
 */
async function handleGoogleGenerateContent(request, env, modelPath) {
  const apiKey = env.GOOGLE_AI_API_KEY || env.GEMINI_API_KEY;
  if (!apiKey) return json({ error: "google_not_configured", detail: "Set GOOGLE_AI_API_KEY" }, 500);
  if (!modelPath || !modelPath.startsWith("models/")) return json({ error: "invalid_model_path" }, 400);
  const body = await request.arrayBuffer();
  const upstream = `https://generativelanguage.googleapis.com/v1beta/${modelPath}`;
  const response = await fetch(upstream, {
    method: "POST",
    headers: {
      "content-type": request.headers.get("content-type") || "application/json",
      "x-goog-api-key": apiKey,
    },
    body: body.byteLength > 0 ? body : undefined,
  });
  const text = await response.text();
  return new Response(text, { status: response.status, headers: { "content-type": response.headers.get("content-type") || "application/json", ...CORS_HEADERS } });
}

async function handleAiChatAuto(request, env, session) {
  const body = await readJson(request);
  if (!body || typeof body !== "object") return json({ error: "invalid_body" }, 400);
  const requested = String(body.provider || "").toLowerCase();
  const { provider: _provider, model_nvidia, model_google, ...forwardBody } = body;
  const hasNvidia = Boolean(env.NVIDIA_API_KEY);
  const hasGoogle = Boolean(env.GOOGLE_AI_API_KEY || env.GEMINI_API_KEY);
  if (!hasNvidia && !hasGoogle) return json({ error: "no_ai_provider_configured" }, 500);

  let primary = requested === "google" ? "google" : requested === "nvidia" ? "nvidia" : null;
  if (!primary) {
    // simple demand/fallback split: alternate by user hash
    const n = (session.sub || "").split("").reduce((a, c) => a + c.charCodeAt(0), 0);
    primary = n % 2 === 0 ? "nvidia" : "google";
  }
  const order = primary === "google" ? ["google", "nvidia"] : ["nvidia", "google"];
  const allowFallback = body.fallback !== false && body.fallback !== "false";
  const available = (allowFallback ? order : [primary]).filter((p) => (p === "nvidia" ? hasNvidia : hasGoogle));
  let last = null;
  for (const provider of available) {
    const bodyForProvider = { ...forwardBody };
    const explicit = provider === "nvidia" ? model_nvidia : model_google;
    const currentModel = String(bodyForProvider.model || "").trim();
    if (explicit) bodyForProvider.model = explicit;
    else if (!currentModel || currentModel === "auto" || (provider === "google" && currentModel.includes("/")) || (provider === "nvidia" && currentModel.startsWith("gemini-"))) {
      bodyForProvider.model = provider === "google"
        ? (env.GOOGLE_DEFAULT_MODEL || "gemini-3.5-flash-lite")
        : (env.NVIDIA_DEFAULT_MODEL || "nvidia/nemotron-3.5-lightning-30b-a3b");
    }
    const proxyReq = new Request(request.url, { method: "POST", headers: request.headers, body: JSON.stringify(bodyForProvider) });
    const res = provider === "nvidia" ? await handleNvidiaProxy(proxyReq, env, "chat/completions") : await handleGoogleProxy(proxyReq, env, "chat/completions");
    // Fallback on server/rate/model-unavailable errors; return client errors from primary as-is only when no fallback remains.
    const shouldFallback = res.status >= 500 || res.status === 429 || res.status === 404 || res.status === 410;
    if (!shouldFallback) {
      const text = await res.text();
      return new Response(text, { status: res.status, headers: { "content-type": res.headers.get("content-type") || "application/json", "x-dorai-provider": provider, ...CORS_HEADERS } });
    }
    last = res;
  }
  if (last) {
    const text = await last.text();
    return new Response(text, { status: last.status, headers: { "content-type": last.headers.get("content-type") || "application/json", ...CORS_HEADERS } });
  }
  return json({ error: "no_ai_provider_available" }, 500);
}

function pickProvider(requested, env, allowFallback = true) {
  const hasNvidia = Boolean(env.NVIDIA_API_KEY);
  const hasGoogle = Boolean(env.GOOGLE_AI_API_KEY || env.GEMINI_API_KEY);
  const pref = String(requested || "").toLowerCase();
  const primary = pref === "google" ? "google" : pref === "nvidia" ? "nvidia" : (hasNvidia ? "nvidia" : "google");
  const order = primary === "google" ? ["google", "nvidia"] : ["nvidia", "google"];
  const available = order.filter((p) => (p === "nvidia" ? hasNvidia : hasGoogle));
  return allowFallback ? available : available.filter((p) => p === primary);
}

async function handleAiImageAuto(request, env) {
  const body = await readJson(request);
  if (!body || typeof body !== "object") return json({ error: "invalid_body" }, 400);
  const { provider, prompt, model_nvidia, model_google, ...rest } = body;
  if (!prompt && !rest.prompt) return json({ error: "missing_prompt" }, 400);
  const available = pickProvider(provider, env, body.fallback !== false && body.fallback !== "false");
  if (available.length === 0) return json({ error: "no_ai_provider_configured" }, 500);
  let last = null;
  for (const p of available) {
    let res;
    if (p === "nvidia") {
      const model = model_nvidia || body.model || env.NVIDIA_IMAGE_MODEL || "nvidia/nv-clip";
      const proxyReq = new Request(request.url, { method: "POST", headers: request.headers, body: JSON.stringify({ ...rest, prompt: prompt || rest.prompt, model }) });
      res = await handleNvidiaProxy(proxyReq, env, "images/generations");
    } else {
      const model = model_google || body.model || env.GOOGLE_IMAGE_MODEL || "gemini-3.1-flash-image-preview";
      res = await handleGoogleGenerateContent(new Request(request.url, {
        method: "POST", headers: { "content-type": "application/json" },
        body: JSON.stringify({ contents: [{ parts: [{ text: prompt || rest.prompt }] }], generationConfig: { responseModalities: ["TEXT", "IMAGE"] } }),
      }), env, `models/${model}:generateContent`);
      if (res.status >= 200 && res.status < 300) {
        const raw = await res.json().catch(() => null);
        const parts = raw?.candidates?.[0]?.content?.parts || [];
        const images = parts.filter((x) => x.inlineData?.data).map((x) => ({ b64_json: x.inlineData.data, mime_type: x.inlineData.mimeType || "image/png" }));
        return json({ provider: "google", model, data: images, raw }, 200);
      }
    }
    if (res.status < 500 && res.status !== 429 && res.status !== 404 && res.status !== 410) {
      const text = await res.text();
      return new Response(text, { status: res.status, headers: { "content-type": res.headers.get("content-type") || "application/json", "x-dorai-provider": p, ...CORS_HEADERS } });
    }
    if (res.status >= 200 && res.status < 300) {
      const text = await res.text();
      return new Response(text, { status: res.status, headers: { "content-type": res.headers.get("content-type") || "application/json", "x-dorai-provider": p, ...CORS_HEADERS } });
    }
    last = res;
  }
  if (last) { const text = await last.text(); return new Response(text, { status: last.status, headers: { "content-type": last.headers.get("content-type") || "application/json", ...CORS_HEADERS } }); }
  return json({ error: "no_ai_provider_available" }, 500);
}

async function handleAiSpeechAuto(request, env) {
  const body = await readJson(request);
  if (!body || typeof body !== "object") return json({ error: "invalid_body" }, 400);
  const { provider, input, text, voice, model_nvidia, model_google, ...rest } = body;
  const prompt = input || text;
  if (!prompt) return json({ error: "missing_input" }, 400);
  const available = pickProvider(provider, env, body.fallback !== false && body.fallback !== "false");
  if (available.length === 0) return json({ error: "no_ai_provider_configured" }, 500);
  let last = null;
  for (const p of available) {
    if (p === "nvidia") {
      const model = model_nvidia || body.model || env.NVIDIA_TTS_MODEL || "nvidia/personaplex-7b-v1";
      const proxyReq = new Request(request.url, { method: "POST", headers: request.headers, body: JSON.stringify({ ...rest, input: prompt, voice, model }) });
      const res = await handleNvidiaProxy(proxyReq, env, "audio/speech");
      if (res.status >= 200 && res.status < 300) return new Response(res.body, { status: 200, headers: { "content-type": res.headers.get("content-type") || "application/octet-stream", "x-dorai-provider": "nvidia", ...CORS_HEADERS } });
      if (!(res.status >= 500 || res.status === 429 || res.status === 404 || res.status === 410)) return res;
      last = res;
    } else {
      const model = model_google || body.model || env.GOOGLE_TTS_MODEL || "gemini-3.8-flash-tts";
      const res = await handleGoogleGenerateContent(new Request(request.url, {
        method: "POST", headers: { "content-type": "application/json" },
        body: JSON.stringify({ contents: [{ parts: [{ text: prompt }] }], generationConfig: { responseModalities: ["AUDIO"], speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: voice || "Kore" } } } } }),
      }), env, `models/${model}:generateContent`);
      if (res.status >= 200 && res.status < 300) {
        const raw = await res.json().catch(() => null);
        const part = (raw?.candidates?.[0]?.content?.parts || []).find((x) => x.inlineData?.data);
        if (part?.inlineData?.data) {
          const bytes = Uint8Array.from(atob(part.inlineData.data), (c) => c.charCodeAt(0));
          return new Response(bytes, { status: 200, headers: { "content-type": part.inlineData.mimeType || "audio/wav", "x-dorai-provider": "google", ...CORS_HEADERS } });
        }
        return json({ provider: "google", model, raw }, 200);
      }
      if (!(res.status >= 500 || res.status === 429 || res.status === 404 || res.status === 410)) return res;
      last = res;
    }
  }
  if (last) { const text = await last.text(); return new Response(text, { status: last.status, headers: { "content-type": last.headers.get("content-type") || "application/json", ...CORS_HEADERS } }); }
  return json({ error: "no_ai_provider_available" }, 500);
}

async function handleAiTranscribeAuto(request, env) {
  const body = await readJson(request);
  if (!body || typeof body !== "object") return json({ error: "invalid_body" }, 400);
  const { provider, file, file_name, audioBase64, model_nvidia, model_google, prompt, ...rest } = body;
  const audio = file || audioBase64;
  if (!audio) return json({ error: "missing_audio" }, 400);
  const available = pickProvider(provider, env, body.fallback !== false && body.fallback !== "false");
  if (available.length === 0) return json({ error: "no_ai_provider_configured" }, 500);
  let last = null;
  for (const p of available) {
    if (p === "nvidia") {
      const model = model_nvidia || body.model || env.NVIDIA_ASR_MODEL || "nvidia/parakeet-ctc-1.1b-asr";
      const proxyReq = new Request(request.url, { method: "POST", headers: request.headers, body: JSON.stringify({ ...rest, model, file: audio, file_name: file_name || "audio.wav" }) });
      const res = await handleNvidiaProxy(proxyReq, env, "audio/transcriptions");
      if (res.status >= 200 && res.status < 300) { const text = await res.text(); return new Response(text, { status: 200, headers: { "content-type": res.headers.get("content-type") || "application/json", "x-dorai-provider": "nvidia", ...CORS_HEADERS } }); }
      if (!(res.status >= 500 || res.status === 429 || res.status === 404 || res.status === 410)) return res;
      last = res;
    } else {
      const model = model_google || body.model || env.GOOGLE_AUDIO_MODEL || "gemini-3.5-flash-lite";
      const res = await handleGoogleGenerateContent(new Request(request.url, {
        method: "POST", headers: { "content-type": "application/json" },
        body: JSON.stringify({ contents: [{ parts: [{ text: prompt || "Transcribe this audio accurately." }, { inlineData: { mimeType: "audio/wav", data: audio } }] }] }),
      }), env, `models/${model}:generateContent`);
      if (res.status >= 200 && res.status < 300) {
        const raw = await res.json().catch(() => null);
        const textOut = (raw?.candidates?.[0]?.content?.parts || []).map((x) => x.text || "").join("").trim();
        return json({ provider: "google", model, text: textOut, raw }, 200);
      }
      if (!(res.status >= 500 || res.status === 429 || res.status === 404 || res.status === 410)) return res;
      last = res;
    }
  }
  if (last) { const text = await last.text(); return new Response(text, { status: last.status, headers: { "content-type": last.headers.get("content-type") || "application/json", ...CORS_HEADERS } }); }
  return json({ error: "no_ai_provider_available" }, 500);
}

async function handleAiOmniAuto(request, env) {
  const body = await readJson(request);
  if (!body || typeof body !== "object") return json({ error: "invalid_body" }, 400);
  // Omni/video generation is Google-first (Gemini Omni). NVIDIA fallback not available.
  const apiKey = env.GOOGLE_AI_API_KEY || env.GEMINI_API_KEY;
  if (!apiKey) return json({ error: "google_not_configured", detail: "Set GOOGLE_AI_API_KEY for Omni/video generation" }, 500);
  const model = body.model || env.GOOGLE_OMNI_MODEL || "gemini-omni-1.2-flash";
  // Pass-through to Gemini generateContent (or Interactions API style body) as provided by caller.
  const path = body.interactions ? "interactions" : `models/${model}:generateContent`;
  const upstream = body.interactions ? `https://generativelanguage.googleapis.com/v1beta/interactions` : `https://generativelanguage.googleapis.com/v1beta/${path}`;
  const response = await fetch(upstream, {
    method: "POST",
    headers: { "content-type": "application/json", "x-goog-api-key": apiKey },
    body: JSON.stringify(body.request || body),
  });
  const text = await response.text();
  return new Response(text, { status: response.status, headers: { "content-type": response.headers.get("content-type") || "application/json", "x-dorai-provider": "google", ...CORS_HEADERS } });
}

/* --------------------------------------------------------------- helpers */

async function embed(env, text) {
  const detail = {};

  // Workers AI binding. The response is { data, shape, pooling, usage } where
  // `data` is a flat vector for embedding models.
  const pickVector = (result) => {
    if (!result) return null;
    const data = result.data;
    if (Array.isArray(data)) {
      if (typeof data[0] === "number") return data;
      if (Array.isArray(data[0])) return data[0];
      if (data[0] && Array.isArray(data[0].embedding)) return data[0].embedding;
    }
    if (Array.isArray(result.embedding)) return result.embedding;
    return null;
  };

  if (env.AI && typeof env.AI.run === "function") {
    try {
      const result = await env.AI.run(EMBEDDING_MODEL, { text: [text] });
      const vector = pickVector(result);
      if (Array.isArray(vector)) return vector;
      detail.ai = "response had no embedding vector";
    } catch (error) {
      detail.ai = String(error?.message || error).slice(0, 160);
    }
  } else {
    detail.ai = "ai binding missing";
  }

  // Fallback: REST call with a scoped API token.
  if (env.CLOUDFLARE_ACCOUNT_ID && env.CLOUDFLARE_API_TOKEN) {
    const response = await fetch(
      `https://api.cloudflare.com/client/v4/accounts/${env.CLOUDFLARE_ACCOUNT_ID}/ai/run/${encodeURIComponent(EMBEDDING_MODEL)}`,
      {
        method: "POST",
        headers: {
          authorization: `Bearer ${env.CLOUDFLARE_API_TOKEN}`,
          "content-type": "application/json",
        },
        body: JSON.stringify({ text: [text] }),
      },
    );
    if (response.ok) {
      const body = await response.json();
      const vector = pickVector(body?.result);
      if (Array.isArray(vector)) return vector;
      detail.rest = "response had no embedding vector";
    } else {
      detail.rest = `http ${response.status}`;
    }
  } else {
    detail.rest = "no api token configured";
  }

  throw new Error(`embedding failed: ${JSON.stringify(detail)}`);
}

/** Calls PostgREST with the caller's own token so RLS applies. */
async function supabase(env, session, path, options = {}) {
  const response = await fetch(`${env.SUPABASE_URL}${path}`, {
    ...options,
    headers: {
      apikey: env.SUPABASE_ANON_KEY || "",
      authorization: `Bearer ${session.token}`,
      "content-type": "application/json",
      ...(options.headers || {}),
    },
  });
  const text = await response.text();
  if (!response.ok) {
    throw new Error(`supabase ${path} failed [${response.status}]: ${text.slice(0, 200)}`);
  }
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}

async function enforceDailyQuota(env, session, kind, limit) {
  const summary = await usageSummary(env, session);
  const used = summary[kind] || 0;
  return { ok: used < limit, limit, used };
}

async function usageSummary(env, session) {
  const since = new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString();
  const rows = await supabase(
    env,
    session,
    `/rest/v1/usage_events?select=kind,units&created_at=gte.${since}`,
  );
  const summary = {
    embedding: 0,
    memory_write: 0,
    vault_write: 0,
    rag_search: 0,
    rag_ai_search: 0,
    agent_memory_recall: 0,
    agent_memory_ingest: 0,
    agent_memory_remember: 0,
  };
  for (const row of Array.isArray(rows) ? rows : []) {
    summary[row.kind] = (summary[row.kind] || 0) + (row.units || 0);
  }
  return summary;
}

async function recordUsage(env, session, kind, units = 1) {
  try {
    await supabase(env, session, "/rest/v1/usage_events", {
      method: "POST",
      headers: { Prefer: "return=minimal" },
      body: JSON.stringify({ user_id: session.sub, kind, units }),
    });
  } catch {
    /* usage accounting must never break a request */
  }
}

async function readJson(request) {
  try {
    return await request.json();
  } catch {
    return null;
  }
}

function clamp(value, min, max) {
  return Math.min(Math.max(value, min), max);
}

function json(payload, status) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { "content-type": "application/json", ...CORS_HEADERS },
  });
}

async function ensureFirebaseAuthenticatedRole(session, env) {
  if (session.provider !== "firebase" || session.role === "authenticated") return;
  const raw = env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!raw) return;
  try {
    const sa = JSON.parse(raw);
    const accessToken = await getGoogleAccessToken(sa);
    const body = JSON.stringify({ localId: session.sub, customAttributes: JSON.stringify({ role: "authenticated" }) });
    await fetch(`https://identitytoolkit.googleapis.com/v1/projects/${sa.project_id}/accounts:update`, {
      method: "POST",
      headers: { authorization: `Bearer ${accessToken}`, "content-type": "application/json" },
      body,
    });
  } catch {
    // Provisioning is best-effort; request should still proceed.
  }
}

let googleAccessTokenCache = { token: null, expiresAt: 0 };

async function getGoogleAccessToken(sa) {
  const now = Math.floor(Date.now() / 1000);
  if (googleAccessTokenCache.token && now < googleAccessTokenCache.expiresAt - 60) return googleAccessTokenCache.token;
  const header = base64UrlEncodeBytes(new TextEncoder().encode(JSON.stringify({ alg: "RS256", typ: "JWT" })));
  const payload = base64UrlEncodeBytes(new TextEncoder().encode(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/identitytoolkit https://www.googleapis.com/auth/cloud-platform",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  })));
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${header}.${payload}`));
  const jwt = `${header}.${payload}.${base64UrlEncodeBytes(new Uint8Array(sig))}`;
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${jwt}`,
  });
  if (!res.ok) throw new Error("google token failed");
  const data = await res.json();
  googleAccessTokenCache = { token: data.access_token, expiresAt: now + Number(data.expires_in || 3600) };
  return data.access_token;
}

function base64UrlEncodeBytes(bytes) {
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function pemToArrayBuffer(pem) {
  const b64 = String(pem).replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes.buffer;
}

function log(entry) {
  console.log(JSON.stringify({ app: "dorai-cloud-api", ...entry }));
}
