package com.kanika.ai.market

import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.DataFreshness
import com.kanika.ai.domain.model.Timeframe
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min

data class DataIntegrityCheckResult(
    val isValid: Boolean,
    val effectiveFreshness: DataFreshness,
    val duplicateCount: Int,
    val invalidOhlcCount: Int,
    val invalidVolumeCount: Int,
    val gapCount: Int,
    val anomalies: List<String>
)

data class ApiHealthSnapshot(
    val lastProvider: String = "Demo Engine",
    val lastLatencyMs: Long = 0L,
    val successCount: Int = 0,
    val errorCount: Int = 0,
    val rateLimitHits: Int = 0,
    val lastStatusCode: Int? = null,
    val lastError: String? = null,
    val lastUpdatedMs: Long = 0L
)

object DataIntegrityMonitor {

    private val _apiHealth = MutableStateFlow(ApiHealthSnapshot())
    val apiHealth: StateFlow<ApiHealthSnapshot> = _apiHealth.asStateFlow()

    fun recordApiSuccess(provider: String, latencyMs: Long, statusCode: Int = 200) {
        val cur = _apiHealth.value
        _apiHealth.value = cur.copy(
            lastProvider = provider,
            lastLatencyMs = latencyMs,
            successCount = cur.successCount + 1,
            lastStatusCode = statusCode,
            lastError = null,
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    fun recordRateLimit(provider: String) {
        val cur = _apiHealth.value
        _apiHealth.value = cur.copy(
            lastProvider = provider,
            rateLimitHits = cur.rateLimitHits + 1,
            lastStatusCode = 429,
            lastError = "HTTP 429 Rate Limit hit — retried with backoff",
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    fun recordApiError(provider: String, error: String, statusCode: Int? = null) {
        val cur = _apiHealth.value
        _apiHealth.value = cur.copy(
            lastProvider = provider,
            errorCount = cur.errorCount + 1,
            lastStatusCode = statusCode ?: cur.lastStatusCode,
            lastError = error.take(160),
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    fun validateCandles(
        candles: List<Candle>,
        timeframe: Timeframe,
        reportedFreshness: DataFreshness,
        nowMs: Long = System.currentTimeMillis(),
        checkSessionForStaleness: Boolean = true
    ): DataIntegrityCheckResult {
        val anomalies = mutableListOf<String>()
        if (candles.size < 20) {
            anomalies.add("Insufficient candles (${candles.size} < 20).")
        }

        val seen = HashSet<Long>()
        var dupes = 0
        var invalidOhlc = 0
        var invalidVol = 0
        var gapCount = 0
        val expectedStepMs = timeframe.minutes * 60_000L

        for (i in candles.indices) {
            val c = candles[i]
            if (!seen.add(c.timestamp)) dupes++
            if (c.high < max(c.open, c.close) || c.low > min(c.open, c.close) || c.high < c.low || c.open <= 0.0 || c.close <= 0.0) {
                invalidOhlc++
            }
            if (c.volume < 0L) {
                invalidVol++
            }
            if (i > 0 && timeframe != Timeframe.D1 && timeframe != Timeframe.W1) {
                val delta = c.timestamp - candles[i - 1].timestamp
                if (delta > (expectedStepMs * 2.5).toLong() && delta < 6 * 3_600_000L) {
                    gapCount++
                }
            }
        }

        if (dupes > 0) anomalies.add("$dupes duplicate candle timestamps detected.")
        if (invalidOhlc > 0) anomalies.add("$invalidOhlc inconsistent OHLC bars detected.")
        if (invalidVol > 0) anomalies.add("$invalidVol negative volume bars detected.")
        if (gapCount > 0) anomalies.add("$gapCount missing intraday candle gap(s) detected.")

        val latestTs = candles.lastOrNull()?.timestamp ?: 0L
        val delaySec = if (latestTs > 0L) (nowMs - latestTs) / 1000L else Long.MAX_VALUE
        val sessionOpen = if (checkSessionForStaleness) MarketSessionValidator.isTradingOpen(nowMs) else true

        val effective = when {
            candles.isEmpty() -> DataFreshness.MISSING
            reportedFreshness == DataFreshness.DEMO -> DataFreshness.DEMO
            reportedFreshness == DataFreshness.STALE || reportedFreshness == DataFreshness.MISSING -> reportedFreshness
            reportedFreshness == DataFreshness.LIVE && sessionOpen -> {
                val maxLiveSec = max(180L, timeframe.minutes * 60L * 2L)
                when {
                    delaySec > maxLiveSec -> {
                        anomalies.add("Live candle stale (${delaySec}s old during open session).")
                        DataFreshness.STALE
                    }
                    delaySec > 120L && timeframe == Timeframe.M1 -> {
                        anomalies.add("Live 1m candle delayed (${delaySec}s old).")
                        DataFreshness.DELAYED
                    }
                    else -> DataFreshness.LIVE
                }
            }
            else -> reportedFreshness
        }

        val valid = effective in setOf(DataFreshness.LIVE, DataFreshness.DEMO) &&
            candles.size >= 20 && invalidOhlc == 0 && invalidVol == 0 && dupes == 0

        return DataIntegrityCheckResult(
            isValid = valid,
            effectiveFreshness = effective,
            duplicateCount = dupes,
            invalidOhlcCount = invalidOhlc,
            invalidVolumeCount = invalidVol,
            gapCount = gapCount,
            anomalies = anomalies
        )
    }
}
