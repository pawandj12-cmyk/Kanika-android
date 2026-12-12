package com.kanika.ai.scanner

import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.domain.model.Timeframe
import com.kanika.ai.domain.model.TrendBias
import com.kanika.ai.market.IndianSymbolRegistry
import com.kanika.ai.market.MarketDataRepository

data class ScannerFilter(
    val minRsi: Double = 0.0,
    val maxRsi: Double = 100.0,
    val biasFilter: TrendBias? = null,
    val minVolumeRatio: Double = 0.0,
    val requireEma9Above20: Boolean = false,
    val requireAboveVwap: Boolean = false
)

data class ScannerResultItem(
    val symbol: StockSymbol,
    val price: Double,
    val rsi14: Double?,
    val volumeRatio: Double?,
    val bias: TrendBias,
    val trendStrength: Int,
    val isDemo: Boolean
)

class StockScannerEngine(private val marketRepo: MarketDataRepository) {

    suspend fun scan(
        filter: ScannerFilter,
        timeframe: Timeframe,
        settings: AppSettings
    ): List<ScannerResultItem> {
        val results = mutableListOf<ScannerResultItem>()
        for (sym in IndianSymbolRegistry.allSymbols) {
            val snap = marketRepo.getMarketSnapshot(sym, timeframe, settings).getOrNull() ?: continue
            val ind = snap.indicators
            val rsi = ind.rsi14
            if (rsi != null && (rsi < filter.minRsi || rsi > filter.maxRsi)) continue
            if (filter.biasFilter != null && ind.trendBias != filter.biasFilter) continue
            val volRatio = ind.volumeRatio ?: 0.0
            if (volRatio < filter.minVolumeRatio) continue
            if (filter.requireEma9Above20 && (ind.ema9 == null || ind.ema20 == null || ind.ema9 <= ind.ema20)) continue
            if (filter.requireAboveVwap && (ind.vwap == null || snap.quote.currentPrice < ind.vwap)) continue

            results.add(
                ScannerResultItem(
                    symbol = sym,
                    price = snap.quote.currentPrice,
                    rsi14 = rsi,
                    volumeRatio = ind.volumeRatio,
                    bias = ind.trendBias,
                    trendStrength = ind.trendStrength,
                    isDemo = snap.quote.isDemo
                )
            )
        }
        return results.sortedByDescending { it.trendStrength }
    }
}
