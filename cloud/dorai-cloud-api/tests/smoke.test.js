import { describe, expect, it } from "vitest";
import { SELF } from "cloudflare:test";
import worker from "../src/index.js";

describe("smoke", () => {
  it("serves /v1/health through the worker entrypoint", async () => {
    const response = await SELF.fetch("https://example.com/v1/health");
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      ok: true,
      service: "dorai-cloud-api",
      version: "v1",
    });
  });

  it("serves /v1/health when invoked directly", async () => {
    const response = await worker.fetch(new Request("https://example.com/v1/health"), {});
    expect(response.status).toBe(200);
  });
});
