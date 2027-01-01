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

const NVIDIA_BASE = "https://nvidia.test/v1";
const GOOGLE_OPENAI_BASE = "https://google.test/v1beta/openai";
const GOOGLE_NATIVE_BASE = "https://generativelanguage.googleapis.com/v1beta";

function aiEnv(overrides = {}) {
  return makeEnv({
    NVIDIA_API_KEY: "nv-secret",
    NVIDIA_API_BASE_URL: NVIDIA_BASE,
    GOOGLE_AI_API_KEY: "google-secret",
    GOOGLE_AI_API_BASE_URL: GOOGLE_OPENAI_BASE,
    ...overrides,
  });
}

async function postAi(path, body, env, token) {
  return callWorker(worker, path, {
    method: "POST",
    token: token || (await makeFirebaseToken()),
    body,
    env,
  });
}

describe("POST /v1/ai/chat/completions", () => {
  it("rejects invalid bodies and missing providers", async () => {
    await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken();
    for (const raw of ["{bad", "null"]) {
      const response = await callWorker(worker, "/v1/ai/chat/completions", {
        method: "POST",
        token,
        env: aiEnv(),
        body: raw,
      });
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "invalid_body" });
    }

    const response = await postAi("/v1/ai/chat/completions", { messages: [] }, makeEnv(), token);
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "no_ai_provider_configured" });
  });

  it("routes an explicit Google provider to the default model and strips routing fields", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${GOOGLE_OPENAI_BASE}/chat/completions`) {
        return jsonResponse({ choices: [] });
      }
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await postAi(
      "/v1/ai/chat/completions",
      {
        provider: "google",
        model: "auto",
        model_nvidia: "nv-alt",
        messages: [{ role: "user", content: "hi" }],
        fallback: false,
      },
      aiEnv({ GOOGLE_DEFAULT_MODEL: "google-default" }),
      token,
    );
    expect(response.status).toBe(200);
    expect(response.headers.get("x-dorai-provider")).toBe("google");
    expect(await response.json()).toEqual({ choices: [] });

    const upstream = mock.calls.find((call) => call.url === `${GOOGLE_OPENAI_BASE}/chat/completions`);
    expect(upstream.headers.get("authorization")).toBe("Bearer google-secret");
    expect(upstream.headers.get("authorization")).not.toContain(token);
    expect(upstream.json()).toEqual({
      model: "google-default",
      messages: [{ role: "user", content: "hi" }],
    });
  });

  it("routes an explicit NVIDIA provider and rewrites incompatible model names", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/chat/completions`) return jsonResponse({ choices: [] });
      return undefined;
    });
    const env = aiEnv({ NVIDIA_DEFAULT_MODEL: "nvidia-default" });
    const token = await makeFirebaseToken();

    await postAi(
      "/v1/ai/chat/completions",
      { provider: "nvidia", model: "gemini-2.5-flash", model_google: "ignored", messages: [] },
      env,
      token,
    );
    await postAi(
      "/v1/ai/chat/completions",
      { provider: "nvidia", model: "nvidia/custom-model", messages: [] },
      env,
      token,
    );
    await postAi(
      "/v1/ai/chat/completions",
      { provider: "nvidia", model: "x", model_nvidia: "nvidia-explicit", messages: [] },
      env,
      token,
    );

    const calls = mock.calls.filter((call) => call.url === `${NVIDIA_BASE}/chat/completions`);
    expect(calls[0].json()).toEqual({ model: "nvidia-default", messages: [] });
    expect(calls[1].json()).toEqual({ model: "nvidia/custom-model", messages: [] });
    expect(calls[2].json()).toEqual({ model: "nvidia-explicit", messages: [] });
    expect(calls[0].headers.get("authorization")).toBe("Bearer nv-secret");
  });

  it("uses the default provider base URLs when no override is configured", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === "https://integrate.api.nvidia.com/v1/chat/completions") {
        return jsonResponse({ choices: [] });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/chat/completions",
      { provider: "nvidia", messages: [] },
      makeEnv({ NVIDIA_API_KEY: "nv-key" }),
    );
    expect(response.status).toBe(200);
    expect(mock.calls.some((call) => call.url === "https://integrate.api.nvidia.com/v1/chat/completions")).toBe(true);
  });

  it("splits automatic traffic by the user id hash", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${GOOGLE_OPENAI_BASE}/chat/completions`) return jsonResponse({ from: "google" });
      if (call.url === `${NVIDIA_BASE}/chat/completions`) return jsonResponse({ from: "nvidia" });
      return undefined;
    });
    const env = aiEnv();
    const tokenOdd = await makeFirebaseToken({ sub: "a" }); // charCode 97 -> odd -> google
    const tokenEven = await makeFirebaseToken({ sub: "b" }); // charCode 98 -> even -> nvidia

    let response = await postAi("/v1/ai/chat/completions", { messages: [] }, env, tokenOdd);
    expect(response.headers.get("x-dorai-provider")).toBe("google");
    expect(await response.json()).toEqual({ from: "google" });

    response = await postAi("/v1/ai/chat/completions", { messages: [] }, env, tokenEven);
    expect(response.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(await response.json()).toEqual({ from: "nvidia" });

    expect(mock.calls).toHaveLength(2);
  });

  it("falls back to the secondary provider on 5xx and 429 responses", async () => {
    let mock = await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/chat/completions`) {
        return jsonResponse({ error: "nvidia down" }, { status: 503 });
      }
      if (call.url === `${GOOGLE_OPENAI_BASE}/chat/completions`) {
        return jsonResponse({ from: "google" });
      }
      return undefined;
    });
    let response = await postAi(
      "/v1/ai/chat/completions",
      { provider: "nvidia", messages: [] },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    expect(response.headers.get("x-dorai-provider")).toBe("google");
    expect(await response.json()).toEqual({ from: "google" });
    expect(mock.calls.map((call) => call.url)).toEqual([
      `${NVIDIA_BASE}/chat/completions`,
      `${GOOGLE_OPENAI_BASE}/chat/completions`,
    ]);

    vi.unstubAllGlobals();
    mock = await installWorkerFetchMock((call) => {
      if (call.url === `${GOOGLE_OPENAI_BASE}/chat/completions`) {
        return jsonResponse({ error: "rate limited" }, { status: 429 });
      }
      if (call.url === `${NVIDIA_BASE}/chat/completions`) {
        return jsonResponse({ from: "nvidia" });
      }
      return undefined;
    });
    response = await postAi("/v1/ai/chat/completions", { provider: "google", messages: [] }, aiEnv());
    expect(response.status).toBe(200);
    expect(response.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(await response.json()).toEqual({ from: "nvidia" });
  });

  it("does not fall back on client errors", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/chat/completions`) {
        return jsonResponse({ error: "bad request" }, { status: 400 });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/chat/completions",
      { provider: "nvidia", messages: [] },
      aiEnv(),
    );
    expect(response.status).toBe(400);
    expect(response.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(await response.json()).toEqual({ error: "bad request" });
    expect(mock.calls).toHaveLength(1);
  });

  it("supports disabling fallback", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/chat/completions`) {
        return jsonResponse({ error: "down" }, { status: 503 });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/chat/completions",
      { provider: "nvidia", messages: [], fallback: false },
      aiEnv(),
    );
    expect(response.status).toBe(503);
    expect(response.headers.get("x-dorai-provider")).toBeNull();
    expect(await response.json()).toEqual({ error: "down" });
    expect(mock.calls.map((call) => call.url)).toEqual([`${NVIDIA_BASE}/chat/completions`]);
  });

  it("returns the last provider error when all fallbacks fail", async () => {
    await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/chat/completions`) {
        return jsonResponse({ error: "nvidia down" }, { status: 503 });
      }
      if (call.url === `${GOOGLE_OPENAI_BASE}/chat/completions`) {
        return textResponse("google down", { status: 500 });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/chat/completions",
      { provider: "nvidia", messages: [] },
      aiEnv(),
    );
    expect(response.status).toBe(500);
    expect(await response.text()).toBe("google down");
  });
});

describe("POST /v1/ai/images/generations", () => {
  it("validates prompt and provider configuration", async () => {
    await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken();
    for (const body of [{}, { prompt: "" }, { model: "x" }]) {
      const response = await postAi("/v1/ai/images/generations", body, aiEnv(), token);
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "missing_prompt" });
    }
    const response = await postAi(
      "/v1/ai/images/generations",
      { prompt: "cat" },
      makeEnv(),
      token,
    );
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "no_ai_provider_configured" });
  });

  it("parses inline images from Google generateContent responses", async () => {
    const upstreamUrl = `${GOOGLE_NATIVE_BASE}/models/img-model:generateContent`;
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) {
        return jsonResponse({
          candidates: [
            {
              content: {
                parts: [
                  { text: "a cat" },
                  { inlineData: { data: "aW1n", mimeType: "image/jpeg" } },
                ],
              },
            },
          ],
        });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/images/generations",
      { provider: "google", prompt: "draw a cat", model_google: "img-model", fallback: false },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload.provider).toBe("google");
    expect(payload.model).toBe("img-model");
    expect(payload.data).toEqual([{ b64_json: "aW1n", mime_type: "image/jpeg" }]);
    expect(payload.raw.candidates).toHaveLength(1);

    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.headers.get("x-goog-api-key")).toBe("google-secret");
    expect(upstream.json()).toEqual({
      contents: [{ parts: [{ text: "draw a cat" }] }],
      generationConfig: { responseModalities: ["TEXT", "IMAGE"] },
    });
  });

  it("proxies NVIDIA image requests with the configured model", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/images/generations`) {
        return jsonResponse({ data: [{ url: "https://images.test/1.png" }] });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/images/generations",
      { provider: "nvidia", prompt: "a dog", model_nvidia: "nv-image", fallback: false },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    expect(response.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(await response.json()).toEqual({ data: [{ url: "https://images.test/1.png" }] });
    const upstream = mock.calls.find((call) => call.url === `${NVIDIA_BASE}/images/generations`);
    expect(upstream.headers.get("authorization")).toBe("Bearer nv-secret");
    expect(upstream.json()).toEqual({ prompt: "a dog", model: "nv-image" });
  });

  it("falls back from NVIDIA to Google on upstream failure", async () => {
    const googleUrl = `${GOOGLE_NATIVE_BASE}/models/gemini-image:generateContent`;
    await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/images/generations`) {
        return jsonResponse({ error: "down" }, { status: 503 });
      }
      if (call.url === googleUrl) {
        return jsonResponse({
          candidates: [
            { content: { parts: [{ inlineData: { data: "Z2c=", mimeType: "image/png" } }] } },
          ],
        });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/images/generations",
      { provider: "nvidia", prompt: "a dog", model_google: "gemini-image" },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload.provider).toBe("google");
    expect(payload.data).toEqual([{ b64_json: "Z2c=", mime_type: "image/png" }]);
  });

  it("returns client errors from the primary provider without fallback", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/images/generations`) {
        return jsonResponse({ error: "invalid prompt" }, { status: 400 });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/images/generations",
      { provider: "nvidia", prompt: "bad" },
      aiEnv(),
    );
    expect(response.status).toBe(400);
    expect(response.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(mock.calls).toHaveLength(1);
  });
});

