package com.dorai.ai.documents

import com.dorai.ai.data.AppSettings
import com.dorai.ai.network.CloudflareEmbeddingClient

/**
 * Production [DocumentEmbedder] backed by Cloudflare Workers AI using the user's existing
 * Cloudflare Account ID / API Token (the same credentials the memory vector store uses).
 * Fails with a clear message when credentials are not configured and validates the
 * 384-dimensional contract before returning a vector.
 */
class CloudflareDocumentEmbedder(
    private val accountIdProvider: () -> String,
    private val apiTokenProvider: () -> String,
    private val embed: suspend (text: String, accountId: String, apiToken: String) -> Result<List<Float>>,
) : DocumentEmbedder {

    constructor(
        appSettings: AppSettings,
        embeddingClient: CloudflareEmbeddingClient,
    ) : this(
        accountIdProvider = { appSettings.getCloudflareAccountId() },
        apiTokenProvider = { appSettings.getCloudflareApiToken() },
        embed = { text, accountId, apiToken -> embeddingClient.generateEmbedding(text, accountId, apiToken) },
    )

    override suspend fun embed(text: String): Result<List<Float>> {
        val accountId = accountIdProvider().trim()
        val apiToken = apiTokenProvider().trim()
        if (accountId.isEmpty() || apiToken.isEmpty()) {
            return Result.failure(
                IllegalStateException("Embedding provider is not configured. Set Cloudflare Account ID and API Token in Settings → Agent."),
            )
        }
        return embed(text, accountId, apiToken).mapCatching { vector ->
            EmbeddingContract.requireValid(vector)
            vector
        }
    }
}
