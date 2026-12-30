import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index.js";
import {
  callWorker,
  installWorkerFetchMock,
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

async function postDataConnect(body, { token, env }) {
  return callWorker(worker, "/v1/firebase/dataconnect", {
    method: "POST",
    token,
    env,
    body,
  });
}

describe("Firebase Data Connect proxy", () => {
  const endpoint = "https://dataconnect.test/graphql";

  it("returns firebase_data_connect_not_configured when the URL is missing", async () => {
    await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken();
    const response = await postDataConnect({ operationName: "Ping" }, { token, env: makeEnv() });
    expect(response.status).toBe(500);
    expect((await response.json()).error).toBe("firebase_data_connect_not_configured");
  });

  it("requires an operationName or query", async () => {
    await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken();
    const env = makeEnv({ FIREBASE_DATA_CONNECT_URL: endpoint });
    for (const body of [{}, { variables: { id: 1 } }, { operationName: "", query: "" }]) {
      const response = await postDataConnect(body, { token, env });
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "operation_required" });
    }
  });

  it("forwards the operation with the caller token and user header", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === endpoint) {
        return jsonResponse({ data: { thing: { id: "1" } } });
      }
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "dc-user" });
    const env = makeEnv({ FIREBASE_DATA_CONNECT_URL: endpoint });
    const response = await postDataConnect(
      {
        operationName: "GetThing",
        query: "query GetThing { thing { id } }",
        variables: { id: "1" },
        user_id: "victim",
      },
      { token, env },
    );
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      ok: true,
      status: 200,
      data: { data: { thing: { id: "1" } } },
    });

    const upstream = mock.calls.find((call) => call.url === endpoint);
    expect(upstream.method).toBe("POST");
    expect(upstream.headers.get("authorization")).toBe(`Bearer ${token}`);
    expect(upstream.headers.get("x-dorai-user-id")).toBe("dc-user");
    expect(upstream.headers.get("content-type")).toBe("application/json");
    expect(upstream.json()).toEqual({
      operationName: "GetThing",
      query: "query GetThing { thing { id } }",
      variables: { id: "1" },
    });
  });

  it("maps upstream failures to 502 with the parsed payload", async () => {
    await installWorkerFetchMock((call) => {
      if (call.url === endpoint) {
        return jsonResponse({ errors: [{ message: "denied" }] }, { status: 403 });
      }
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await postDataConnect(
      { operationName: "GetThing" },
      { token, env: makeEnv({ FIREBASE_DATA_CONNECT_URL: endpoint }) },
    );
    expect(response.status).toBe(502);
    expect(await response.json()).toEqual({
      ok: false,
      status: 403,
      data: { errors: [{ message: "denied" }] },
    });
  });

  it("wraps non-JSON upstream bodies as truncated raw text", async () => {
    await installWorkerFetchMock((call) => {
      if (call.url === endpoint) {
        return textResponse("x".repeat(700), { status: 500 });
      }
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await postDataConnect(
      { query: "query { x }" },
      { token, env: makeEnv({ FIREBASE_DATA_CONNECT_URL: endpoint }) },
    );
    expect(response.status).toBe(502);
    const payload = await response.json();
    expect(payload.ok).toBe(false);
    expect(payload.status).toBe(500);
    expect(payload.data.raw).toHaveLength(500);
  });
});

describe("Firebase Firestore proxy", () => {
  const project = "dorai-ai-app";

  it("rejects paths outside the caller's user prefix", async () => {
    const mock = await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken({ sub: "fs-user" });
    const env = makeEnv();
    const invalidPaths = [
      undefined,
      "",
      "users/other-user/doc",
      "users/fs-user2/doc",
      "users/fs-user/../victim/doc",
      "users/fs-user/%2e%2e/victim/doc",
      "users/fs-user/./doc",
      "users/fs-user//doc",
      "users/fs-user/doc\\..\\victim",
      "users/fs-user/bad\u0000/doc",
      "users/fs-user/%/doc",
      "users/fs-user/..%2Fvictim/doc",
      "users/fs-user/..%5Cvictim",
      "users/fs-user/.%2e/victim",
      "users/fs-user/%2e./victim",
      "users/fs-user/bad%00/doc",
      "collections/fs-user/doc",
    ];
    for (const path of invalidPaths) {
      const query = path === undefined ? "" : `?path=${encodeURIComponent(path)}`;
      const response = await callWorker(worker, `/v1/firebase/firestore${query}`, {
        token,
        env,
      });
      expect(response.status, `path=${path}`).toBe(400);
      expect(await response.json()).toEqual({
        error: "invalid_path",
        detail: "path must start with users/{your_uid}",
      });
    }
    expect(
      mock.calls.some((call) => call.url.startsWith("https://firestore.googleapis.com")),
    ).toBe(false);
  });

  it("forwards GET/PUT/DELETE to the user-scoped Firestore document endpoint", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url.startsWith("https://firestore.googleapis.com/")) {
        return jsonResponse({ name: "document" }, { status: call.method === "DELETE" ? 200 : 200 });
      }
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "fs-user" });
    const env = makeEnv();
    const expectedUrl = `https://firestore.googleapis.com/v1/projects/${project}/databases/(default)/documents/users/fs-user/notes/1`;

    let response = await callWorker(
      worker,
      "/v1/firebase/firestore?path=users%2Ffs-user%2Fnotes%2F1",
      { token, env },
    );
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      ok: true,
      status: 200,
      data: { name: "document" },
    });
    let upstream = mock.calls.find((call) => call.url === expectedUrl);
    expect(upstream.method).toBe("GET");
    expect(upstream.headers.get("authorization")).toBe(`Bearer ${token}`);

    response = await callWorker(worker, "/v1/firebase/firestore?path=users%2Ffs-user%2Fnotes%2F1", {
      method: "PUT",
      token,
      env,
      body: { fields: { title: { stringValue: "hello" } } },
    });
    expect(response.status).toBe(200);
    upstream = mock.calls.filter((call) => call.url === expectedUrl).at(-1);
    expect(upstream.method).toBe("PUT");
    expect(upstream.headers.get("content-type")).toBe("application/json");
    expect(upstream.json()).toEqual({ fields: { title: { stringValue: "hello" } } });

    response = await callWorker(worker, "/v1/firebase/firestore?path=users%2Ffs-user%2Fnotes%2F1", {
      method: "DELETE",
      token,
      env,
    });
    expect(response.status).toBe(200);
    upstream = mock.calls.filter((call) => call.url === expectedUrl).at(-1);
    expect(upstream.method).toBe("DELETE");
  });

  it("allows the exact user root path", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url.startsWith("https://firestore.googleapis.com/")) return jsonResponse({ name: "root" });
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "fs-root" });
    const response = await callWorker(worker, "/v1/firebase/firestore?path=users%2Ffs-root", {
      token,
      env: makeEnv(),
    });
    expect(response.status).toBe(200);
    expect(
      mock.calls.some((call) =>
        call.url.endsWith(`/projects/${project}/databases/(default)/documents/users/fs-root`),
      ),
    ).toBe(true);
  });

  it("strips a leading slash from paths in the caller's namespace", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url.startsWith("https://firestore.googleapis.com/")) return jsonResponse({ name: "doc" });
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "fs-slash" });
    const response = await callWorker(
      worker,
      `/v1/firebase/firestore?path=${encodeURIComponent("/users/fs-slash/notes/1")}`,
      { token, env: makeEnv() },
    );
    expect(response.status).toBe(200);
    expect(
      mock.calls.some((call) => call.url.endsWith("/documents/users/fs-slash/notes/1")),
    ).toBe(true);
  });

  it("maps upstream Firestore failures to 502", async () => {
    await installWorkerFetchMock((call) => {
      if (call.url.startsWith("https://firestore.googleapis.com/")) {
        return jsonResponse({ error: { message: "NOT_FOUND" } }, { status: 404 });
      }
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "fs-user" });
    const response = await callWorker(worker, "/v1/firebase/firestore?path=users%2Ffs-user%2Fdoc", {
      token,
      env: makeEnv(),
    });
    expect(response.status).toBe(502);
    expect(await response.json()).toEqual({
      ok: false,
      status: 404,
      data: { error: { message: "NOT_FOUND" } },
    });
  });
});

