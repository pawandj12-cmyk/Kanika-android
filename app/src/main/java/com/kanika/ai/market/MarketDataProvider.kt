package com.kanika.ai.market

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.DataFreshness
import com.kanika.ai.domain.model.Exchange
import com.kanika.ai.domain.model.MarketQuote
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.sin

object IndianSymbolRegistry {
    val indices = listOf(
        StockSymbol("NIFTY 50", "NIFTY 50", "NIFTY50", Exchange.NSE, isIndex = true, upstoxInstrumentKey = "NSE_INDEX|Nifty 50"),
        StockSymbol("BANK NIFTY", "BANKNIFTY", "BANKNIFTY", Exchange.NSE, isIndex = true, upstoxInstrumentKey = "NSE_INDEX|Nifty Bank"),
        StockSymbol("SENSEX", "SENSEX", "1", Exchange.BSE, isIndex = true, upstoxInstrumentKey = "BSE_INDEX|SENSEX")
    )

    val equities = listOf(
        StockSymbol("Reliance Industries", "RELIANCE", "500325", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE002A01018"),
        StockSymbol("Tata Consultancy Services", "TCS", "532540", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE467B01029"),
        StockSymbol("HDFC Bank", "HDFCBANK", "500180", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE040A01034"),
        StockSymbol("Infosys", "INFY", "500209", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE009A01021"),
        StockSymbol("ICICI Bank", "ICICIBANK", "532174", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE090A01021"),
        StockSymbol("State Bank of India", "SBIN", "500112", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE062A01020"),
        StockSymbol("Tata Motors", "TATAMOTORS", "500570", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE155A01022"),
        StockSymbol("Bharti Airtel", "BHARTIARTL", "532454", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE397D01024"),
        StockSymbol("ITC Limited", "ITC", "500875", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE154A01025"),
        StockSymbol("Larsen & Toubro", "LT", "500510", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE018A01030")
    )

    val allSymbols: List<StockSymbol> = indices + equities

    fun findByQuery(query: String): List<StockSymbol> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return allSymbols
        return allSymbols.filter {
            it.displayName.lowercase().contains(q) ||
                it.nseSymbol.lowercase().contains(q) ||
                it.bseCode.lowercase().contains(q)
        }
    }

    fun exchangeFormattedSymbol(symbol: StockSymbol, exchange: Exchange = symbol.exchange): String {
        return when (exchange) {
            Exchange.NSE -> "NSE:${symbol.nseSymbol}"
            Exchange.BSE -> "BSE:${symbol.bseCode}"
        }
    }
}

object HttpRetryHelper {
    suspend fun <T> executeWithRetry(
        client: OkHttpClient,
        request: Request,
        providerName: String,
        maxRetries: Int = 2,
        parser: (Response, String) -> T
    ): T {
        var attempt = 0
        var backoffMs = 400L
        var lastError: Throwable? = null

        while (attempt <= maxRetries) {
            try {
                client.newCall(request).execute().use { resp ->
                    if (resp.code == 429) {
                        DataIntegrityMonitor.recordRateLimit(providerName)
                        if (attempt < maxRetries) {
                            val retryAfterSec = resp.header("Retry-After")?.toLongOrNull()
                            val waitMs = if (retryAfterSec != null && retryAfterSec in 1..5) retryAfterSec * 1000L else backoffMs
                            delay(waitMs)
                            attempt++
                            backoffMs *= 2
                            return@use
                        }
                        error("$providerName HTTP 429: Rate limit exceeded")
                    }
                    if (resp.code in 500..599 && attempt < maxRetries) {
                        delay(backoffMs)
                        attempt++
                        backoffMs *= 2
                        return@use
                    }
                    if (!resp.isSuccessful) {
                        error("$providerName HTTP ${resp.code}: ${resp.message}")
                    }
                    val raw = resp.body?.string().orEmpty()
                    return parser(resp, raw)
                }
            } catch (io: IOException) {
                lastError = io
                if (attempt >= maxRetries) throw io
                delay(backoffMs)
                attempt++
                backoffMs *= 2
            }
        }
        throw lastError ?: IllegalStateException("$providerName request failed after retries")
    }
}

interface MarketDataProvider {
    val isDemo: Boolean
    val providerName: String
    suspend fun getQuote(symbol: StockSymbol): Result<MarketQuote>
    suspend fun getCandles(symbol: StockSymbol, timeframe: Timeframe, count: Int = 120): Result<List<Candle>>
}

class DemoMarketDataProvider : MarketDataProvider {
    override val isDemo: Boolean = true
    override val providerName: String = "DEMO MODE (Simulated Indian Market)"

    private fun basePriceFor(symbol: StockSymbol): Double = when (symbol.nseSymbol) {
        "NIFTY 50" -> 24350.0
        "BANKNIFTY" -> 52180.0
        "SENSEX" -> 80120.0
        "RELIANCE" -> 2960.0
        "TCS" -> 4120.0
        "HDFCBANK" -> 1685.0
        "INFY" -> 1840.0
        "ICICIBANK" -> 1245.0
        "SBIN" -> 825.0
        "TATAMOTORS" -> 985.0
        "BHARTIARTL" -> 1560.0
        "ITC" -> 495.0
        "LT" -> 3640.0
        else -> 1500.0
    }

    override suspend fun getCandles(
        symbol: StockSymbol,
        timeframe: Timeframe,
        count: Int
    ): Result<List<Candle>> {
        val base = basePriceFor(symbol)
        val seed = abs(symbol.nseSymbol.hashCode()) % 97
        val stepMs = timeframe.minutes * 60_000L
        val now = System.currentTimeMillis()
        val candles = mutableListOf<Candle>()
        var price = base * 0.985

        for (i in 0 until count) {
            val ts = now - (count - i) * stepMs
            val wave = sin((i + seed) * 0.22) * (base * 0.0028)
            val drift = ((i % 7) - 2.8) * (base * 0.00055)
            val open = price
            val close = (open + wave + drift).coerceAtLeast(1.0)
            val wickUp = abs(sin((i + seed) * 0.7)) * (base * 0.0018)
            val wickDown = abs(sin((i + seed) * 1.1)) * (base * 0.0018)
            val high = maxOf(open, close) + wickUp
            val low = minOf(open, close) - wickDown
            val vol = (150_000L + (abs(sin(i * 0.4 + seed)) * 320_000L).toLong())
            candles.add(Candle(ts, open, high, low, close, vol))
            price = close
        }
        return Result.success(candles)
    }

    override suspend fun getQuote(symbol: StockSymbol): Result<MarketQuote> {
        val candles = getCandles(symbol, Timeframe.M15, 40).getOrThrow()
        val last = candles.last()
        val prevClose = candles[candles.size - 10].close
        return Result.success(
            MarketQuote(
                symbol = symbol,
                currentPrice = last.close,
                previousClose = prevClose,
                open = candles.first().open,
                high = candles.maxOf { it.high },
                low = candles.minOf { it.low },
                volume = candles.sumOf { it.volume },
                timestamp = last.timestamp,
                source = providerName,
                isDemo = true,
                freshness = DataFreshness.DEMO
            )
        )
    }
}

/**
 * Direct Upstox Read-Only Analytics Token adapter.
 * Parses real exchange timestamps, aggregates 1m->5m/15m and 30m->1h candles,
 * and handles HTTP 429/5xx retries.
 */
class UpstoxAnalyticsMarketProvider(
    private val endpoint: String,
    private val analyticsToken: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : MarketDataProvider {
    override val isDemo: Boolean = false
    override val providerName: String = "Upstox Live Market Feed"

    internal fun parseQuoteJson(
        raw: String,
        symbol: StockSymbol,
        nowMs: Long = System.currentTimeMillis()
    ): MarketQuote {
        val dataObj = JsonParser.parseString(raw).asJsonObject.getAsJsonObject("data")
            ?: error("Missing data in Upstox response")
        val entry = dataObj.entrySet().firstOrNull()?.value?.asJsonObject
            ?: error("No quote returned for ${symbol.nseSymbol}")
        val lastPrice = entry.get("last_price")?.asDouble ?: error("Missing last_price")
        val ohlc = entry.getAsJsonObject("ohlc")
        val open = ohlc?.get("open")?.asDouble ?: lastPrice
        val high = ohlc?.get("high")?.asDouble ?: lastPrice
        val low = ohlc?.get("low")?.asDouble ?: lastPrice
        val prevClose = ohlc?.get("close")?.asDouble ?: lastPrice
        val vol = entry.get("volume")?.asLong ?: 0L

        val rawTs = entry.get("last_trade_time")?.asString
            ?: entry.get("timestamp")?.asString
        val exchangeTs = rawTs?.let { CandleAggregator.parseExchangeTimestampMs(it) }
        val effectiveTs = exchangeTs ?: nowMs

        val sessionOpen = MarketSessionValidator.isTradingOpen(nowMs)
        val freshness = when {
            exchangeTs == null -> DataFreshness.DELAYED
            sessionOpen && (nowMs - exchangeTs) > 300_000L -> DataFreshness.STALE
            sessionOpen && (nowMs - exchangeTs) > 60_000L -> DataFreshness.DELAYED
            else -> DataFreshness.LIVE
        }

        return MarketQuote(
            symbol = symbol,
            currentPrice = lastPrice,
            previousClose = prevClose,
            open = open,
            high = high,
            low = low,
            volume = vol,
            timestamp = effectiveTs,
            source = providerName,
            isDemo = false,
            freshness = freshness
        )
    }

    internal fun parseCandlesJson(raw: String): List<Candle> {
        val arr = JsonParser.parseString(raw).asJsonObject
            .getAsJsonObject("data")
            ?.getAsJsonArray("candles")
            ?: error("No candle array in Upstox response")

        return arr.mapNotNull { elem ->
            val row = elem.asJsonArray
            if (row.size() < 6) null
            else {
                val ts = CandleAggregator.parseExchangeTimestampMs(row[0].asString) ?: return@mapNotNull null
                Candle(
                    timestamp = ts,
                    open = row[1].asDouble,
                    high = row[2].asDouble,
                    low = row[3].asDouble,
                    close = row[4].asDouble,
                    volume = row[5].asLong
                )
            }
        }
    }

    override suspend fun getQuote(symbol: StockSymbol): Result<MarketQuote> = withContext(Dispatchers.IO) {
        if (analyticsToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Upstox Analytics Token is missing."))
        }
        val instKey = symbol.upstoxInstrumentKey.ifBlank {
            "${symbol.exchange.code}_EQ|${symbol.nseSymbol}"
        }
        runCatching {
            val encoded = URLEncoder.encode(instKey, "UTF-8")
            val base = endpoint.ifBlank { "https://api.upstox.com/v2" }.trimEnd('/')
            val url = "$base/market-quote/quotes?instrument_key=$encoded"
            val req = Request.Builder()
                .url(url)
                .addHeader("Accept", "application/json")
                .addHeader("Authorization", "Bearer $analyticsToken")
                .build()

            HttpRetryHelper.executeWithRetry(client, req, providerName) { _, raw ->
                parseQuoteJson(raw, symbol)
            }
        }
    }

    override suspend fun getCandles(
        symbol: StockSymbol,
        timeframe: Timeframe,
        count: Int
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        if (analyticsToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Upstox Analytics Token is missing."))
        }
        val instKey = symbol.upstoxInstrumentKey.ifBlank {
            "${symbol.exchange.code}_EQ|${symbol.nseSymbol}"
        }
        runCatching {
            val encoded = URLEncoder.encode(instKey, "UTF-8")
            val base = endpoint.ifBlank { "https://api.upstox.com/v2" }.trimEnd('/')
            val apiInterval = when (timeframe) {
                Timeframe.M1, Timeframe.M3, Timeframe.M5, Timeframe.M10, Timeframe.M15 -> "1minute"
                Timeframe.M30, Timeframe.H1, Timeframe.H2, Timeframe.H4 -> "30minute"
                Timeframe.D1, Timeframe.W1 -> "day"
            }

            val allRawCandles = mutableListOf<Candle>()
            if (timeframe == Timeframe.D1 || timeframe == Timeframe.W1) {
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val fromDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - (if (timeframe == Timeframe.W1) 730L else 240L) * 86_400_000L))
                val url = "$base/historical-candle/$encoded/$apiInterval/$today/$fromDate"
                val req = Request.Builder()
                    .url(url)
                    .addHeader("Accept", "application/json")
                    .addHeader("Authorization", "Bearer $analyticsToken")
                    .build()
                allRawCandles += HttpRetryHelper.executeWithRetry(client, req, providerName) { _, raw ->
                    parseCandlesJson(raw)
                }
            } else {
                // Fetch historical recent days first so aggregated M15/M30/H1 has >= count bars
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val lookbackDays = if (apiInterval == "30minute") 45L else 7L
                val fromDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - lookbackDays * 86_400_000L))
                val histUrl = "$base/historical-candle/$encoded/$apiInterval/$today/$fromDate"
                val histReq = Request.Builder()
                    .url(histUrl)
                    .addHeader("Accept", "application/json")
                    .addHeader("Authorization", "Bearer $analyticsToken")
                    .build()
                runCatching {
                    allRawCandles += HttpRetryHelper.executeWithRetry(client, histReq, providerName) { _, raw ->
                        parseCandlesJson(raw)
                    }
                }

                // Merge today's intraday candles
                val intradayUrl = "$base/historical-candle/intraday/$encoded/$apiInterval"
                val intradayReq = Request.Builder()
                    .url(intradayUrl)
                    .addHeader("Accept", "application/json")
                    .addHeader("Authorization", "Bearer $analyticsToken")
                    .build()
                allRawCandles += HttpRetryHelper.executeWithRetry(client, intradayReq, providerName) { _, raw ->
                    parseCandlesJson(raw)
                }
            }

            CandleAggregator.aggregate(allRawCandles, timeframe).takeLast(count)
        }
    }
}

class ConfigurableRestMarketProvider(
    private val endpoint: String,
    private val apiKey: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : MarketDataProvider {
    override val isDemo: Boolean = false
    override val providerName: String = "Custom Market API"

    override suspend fun getQuote(symbol: StockSymbol): Result<MarketQuote> = withContext(Dispatchers.IO) {
        if (endpoint.isBlank() || apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Market API endpoint or credentials missing."))
        }
        runCatching {
            val mapped = IndianSymbolRegistry.exchangeFormattedSymbol(symbol)
            val url = "${endpoint.trimEnd('/')}/quote?symbol=$mapped"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $apiKey")
                .build()
            HttpRetryHelper.executeWithRetry(client, req, providerName) { _, body ->
                val json = JsonParser.parseString(body).asJsonObject
                val price = json.get("price")?.asDouble ?: error("Missing price field")
                val prevClose = json.get("previousClose")?.asDouble ?: price
                val open = json.get("open")?.asDouble ?: price
                val high = json.get("high")?.asDouble ?: price
                val low = json.get("low")?.asDouble ?: price
                val volume = json.get("volume")?.asLong ?: 0L
                val ts = json.get("timestamp")?.asLong ?: System.currentTimeMillis()
                val ageSec = (System.currentTimeMillis() - ts) / 1000L
                val sessionOpen = MarketSessionValidator.isTradingOpen()
                val freshness = when {
                    sessionOpen && ageSec > 300 -> DataFreshness.STALE
                    sessionOpen && ageSec > 120 -> DataFreshness.DELAYED
                    else -> DataFreshness.LIVE
                }
                MarketQuote(
                    symbol = symbol,
                    currentPrice = price,
                    previousClose = prevClose,
                    open = open,
                    high = high,
                    low = low,
                    volume = volume,
                    timestamp = ts,
                    source = providerName,
                    isDemo = false,
                    freshness = freshness
                )
            }
        }
    }

    override suspend fun getCandles(
        symbol: StockSymbol,
        timeframe: Timeframe,
        count: Int
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        if (endpoint.isBlank() || apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Market API endpoint or credentials missing."))
        }
        runCatching {
            val mapped = IndianSymbolRegistry.exchangeFormattedSymbol(symbol)
            val url = "${endpoint.trimEnd('/')}/candles?symbol=$mapped&tf=${timeframe.label}&limit=$count"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $apiKey")
                .build()
            HttpRetryHelper.executeWithRetry(client, req, providerName) { _, body ->
                val arr = JsonParser.parseString(body).asJsonArray
                val gson = Gson()
                arr.map { gson.fromJson(it, Candle::class.java) }.sortedBy { it.timestamp }.takeLast(count)
            }
        }
    }
}
