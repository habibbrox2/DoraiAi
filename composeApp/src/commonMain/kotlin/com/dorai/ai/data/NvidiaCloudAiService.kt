package com.dorai.ai.data

import com.dorai.ai.cloud.DoraiCloudClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * App-side wrapper for Dorai cloud NVIDIA proxy endpoints.
 * Keeps NVIDIA API key server-side (Cloudflare Worker secret) and uses the user's Dorai Cloud token.
 */
class NvidiaCloudAiService(
    private val cloudClient: DoraiCloudClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun chatCompletion(
        token: String,
        model: String,
        prompt: String,
        systemPrompt: String? = null,
        imageDataUrl: String? = null,
    ): Result<String> = runCatching {
        val body = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                if (!systemPrompt.isNullOrBlank()) {
                    add(
                        buildJsonObject {
                            put("role", "system")
                            put("content", systemPrompt)
                        },
                    )
                }
                add(
                    buildJsonObject {
                        put("role", "user")
                        if (imageDataUrl.isNullOrBlank()) {
                            put("content", prompt)
                        } else {
                            putJsonArray("content") {
                                add(
                                    buildJsonObject {
                                        put("type", "text")
                                        put("text", prompt)
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("type", "image_url")
                                        putJsonObject("image_url") {
                                            put("url", imageDataUrl)
                                        }
                                    },
                                )
                            }
                        }
                    },
                )
            }
        }.toString()
        val raw = cloudClient.nvidiaChatCompletions(token, body).getOrThrow()
        extractChatContent(raw)
    }

    suspend fun generateImage(
        token: String,
        model: String,
        prompt: String,
    ): Result<String> = runCatching {
        val body = buildJsonObject {
            put("model", model)
            put("prompt", prompt)
        }.toString()
        cloudClient.nvidiaImageGenerations(token, body).getOrThrow()
    }

    suspend fun transcribeAudio(
        token: String,
        model: String,
        audioBase64: String,
        fileName: String = "audio.wav",
    ): Result<String> = runCatching {
        val body = buildJsonObject {
            put("model", model)
            put("file", audioBase64)
            put("file_name", fileName)
        }.toString()
        cloudClient.nvidiaAudioTranscriptions(token, body).getOrThrow()
    }

    suspend fun synthesizeSpeech(
        token: String,
        model: String,
        text: String,
        voice: String? = null,
    ): Result<ByteArray> = runCatching {
        val body = buildJsonObject {
            put("model", model)
            put("input", text)
            if (!voice.isNullOrBlank()) put("voice", voice)
        }.toString()
        cloudClient.nvidiaAudioSpeech(token, body).getOrThrow()
    }

    private fun extractChatContent(raw: String): String {
        val root = json.parseToJsonElement(raw) as? JsonObject ?: return raw
        val choices = root["choices"] as? kotlinx.serialization.json.JsonArray ?: return raw
        val message = (choices.firstOrNull() as? JsonObject)?.get("message") as? JsonObject
        val content = message?.get("content")
        return content?.toString()?.trim('"')?.replace("\\n", "\n") ?: raw
    }
}