describe("POST /v1/ai/audio/speech", () => {
  it("validates input and provider configuration", async () => {
    await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken();
    for (const body of [{}, { input: "" }, { text: "" }]) {
      const response = await postAi("/v1/ai/audio/speech", body, aiEnv(), token);
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "missing_input" });
    }
    const response = await postAi("/v1/ai/audio/speech", { input: "hi" }, makeEnv(), token);
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "no_ai_provider_configured" });
  });

  it("decodes Google audio responses to bytes", async () => {
    const upstreamUrl = `${GOOGLE_NATIVE_BASE}/models/tts-model:generateContent`;
    const audioBytes = [1, 2, 3, 250];
    const base64 = btoa(String.fromCharCode(...audioBytes));
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) {
        return jsonResponse({
          candidates: [
            {
              content: {
                parts: [{ inlineData: { data: base64, mimeType: "audio/wav" } }],
              },
            },
          ],
        });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/audio/speech",
      { provider: "google", input: "hello", voice: "Puck", model_google: "tts-model", fallback: false },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    expect(response.headers.get("content-type")).toBe("audio/wav");
    expect(response.headers.get("x-dorai-provider")).toBe("google");
    expect(new Uint8Array(await response.arrayBuffer())).toEqual(Uint8Array.from(audioBytes));

    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.headers.get("x-goog-api-key")).toBe("google-secret");
    expect(upstream.json()).toEqual({
      contents: [{ parts: [{ text: "hello" }] }],
      generationConfig: {
        responseModalities: ["AUDIO"],
        speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: "Puck" } } },
      },
    });
  });

  it("returns the raw Google payload when no audio part is present", async () => {
    const upstreamUrl = `${GOOGLE_NATIVE_BASE}/models/gemini-3.8-flash-tts:generateContent`;
    await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) return jsonResponse({ candidates: [{ finishReason: "STOP" }] });
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/audio/speech",
      { provider: "google", text: "hello", fallback: false },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload).toEqual({
      provider: "google",
      model: "gemini-3.8-flash-tts",
      raw: { candidates: [{ finishReason: "STOP" }] },
    });
  });

  it("streams NVIDIA speech responses and falls back from Google failures", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/audio/speech`) {
        return new Response(Uint8Array.from([9, 8, 7]), {
          status: 200,
          headers: { "content-type": "audio/mpeg" },
        });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/audio/speech",
      { provider: "nvidia", text: "hello", voice: "v", model_nvidia: "nv-tts", fallback: false },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    expect(response.headers.get("content-type")).toBe("audio/mpeg");
    expect(response.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(new Uint8Array(await response.arrayBuffer())).toEqual(Uint8Array.from([9, 8, 7]));
    const upstream = mock.calls.find((call) => call.url === `${NVIDIA_BASE}/audio/speech`);
    expect(upstream.json()).toEqual({ input: "hello", voice: "v", model: "nv-tts" });

    vi.unstubAllGlobals();
    const googleUrl = `${GOOGLE_NATIVE_BASE}/models/google-tts:generateContent`;
    const fallbackMock = await installWorkerFetchMock((call) => {
      if (call.url === googleUrl) return jsonResponse({ error: "down" }, { status: 503 });
      if (call.url === `${NVIDIA_BASE}/audio/speech`) {
        return new Response(Uint8Array.from([4, 5]), {
          status: 200,
          headers: { "content-type": "audio/wav" },
        });
      }
      return undefined;
    });
    const fallback = await postAi(
      "/v1/ai/audio/speech",
      { provider: "google", input: "hello", model_google: "google-tts" },
      aiEnv(),
    );
    expect(fallback.status).toBe(200);
    expect(fallback.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(new Uint8Array(await fallback.arrayBuffer())).toEqual(Uint8Array.from([4, 5]));
    expect(fallbackMock.calls.map((call) => call.url)).toEqual([
      googleUrl,
      `${NVIDIA_BASE}/audio/speech`,
    ]);
  });
});

describe("POST /v1/ai/audio/transcriptions", () => {
  it("validates audio input and provider configuration", async () => {
    await installWorkerFetchMock(() => undefined);
    const token = await makeFirebaseToken();
    for (const body of [{}, { audioBase64: "" }, { file: "" }]) {
      const response = await postAi("/v1/ai/audio/transcriptions", body, aiEnv(), token);
      expect(response.status).toBe(400);
      expect(await response.json()).toEqual({ error: "missing_audio" });
    }
    const response = await postAi(
      "/v1/ai/audio/transcriptions",
      { file: "QUJD" },
      makeEnv(),
      token,
    );
    expect(response.status).toBe(500);
    expect(await response.json()).toEqual({ error: "no_ai_provider_configured" });
  });

  it("extracts and joins transcribed text from Google responses", async () => {
    const upstreamUrl = `${GOOGLE_NATIVE_BASE}/models/asr-model:generateContent`;
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) {
        return jsonResponse({
          candidates: [{ content: { parts: [{ text: "hello " }, { text: "world " }] } }],
        });
      }
      return undefined;
    });
    let response = await postAi(
      "/v1/ai/audio/transcriptions",
      {
        provider: "google",
        audioBase64: "QUJD",
        prompt: "custom prompt",
        model_google: "asr-model",
        fallback: false,
      },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    const payload = await response.json();
    expect(payload.provider).toBe("google");
    expect(payload.model).toBe("asr-model");
    expect(payload.text).toBe("hello world");
    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.json()).toEqual({
      contents: [
        {
          parts: [
            { text: "custom prompt" },
            { inlineData: { mimeType: "audio/wav", data: "QUJD" } },
          ],
        },
      ],
    });

    await postAi(
      "/v1/ai/audio/transcriptions",
      { provider: "google", file: "QUJD", model_google: "asr-model", fallback: false },
      aiEnv(),
    );
    const second = mock.calls.filter((call) => call.url === upstreamUrl)[1];
    expect(second.json().contents[0].parts[0]).toEqual({ text: "Transcribe this audio accurately." });
  });

  it("proxies NVIDIA transcription without leaking the caller token", async () => {
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === `${NVIDIA_BASE}/audio/transcriptions`) {
        return jsonResponse({ text: "from nvidia" });
      }
      return undefined;
    });
    const token = await makeFirebaseToken();
    const response = await postAi(
      "/v1/ai/audio/transcriptions",
      {
        provider: "nvidia",
        file: "QUJD",
        file_name: "voice.wav",
        model_nvidia: "nv-asr",
        fallback: false,
      },
      aiEnv(),
      token,
    );
    expect(response.status).toBe(200);
    expect(response.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(await response.json()).toEqual({ text: "from nvidia" });
    const upstream = mock.calls.find((call) => call.url === `${NVIDIA_BASE}/audio/transcriptions`);
    expect(upstream.headers.get("authorization")).toBe("Bearer nv-secret");
    expect(upstream.headers.get("authorization")).not.toContain(token);
    expect(upstream.json()).toEqual({
      model: "nv-asr",
      file: "QUJD",
      file_name: "voice.wav",
    });
  });

  it("falls back from Google failures to NVIDIA", async () => {
    const googleUrl = `${GOOGLE_NATIVE_BASE}/models/google-asr:generateContent`;
    await installWorkerFetchMock((call) => {
      if (call.url === googleUrl) return jsonResponse({ error: "down" }, { status: 500 });
      if (call.url === `${NVIDIA_BASE}/audio/transcriptions`) {
        return jsonResponse({ text: "fallback text" });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/audio/transcriptions",
      { provider: "google", audioBase64: "QUJD", model_google: "google-asr" },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    expect(response.headers.get("x-dorai-provider")).toBe("nvidia");
    expect(await response.json()).toEqual({ text: "fallback text" });
  });
});

describe("POST /v1/ai/omni/generate", () => {
  it("requires a Google AI key", async () => {
    await installWorkerFetchMock(() => undefined);
    const response = await postAi("/v1/ai/omni/generate", { request: {} }, makeEnv());
    expect(response.status).toBe(500);
    expect((await response.json()).error).toBe("google_not_configured");
  });

  it("proxies generateContent requests using the configured omni model and request body", async () => {
    const upstreamUrl = `${GOOGLE_NATIVE_BASE}/models/custom-omni:generateContent`;
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) return jsonResponse({ candidates: [] });
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/omni/generate",
      { request: { contents: [{ parts: [{ text: "a video" }] }] } },
      aiEnv({ GOOGLE_OMNI_MODEL: "custom-omni" }),
    );
    expect(response.status).toBe(200);
    expect(response.headers.get("x-dorai-provider")).toBe("google");
    expect(await response.json()).toEqual({ candidates: [] });
    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.headers.get("x-goog-api-key")).toBe("google-secret");
    expect(upstream.headers.get("content-type")).toBe("application/json");
    expect(upstream.json()).toEqual({ contents: [{ parts: [{ text: "a video" }] }] });
  });

  it("supports the interactions endpoint and forwards upstream errors", async () => {
    const upstreamUrl = `${GOOGLE_NATIVE_BASE}/interactions`;
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) {
        return jsonResponse({ error: "quota" }, { status: 429 });
      }
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/omni/generate",
      { interactions: true, model: "omni-x", request: { input: "hi" } },
      aiEnv(),
    );
    expect(response.status).toBe(429);
    expect(await response.json()).toEqual({ error: "quota" });
    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.json()).toEqual({ input: "hi" });
  });

  it("strips routing fields from bare-body omni requests", async () => {
    const upstreamUrl = `${GOOGLE_NATIVE_BASE}/models/omni-bare:generateContent`;
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) return jsonResponse({ candidates: [] });
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/omni/generate",
      {
        provider: "google",
        model: "omni-bare",
        model_nvidia: "nv-model",
        model_google: "google-model",
        fallback: false,
        interactions: false,
        contents: [{ parts: [{ text: "a bear" }] }],
      },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.json()).toEqual({ contents: [{ parts: [{ text: "a bear" }] }] });
  });

  it("preserves model in bare-body Interactions requests while stripping routing fields", async () => {
    const upstreamUrl = `${GOOGLE_NATIVE_BASE}/interactions`;
    const mock = await installWorkerFetchMock((call) => {
      if (call.url === upstreamUrl) return jsonResponse({ ok: true });
      return undefined;
    });
    const response = await postAi(
      "/v1/ai/omni/generate",
      {
        provider: "google",
        interactions: true,
        model: "omni-interactions",
        fallback: false,
        input: "hi",
      },
      aiEnv(),
    );
    expect(response.status).toBe(200);
    const upstream = mock.calls.find((call) => call.url === upstreamUrl);
    expect(upstream.json()).toEqual({ input: "hi", model: "omni-interactions" });
  });
});