describe("Firebase RTDB proxy", () => {
  const baseUrl = "https://rtdb.test/";

  it("returns firebase_rtdb_not_configured when the URL is missing", async () => {
    await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/firebase/rtdb?path=users%2Frt-user%2Fdoc", {
      token,
      env: makeEnv(),
    });
    expect(response.status).toBe(500);
    expect((await response.json()).error).toBe("firebase_rtdb_not_configured");
  });

  it("rejects paths outside the caller's user prefix", async () => {
    const mock = await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken({ sub: "rt-user" });
    const env = makeEnv({ FIREBASE_RTDB_URL: baseUrl });
    for (const path of [
      undefined,
      "users/other/doc",
      "users/rt-user/../victim",
      "users/rt-user/%2e%2e/victim",
      "users/rt-user/./doc",
      "users/rt-user2/doc",
      "users/rt-user/%/doc",
      "users/rt-user/..%2fvictim",
      "users/rt-user/%00/doc",
    ]) {
      const query = path === undefined ? "" : `?path=${encodeURIComponent(path)}`;
      const response = await callWorker(worker, `/v1/firebase/rtdb${query}`, { token, env });
      expect(response.status).toBe(400);
      expect((await response.json()).error).toBe("invalid_path");
    }
    expect(mock.calls.some((call) => call.url.startsWith("https://rtdb.test"))).toBe(false);
  });

  it("forwards GET/PUT/DELETE with the caller token in the auth query parameter", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url.startsWith("https://rtdb.test/")) {
        return jsonResponse({ value: call.method });
      }
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "rt-user" });
    const env = makeEnv({ FIREBASE_RTDB_URL: baseUrl });
    const expectedUrl = `https://rtdb.test/users/rt-user/notes/1.json?auth=${encodeURIComponent(token)}`;

    let response = await callWorker(worker, "/v1/firebase/rtdb?path=users%2Frt-user%2Fnotes%2F1", {
      token,
      env,
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true, status: 200, data: { value: "GET" } });
    let upstream = mock.calls.find((call) => call.url === expectedUrl);
    expect(upstream.method).toBe("GET");

    response = await callWorker(worker, "/v1/firebase/rtdb?path=users%2Frt-user%2Fnotes%2F1", {
      method: "PUT",
      token,
      env,
      body: { title: "hello" },
    });
    expect(response.status).toBe(200);
    upstream = mock.calls.filter((call) => call.url === expectedUrl).at(-1);
    expect(upstream.method).toBe("PUT");
    expect(upstream.headers.get("content-type")).toBe("application/json");
    expect(upstream.json()).toEqual({ title: "hello" });

    response = await callWorker(worker, "/v1/firebase/rtdb?path=users%2Frt-user%2Fnotes%2F1", {
      method: "DELETE",
      token,
      env,
    });
    expect(response.status).toBe(200);
    upstream = mock.calls.filter((call) => call.url === expectedUrl).at(-1);
    expect(upstream.method).toBe("DELETE");
  });

  it("maps upstream RTDB failures to 502", async () => {
    await installWorkerFetchMock((call) => {
      if (call.url.startsWith("https://rtdb.test/")) {
        return jsonResponse({ error: "Permission denied" }, { status: 401 });
      }
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "rt-user" });
    const response = await callWorker(worker, "/v1/firebase/rtdb?path=users%2Frt-user%2Fdoc", {
      token,
      env: makeEnv({ FIREBASE_RTDB_URL: baseUrl }),
    });
    expect(response.status).toBe(502);
    expect(await response.json()).toEqual({
      ok: false,
      status: 401,
      data: { error: "Permission denied" },
    });
  });
});
