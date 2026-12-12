package com.kanika.ai.market

import com.kanika.ai.database.WatchlistDao
import com.kanika.ai.database.WatchlistEntity
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.DataFreshness
import com.kanika.ai.domain.model.Exchange
import com.kanika.ai.domain.model.FnoMetrics
import com.kanika.ai.domain.model.FundamentalSummary
import com.kanika.ai.domain.model.MarketProviderType
import com.kanika.ai.domain.model.MarketQuote
import com.kanika.ai.domain.model.MarketSnapshot
import com.kanika.ai.domain.model.MarketStatus
import com.kanika.ai.domain.model.NewsSentiment
import com.kanika.ai.domain.model.OperatingMode
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.domain.model.Timeframe
import com.kanika.ai.domain.model.TrendBias
import com.kanika.ai.indicators.IndicatorEngine
import com.kanika.ai.settings.SecureKeyStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

class MarketDataRepository(
    private val watchlistDao: WatchlistDao,
    private val keyStore: SecureKeyStore,
    private val newsRepo: NewsAndFundamentalRepository = NewsAndFundamentalRepository()
) {
    private val demoProvider = DemoMarketDataProvider()

    fun resolveProvider(settings: AppSettings): MarketDataProvider {
        if (settings.operatingMode == OperatingMode.FORCE_OFFLINE) return demoProvider
        val hasKey = keyStore.hasMarketApiKey()
        return when (settings.marketProviderType) {
            MarketProviderType.UPSTOX_ANALYTICS -> {
                if (hasKey) UpstoxAnalyticsMarketProvider(settings.marketEndpoint, keyStore.getMarketApiKey())
                else demoProvider
            }
            MarketProviderType.CUSTOM_REST -> {
                if (hasKey && settings.marketEndpoint.isNotBlank()) {
                    ConfigurableRestMarketProvider(settings.marketEndpoint, keyStore.getMarketApiKey())
                } else demoProvider
            }
            MarketProviderType.DEMO -> demoProvider
        }
    }

    fun getCurrentMarketStatus(isDemo: Boolean): MarketStatus =
        MarketSessionValidator.evaluateSession(isDemo).status

    suspend fun getMarketSnapshot(
        symbol: StockSymbol,
        timeframe: Timeframe,
        settings: AppSettings
    ): Result<MarketSnapshot> {
        val provider = resolveProvider(settings)
        val providerName = if (provider is DemoMarketDataProvider) "Demo Engine" else settings.marketProviderType.displayName
        val startMs = System.currentTimeMillis()

        val quoteResult = provider.getQuote(symbol)
        val candlesResult = provider.getCandles(symbol, timeframe, 120)

        val quote = quoteResult.getOrElse { err ->
            DataIntegrityMonitor.recordApiError(providerName, err.message ?: "Quote fetch failed")
            return Result.failure(err)
        }
        val candles = candlesResult.getOrElse { err ->
            DataIntegrityMonitor.recordApiError(providerName, err.message ?: "Candle fetch failed")
            return Result.failure(err)
        }

        DataIntegrityMonitor.recordApiSuccess(providerName, (System.currentTimeMillis() - startMs).coerceAtLeast(1L))

        val sessionInfo = MarketSessionValidator.evaluateSession(quote.isDemo)
        val reportedFreshness = if (quote.isDemo) DataFreshness.DEMO else quote.freshness
        val integrity = DataIntegrityMonitor.validateCandles(candles, timeframe, reportedFreshness)
        val freshness = integrity.effectiveFreshness

        val indicators = IndicatorEngine.computeAll(candles)
        val setup = IndicatorEngine.buildTradeSetup(candles, indicators, freshness)

        val fno = if (quote.isDemo) {
            val pcr = when (indicators.trendBias) {
                TrendBias.BULLISH -> 1.18
                TrendBias.BEARISH -> 0.82
                TrendBias.NEUTRAL -> 1.01
            }
            val maxPain = ((quote.currentPrice / 50.0).roundToInt() * 50.0)
            FnoMetrics(
                pcr = pcr,
                callOiChange = if (indicators.trendBias == TrendBias.BEARISH) "+14.2% (Writing)" else "+4.1%",
                putOiChange = if (indicators.trendBias == TrendBias.BULLISH) "+16.8% (Support)" else "+3.5%",
                maxPain = maxPain,
                ivPercent = 14.6,
                note = "Simulated Demo F&O metrics (configure live option chain feed for real OI)."
            )
        } else {
            FnoMetrics(
                pcr = null,
                callOiChange = "Not connected",
                putOiChange = "Not connected",
                maxPain = null,
                ivPercent = null,
                note = "Option Chain / F&O feed not configured on current provider."
            )
        }

        val news = if (!quote.isDemo && settings.operatingMode != OperatingMode.FORCE_OFFLINE) {
            val liveNews = newsRepo.fetchLiveMarketNews(symbol.nseSymbol, limit = 6)
            liveNews.ifEmpty {
                listOf(
                    NewsSentiment(
                        headline = "No live RSS headlines matched ${symbol.nseSymbol} right now.",
                        sentiment = TrendBias.NEUTRAL,
                        source = "Economic Times / Livemint RSS"
                    )
                )
            }
        } else {
            listOf(
                NewsSentiment(
                    headline = "${symbol.nseSymbol} volume tracking ${(indicators.volumeRatio ?: 1.0).let { "%.2f".format(it) }}x 20-bar avg (Demo)",
                    sentiment = indicators.trendBias,
                    source = "Simulated Demo Feed"
                )
            )
        }

        val integrityNote = if (integrity.anomalies.isNotEmpty()) {
            " Integrity alerts: ${integrity.anomalies.joinToString("; ")}"
        } else ""

        val fundamental = FundamentalSummary(
            peRatio = if (quote.isDemo) 22.4 else null,
            marketCapLabel = if (symbol.isIndex) "Benchmark Index" else "NSE/BSE Listed",
            sectorTrend = indicators.trendBias.label,
            note = (if (quote.isDemo) "Simulated Demo fundamental profile." else "Connect fundamental endpoint for live ratios.") +
                " Session: ${sessionInfo.reason}." + integrityNote
        )

        return Result.success(
            MarketSnapshot(
                quote = quote,
                timeframe = timeframe,
                candles = candles,
                indicators = indicators,
                tradeSetup = setup,
                fno = fno,
                news = news,
                fundamental = fundamental,
                snapshotTimestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun getIndexQuotes(settings: AppSettings): List<MarketQuote> {
        val provider = resolveProvider(settings)
        return IndianSymbolRegistry.indices.mapNotNull { idx ->
            provider.getQuote(idx).getOrNull()
        }
    }

    fun observeWatchlist(): Flow<List<StockSymbol>> = watchlistDao.observeWatchlist().map { list ->
        if (list.isEmpty()) {
            IndianSymbolRegistry.equities.take(5)
        } else {
            list.map {
                val matched = IndianSymbolRegistry.allSymbols.firstOrNull { s -> s.nseSymbol == it.nseSymbol }
                matched ?: StockSymbol(
                    displayName = it.displayName,
                    nseSymbol = it.nseSymbol,
                    bseCode = it.bseCode,
                    exchange = runCatching { Exchange.valueOf(it.exchange) }.getOrDefault(Exchange.NSE)
                )
            }
        }
    }

    suspend fun addToWatchlist(symbol: StockSymbol) {
        watchlistDao.upsertWatchlist(
            WatchlistEntity(
                nseSymbol = symbol.nseSymbol,
                displayName = symbol.displayName,
                bseCode = symbol.bseCode,
                exchange = symbol.exchange.code,
                addedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeFromWatchlist(nseSymbol: String) {
        watchlistDao.removeWatchlist(nseSymbol)
    }
}
