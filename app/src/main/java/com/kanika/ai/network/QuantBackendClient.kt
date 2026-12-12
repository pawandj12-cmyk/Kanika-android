package com.kanika.ai.network

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.kanika.ai.domain.model.Candle
import com.kanika.ai.market.HttpRetryHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class BackendQuantSummary(
    val volatilityAnnualized: Double,
    val marketRegime: String,
    val returnZScore: Double,
    val calibratedProbabilityPercent: Double,
    val correlationAutolag1: Double
)

class QuantBackendClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun checkHealth(baseUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank()) return@withContext Result.failure(IllegalStateException("Backend URL not configured."))
        runCatching {
            val req = Request.Builder().url("$clean/health").get().build()
            HttpRetryHelper.executeWithRetry(client, req, "Python Quant Backend", maxRetries = 1) { _, raw ->
                val obj = JsonParser.parseString(raw).asJsonObject
                "Backend OK (${obj.get("version")?.asString ?: "v1"})"
            }
        }
    }

    suspend fun analyzeQuant(
        baseUrl: String,
        candles: List<Candle>,
        backendApiKey: String = ""
    ): Result<BackendQuantSummary> = withContext(Dispatchers.IO) {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank()) return@withContext Result.failure(IllegalStateException("Backend URL not configured."))
        if (candles.size < 20) return@withContext Result.failure(IllegalArgumentException("At least 20 candles required."))
        runCatching {
            val payload = candles.map {
                mapOf(
                    "timestamp" to it.timestamp,
                    "open" to it.open,
                    "high" to it.high,
                    "low" to it.low,
                    "close" to it.close,
                    "volume" to it.volume
                )
            }
            val body = gson.toJson(payload).toRequestBody(jsonMedia)
            val builder = Request.Builder()
                .url("$clean/api/v1/quant/analyze")
                .post(body)
            if (backendApiKey.isNotBlank()) {
                builder.addHeader("X-Kanika-Backend-Key", backendApiKey)
            }
            HttpRetryHelper.executeWithRetry(client, builder.build(), "Python Quant Backend", maxRetries = 1) { _, raw ->
                val obj = JsonParser.parseString(raw).asJsonObject
                BackendQuantSummary(
                    volatilityAnnualized = obj.get("annualized_volatility_pct")?.asDouble ?: 0.0,
                    marketRegime = obj.get("market_regime")?.asString ?: "UNKNOWN",
                    returnZScore = obj.get("latest_return_zscore")?.asDouble ?: 0.0,
                    calibratedProbabilityPercent = obj.get("calibrated_win_probability_pct")?.asDouble ?: 50.0,
                    correlationAutolag1 = obj.get("autocorrelation_lag1")?.asDouble ?: 0.0
                )
            }
        }
    }
}
