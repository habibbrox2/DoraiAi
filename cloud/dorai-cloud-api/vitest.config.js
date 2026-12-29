import { defineConfig } from "vitest/config";
import { cloudflareTest } from "@cloudflare/vitest-plugin";

export default defineConfig({
  plugins: [
    cloudflareTest({
      wrangler: { configPath: "./wrangler.toml" },
      remoteBindings: false,
    }),
  ],
  test: {
    include: ["tests/**/*.test.js"],
    // RSA/ECDSA key generation in helpers can be slow on busy CI runners.
    testTimeout: 15_000,
    hookTimeout: 15_000,
  },
});
