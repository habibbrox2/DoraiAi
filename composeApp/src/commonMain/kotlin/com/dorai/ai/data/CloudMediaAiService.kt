package com.dorai.ai.data

import com.dorai.ai.cloud.DoraiCloudClient

/**
 * Safe hooks for cloud-backed media AI via Dorai Cloud.
 * Prefers NVIDIA media endpoints; Google chat auto-route is available separately.
 * Provider can be "nvidia" (default) or "google" (chat only via unified route).
 */
class CloudMediaAiService(
    private val cloudClient: DoraiCloudClient,
) {
    private val nvidia = NvidiaCloudAiService(cloudClient)

    suspend fun chatAuto(token: String, bodyJson: String): Result<String> = cloudClient.aiChatCompletions(token, bodyJson)

    suspend fun transcribe(
        token: String,
        model: String,
        audioBase64: String,
        fileName: String = "audio.wav",
        provider: String = "nvidia",
    ): Result<String> {
        // NVIDIA has direct ASR proxy. Google STT would require Gemini generateContent audio understanding.
        return nvidia.transcribeAudio(token = token, model = model, audioBase64 = audioBase64, fileName = fileName)
    }

    suspend fun speak(
        token: String,
        model: String,
        text: String,
        voice: String? = null,
        provider: String = "nvidia",
    ): Result<ByteArray> {
        // NVIDIA has direct TTS proxy. Google TTS uses Gemini generateContent audio modality (different shape).
        return nvidia.synthesizeSpeech(token = token, model = model, text = text, voice = voice)
    }

    suspend fun generateImage(
        token: String,
        model: String,
        prompt: String,
        provider: String = "nvidia",
    ): Result<String> {
        // NVIDIA has direct image proxy. Google image gen uses Gemini generateContent/Imagen (different shape).
        return nvidia.generateImage(token = token, model = model, prompt = prompt)
    }
}
