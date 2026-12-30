import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker from "../src/index.js";
import {
  callWorker,
  installFetchMock,
  jsonResponse,
  makeFirebaseToken,
} from "./helpers.js";

// This test relies on a cold module-level JWKS cache (`jwksCache` in
// src/index.js lives for the isolate lifetime). The Workers Vitest pool runs
// each test file in its own isolate, so keep cache-failure tests in a dedicated
// file and do not disable file isolation.

beforeEach(() => {
  vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("JWKS retrieval failure", () => {
  it("returns 401 when the signing keys cannot be fetched", async () => {
    const mock = installFetchMock(async () => {
      return jsonResponse({ error: "unavailable" }, { status: 503 });
    });
    const token = await makeFirebaseToken();
    const response = await callWorker(worker, "/v1/usage", { token });
    expect(response.status).toBe(401);
    expect((await response.json()).message).toBe("jwks fetch failed");
    expect(mock.calls.length).toBeGreaterThan(0);
  });
});
