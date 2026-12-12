package com.kanika.ai.network

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.market.HttpRetryHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class AiCompletionResponse(
    val text: String,
    val bytesTransferred: Long,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val estimatedCostUsd: Double = 0.0
)

class AiApiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val gson = Gson()

    suspend fun sendChatCompletion(
        provider: AiProvider,
        endpoint: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<Pair<String, String>>
    ): Result<AiCompletionResponse> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("${provider.displayName} API key is not configured."))
        }
        val targetUrl = endpoint.ifBlank { provider.defaultEndpoint }
        if (targetUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("API endpoint URL is empty."))
        }

        runCatching {
            when (provider) {
                AiProvider.GEMINI -> callGemini(targetUrl, model, apiKey, systemPrompt, messages)
                AiProvider.CLAUDE -> callClaude(targetUrl, model, apiKey, systemPrompt, messages)
                AiProvider.OPENAI,
                AiProvider.OPENROUTER,
                AiProvider.QWEN,
                AiProvider.DEEPSEEK,
                AiProvider.CUSTOM_OPENAI -> callOpenAiCompatible(
                    provider = provider,
                    url = targetUrl,
                    model = model,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    messages = messages,
                    isOpenRouter = provider == AiProvider.OPENROUTER
                )
            }
        }
    }

    suspend fun sendVisionAnalysis(
        provider: AiProvider,
        endpoint: String,
        model: String,
        apiKey: String,
        prompt: String,
        base64Jpeg: String
    ): Result<AiCompletionResponse> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("${provider.displayName} API key is not configured."))
        }
        val targetUrl = endpoint.ifBlank { provider.defaultEndpoint }
        if (targetUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("API endpoint URL is empty."))
        }

        runCatching {
            when (provider) {
                AiProvider.GEMINI -> callGeminiVision(targetUrl, model, apiKey, prompt, base64Jpeg)
                AiProvider.CLAUDE -> callClaudeVision(targetUrl, model, apiKey, prompt, base64Jpeg)
                else -> callOpenAiCompatibleVision(
                    provider = provider,
                    url = targetUrl,
                    model = model,
                    apiKey = apiKey,
                    prompt = prompt,
                    base64Jpeg = base64Jpeg,
                    isOpenRouter = provider == AiProvider.OPENROUTER
                )
            }
        }
    }

    suspend fun testConnection(
        provider: AiProvider,
        endpoint: String,
        model: String,
        apiKey: String
    ): Result<String> {
        val start = System.currentTimeMillis()
        val result = sendChatCompletion(
            provider = provider,
            endpoint = endpoint,
            model = model,
            apiKey = apiKey,
            systemPrompt = "Reply with only: OK",
            messages = listOf("user" to "ping")
        )
        val elapsed = System.currentTimeMillis() - start
        return result.map { "Connected (${provider.displayName} • $model) in ${elapsed}ms" }
    }

    private suspend fun callOpenAiCompatible(
        provider: AiProvider,
        url: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<Pair<String, String>>,
        isOpenRouter: Boolean
    ): AiCompletionResponse {
        val msgArray = JsonArray()
        if (systemPrompt.isNotBlank()) {
            msgArray.add(JsonObject().apply {
                addProperty("role", "system")
                addProperty("content", systemPrompt)
            })
        }
        for ((role, content) in messages) {
            msgArray.add(JsonObject().apply {
                addProperty("role", role)
                addProperty("content", content)
            })
        }

        val payload = JsonObject().apply {
            addProperty("model", model)
            add("messages", msgArray)
            addProperty("temperature", 0.2)
        }
        val bodyStr = gson.toJson(payload)
        val builder = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
        if (isOpenRouter) {
            builder.addHeader("HTTP-Referer", "https://kanika-ai.local")
            builder.addHeader("X-Title", "KANIKA Android")
        }
        val request = builder.post(bodyStr.toRequestBody(jsonMediaType)).build()

        return HttpRetryHelper.executeWithRetry(client, request, provider.displayName, maxRetries = 1) { _, raw ->
            parseOpenAiResponse(raw, bodyStr.length.toLong(), provider, model)
        }
    }

    internal fun parseOpenAiResponse(
        raw: String,
        requestBytes: Long,
        provider: AiProvider,
        model: String
    ): AiCompletionResponse {
        val root = JsonParser.parseString(raw).asJsonObject
        val choices = root.getAsJsonArray("choices")
        val text = choices?.firstOrNull()?.asJsonObject
            ?.getAsJsonObject("message")
            ?.get("content")?.asString
            ?: error("Empty response from ${provider.displayName} model.")
        val usage = root.getAsJsonObject("usage")
        val pTokens = usage?.get("prompt_tokens")?.asInt ?: 0
        val cTokens = usage?.get("completion_tokens")?.asInt ?: 0
        val cost = estimateCostUsd(provider, model, pTokens, cTokens)
        return AiCompletionResponse(
            text = text.trim(),
            bytesTransferred = requestBytes + raw.length,
            promptTokens = pTokens,
            completionTokens = cTokens,
            estimatedCostUsd = cost
        )
    }

    private suspend fun callOpenAiCompatibleVision(
        provider: AiProvider,
        url: String,
        model: String,
        apiKey: String,
        prompt: String,
        base64Jpeg: String,
        isOpenRouter: Boolean
    ): AiCompletionResponse {
        val contentParts = JsonArray().apply {
            add(JsonObject().apply {
                addProperty("type", "text")
                addProperty("text", prompt)
            })
            add(JsonObject().apply {
                addProperty("type", "image_url")
                add("image_url", JsonObject().apply {
                    addProperty("url", "data:image/jpeg;base64,$base64Jpeg")
                })
            })
        }
        val msgArray = JsonArray().apply {
            add(JsonObject().apply {
                addProperty("role", "user")
                add("content", contentParts)
            })
        }
        val payload = JsonObject().apply {
            addProperty("model", model)
            add("messages", msgArray)
            addProperty("temperature", 0.2)
        }
        val bodyStr = gson.toJson(payload)
        val builder = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
        if (isOpenRouter) {
            builder.addHeader("HTTP-Referer", "https://kanika-ai.local")
            builder.addHeader("X-Title", "KANIKA Chart Vision")
        }
        val request = builder.post(bodyStr.toRequestBody(jsonMediaType)).build()

        return HttpRetryHelper.executeWithRetry(client, request, "${provider.displayName} Vision", maxRetries = 1) { _, raw ->
            parseOpenAiResponse(raw, bodyStr.length.toLong(), provider, model)
        }
    }


    private suspend fun callClaudeVision(
        url: String,
        model: String,
        apiKey: String,
        prompt: String,
        base64Jpeg: String
    ): AiCompletionResponse {
        val contentArr = JsonArray().apply {
            add(JsonObject().apply {
                addProperty("type", "image")
                add("source", JsonObject().apply {
                    addProperty("type", "base64")
                    addProperty("media_type", "image/jpeg")
                    addProperty("data", base64Jpeg)
                })
            })
            add(JsonObject().apply {
                addProperty("type", "text")
                addProperty("text", prompt)
            })
        }
        val msgArray = JsonArray().apply {
            add(JsonObject().apply {
                addProperty("role", "user")
                add("content", contentArr)
            })
        }
        val payload = JsonObject().apply {
            addProperty("model", model)
            addProperty("max_tokens", 1024)
            add("messages", msgArray)
        }
        val bodyStr = gson.toJson(payload)
        val request = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(bodyStr.toRequestBody(jsonMediaType))
            .build()

        return HttpRetryHelper.executeWithRetry(client, request, "Claude Vision", maxRetries = 1) { _, raw ->
            parseClaudeResponse(raw, bodyStr.length.toLong(), model)
        }
    }

    private suspend fun callGemini(
        baseEndpoint: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<Pair<String, String>>
    ): AiCompletionResponse {
        val cleanBase = baseEndpoint.trimEnd('/')
        val fullUrl = "$cleanBase/$model:generateContent?key=$apiKey"

        val contents = JsonArray()
        for ((role, content) in messages) {
            contents.add(JsonObject().apply {
                addProperty("role", if (role == "assistant") "model" else "user")
                add("parts", JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", content) })
                })
            })
        }

        val payload = JsonObject().apply {
            if (systemPrompt.isNotBlank()) {
                add("systemInstruction", JsonObject().apply {
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", systemPrompt) })
                    })
                })
            }
            add("contents", contents)
        }

        val bodyStr = gson.toJson(payload)
        val request = Request.Builder()
            .url(fullUrl)
            .addHeader("Content-Type", "application/json")
            .post(bodyStr.toRequestBody(jsonMediaType))
            .build()

        return HttpRetryHelper.executeWithRetry(client, request, "Gemini", maxRetries = 1) { _, raw ->
            parseGeminiResponse(raw, bodyStr.length.toLong(), model)
        }
    }

    internal fun parseGeminiResponse(
        raw: String,
        requestBytes: Long,
        model: String
    ): AiCompletionResponse {
        val root = JsonParser.parseString(raw).asJsonObject
        val text = root.getAsJsonArray("candidates")
            ?.firstOrNull()?.asJsonObject
            ?.getAsJsonObject("content")
            ?.getAsJsonArray("parts")
            ?.firstOrNull()?.asJsonObject
            ?.get("text")?.asString
            ?: error("Empty response from Gemini.")
        val meta = root.getAsJsonObject("usageMetadata")
        val pTokens = meta?.get("promptTokenCount")?.asInt ?: 0
        val cTokens = meta?.get("candidatesTokenCount")?.asInt ?: 0
        val cost = estimateCostUsd(AiProvider.GEMINI, model, pTokens, cTokens)
        return AiCompletionResponse(
            text = text.trim(),
            bytesTransferred = requestBytes + raw.length,
            promptTokens = pTokens,
            completionTokens = cTokens,
            estimatedCostUsd = cost
        )
    }

    private suspend fun callGeminiVision(
        baseEndpoint: String,
        model: String,
        apiKey: String,
        prompt: String,
        base64Jpeg: String
    ): AiCompletionResponse {
        val cleanBase = baseEndpoint.trimEnd('/')
        val fullUrl = "$cleanBase/$model:generateContent?key=$apiKey"

        val parts = JsonArray().apply {
            add(JsonObject().apply { addProperty("text", prompt) })
            add(JsonObject().apply {
                add("inlineData", JsonObject().apply {
                    addProperty("mimeType", "image/jpeg")
                    addProperty("data", base64Jpeg)
                })
            })
        }
        val contents = JsonArray().apply {
            add(JsonObject().apply {
                addProperty("role", "user")
                add("parts", parts)
            })
        }
        val payload = JsonObject().apply { add("contents", contents) }
        val bodyStr = gson.toJson(payload)

        val request = Request.Builder()
            .url(fullUrl)
            .addHeader("Content-Type", "application/json")
            .post(bodyStr.toRequestBody(jsonMediaType))
            .build()

        return HttpRetryHelper.executeWithRetry(client, request, "Gemini Vision", maxRetries = 1) { _, raw ->
            parseGeminiResponse(raw, bodyStr.length.toLong(), model)
        }
    }

    internal fun estimateCostUsd(
        provider: AiProvider,
        model: String,
        promptTokens: Int,
        completionTokens: Int
    ): Double {
        if (model.contains(":free", ignoreCase = true) || provider == AiProvider.CUSTOM_OPENAI) return 0.0
        val (inPer1k, outPer1k) = when (provider) {
            AiProvider.OPENAI -> if (model.contains("mini")) 0.00015 to 0.0006 else 0.0025 to 0.01
            AiProvider.GEMINI -> if (model.contains("flash")) 0.0001 to 0.0004 else 0.00125 to 0.005
            AiProvider.QWEN -> 0.0004 to 0.0012
            AiProvider.DEEPSEEK -> 0.00027 to 0.0011
            AiProvider.CLAUDE -> if (model.contains("haiku")) 0.0008 to 0.004 else 0.003 to 0.015
            AiProvider.OPENROUTER -> 0.0005 to 0.0015
            AiProvider.CUSTOM_OPENAI -> 0.0 to 0.0
        }
        return (promptTokens / 1000.0) * inPer1k + (completionTokens / 1000.0) * outPer1k
    }

    private suspend fun callClaude(
        url: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        messages: List<Pair<String, String>>
    ): AiCompletionResponse {
        val msgArray = JsonArray()
        for ((role, content) in messages) {
            msgArray.add(JsonObject().apply {
                addProperty("role", if (role == "assistant") "assistant" else "user")
                addProperty("content", content)
            })
        }
        val payload = JsonObject().apply {
            addProperty("model", model)
            addProperty("max_tokens", 1024)
            if (systemPrompt.isNotBlank()) addProperty("system", systemPrompt)
            add("messages", msgArray)
        }
        val bodyStr = gson.toJson(payload)
        val request = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(bodyStr.toRequestBody(jsonMediaType))
            .build()

        return HttpRetryHelper.executeWithRetry(client, request, "Claude", maxRetries = 1) { _, raw ->
            val root = JsonParser.parseString(raw).asJsonObject
            val text = root.getAsJsonArray("content")
                ?.firstOrNull()?.asJsonObject
                ?.get("text")?.asString
                ?: error("Empty response from Claude.")
            val usage = root.getAsJsonObject("usage")
            val pTokens = usage?.get("input_tokens")?.asInt ?: 0
            val cTokens = usage?.get("output_tokens")?.asInt ?: 0
            AiCompletionResponse(
                text = text.trim(),
                bytesTransferred = (bodyStr.length + raw.length).toLong(),
                promptTokens = pTokens,
                completionTokens = cTokens,
                estimatedCostUsd = estimateCostUsd(AiProvider.CLAUDE, model, pTokens, cTokens)
            )
        }
    }
    internal fun parseClaudeResponse(raw: String, requestBytes: Long, model: String): AiCompletionResponse {
        val root = JsonParser.parseString(raw).asJsonObject
        val text = root.getAsJsonArray("content")
            ?.firstOrNull()?.asJsonObject
            ?.get("text")?.asString
            ?: error("Empty response from Claude.")
        val usage = root.getAsJsonObject("usage")
        val pTokens = usage?.get("input_tokens")?.asInt ?: 0
        val cTokens = usage?.get("output_tokens")?.asInt ?: 0
        return AiCompletionResponse(
            text = text.trim(),
            bytesTransferred = requestBytes + raw.length.toLong(),
            promptTokens = pTokens,
            completionTokens = cTokens,
            estimatedCostUsd = estimateCostUsd(AiProvider.CLAUDE, model, pTokens, cTokens)
        )
       }
}

