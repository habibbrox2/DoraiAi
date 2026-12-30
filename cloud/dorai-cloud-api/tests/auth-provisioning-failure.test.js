import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index.js";
import {
  callWorker,
  installWorkerFetchMock,
  isUsageQuery,
  jsonResponse,
  makeEnv,
  makeFirebaseToken,
  makeServiceAccountJson,
} from "./helpers.js";

// Kept in a dedicated test file because the Worker module caches Google OAuth
// access tokens (`googleAccessTokenCache`) for the lifetime of the isolate.
// Vitest's Workers pool runs each test file in its own isolate, so the cache
// starts cold here.

beforeEach(() => {
  vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("Firebase role provisioning failures", () => {
  it("still serves the request when the OAuth token exchange fails", async () => {
    const serviceAccountJson = await makeServiceAccountJson();
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === "https://oauth2.googleapis.com/token") {
        return jsonResponse({ error: "invalid_grant" }, { status: 400 });
      }
      if (isUsageQuery(call)) return jsonResponse([]);
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "firebase-role-oauth-fail", role: "user" });
    const response = await callWorker(worker, "/v1/usage", {
      token,
      env: makeEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: serviceAccountJson }),
    });
    expect(response.status).toBe(200);
    expect(mock.calls.some((call) => call.url === "https://oauth2.googleapis.com/token")).toBe(true);
    expect(
      mock.calls.some((call) => call.url.includes("identitytoolkit.googleapis.com")),
    ).toBe(false);
    expect(mock.calls.some((call) => isUsageQuery(call))).toBe(true);
  });

  it("skips provisioning when the token already carries the authenticated role", async () => {
    const serviceAccountJson = await makeServiceAccountJson();
    const mock = await installWorkerFetchMock((call) => {
      if (isUsageQuery(call)) return jsonResponse([]);
      return undefined;
    });
    const token = await makeFirebaseToken({ sub: "firebase-role-ok", role: "authenticated" });
    const response = await callWorker(worker, "/v1/usage", {
      token,
      env: makeEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: serviceAccountJson }),
    });
    expect(response.status).toBe(200);
    expect(
      mock.calls.some(
        (call) =>
          call.url === "https://oauth2.googleapis.com/token" ||
          call.url.includes("identitytoolkit.googleapis.com"),
      ),
    ).toBe(false);
  });
});
