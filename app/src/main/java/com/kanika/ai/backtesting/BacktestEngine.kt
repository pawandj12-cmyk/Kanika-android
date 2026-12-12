package com.kanika.ai.backtesting

import com.kanika.ai.domain.model.BacktestConfig
import com.kanika.ai.domain.model.BacktestResult
import com.kanika.ai.domain.model.BacktestTrade
import com.kanika.ai.domain.model.Candle
import com.kanika.ai.indicators.IndicatorEngine
import kotlin.math.floor
import kotlin.math.max

object BacktestEngine {

    /**
     * Parses CSV lines in format: timestamp_ms,open,high,low,close,volume
     * Skips header lines automatically.
     */
    fun parseCsvCandles(csvText: String): List<Candle> {
        val candles = mutableListOf<Candle>()
        val lines = csvText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (line in lines) {
            val parts = line.split(",")
            if (parts.size < 6) continue
            val ts = parts[0].trim().toLongOrNull() ?: continue
            val o = parts[1].trim().toDoubleOrNull() ?: continue
            val h = parts[2].trim().toDoubleOrNull() ?: continue
            val l = parts[3].trim().toDoubleOrNull() ?: continue
            val c = parts[4].trim().toDoubleOrNull() ?: continue
            val v = parts[5].trim().toLongOrNull() ?: continue
            candles.add(Candle(ts, o, h, l, c, v))
        }
        return candles.sortedBy { it.timestamp }
    }

    /**
     * Strict causal backtest: at bar i, only candles[0..i] are visible.
     * No future candles are ever inspected.
     */
    fun runBacktest(candles: List<Candle>, config: BacktestConfig): BacktestResult {
        if (candles.size < max(config.slowEma, 20) + 5) {
            return BacktestResult(0, 0, 0, 0.0, 0.0, config.initialCapital, 0.0, 0.0, emptyList())
        }

        var capital = config.initialCapital
        var peakCapital = capital
        var maxDrawdown = 0.0
        var grossProfit = 0.0
        var grossLoss = 0.0
        val trades = mutableListOf<BacktestTrade>()

        var inPosition = false
        var entryPrice = 0.0
        var entryTime = 0L
        var qty = 0
        var stopLoss = 0.0
        var target = 0.0

        val startIdx = max(config.slowEma, 15)
        for (i in startIdx until candles.size) {
            val bar = candles[i]
            val historicalCloses = candles.subList(0, i + 1).map { it.close }

            if (inPosition) {
                var exitPrice: Double? = null
                var reason = ""

                if (bar.low <= stopLoss) {
                    exitPrice = stopLoss * (1.0 - config.slippagePercent / 100.0)
                    reason = "Stop Loss"
                } else if (bar.high >= target) {
                    exitPrice = target * (1.0 - config.slippagePercent / 100.0)
                    reason = "Target"
                }

                if (exitPrice != null) {
                    val pnl = (exitPrice - entryPrice) * qty - config.brokeragePerTrade
                    capital += pnl
                    if (pnl > 0) grossProfit += pnl else grossLoss += -pnl
                    trades.add(BacktestTrade(entryTime, bar.timestamp, entryPrice, exitPrice, pnl, reason))
                    inPosition = false
                }
            } else {
                val fastEma = IndicatorEngine.calculateEma(historicalCloses, config.fastEma)
                val slowEma = IndicatorEngine.calculateEma(historicalCloses, config.slowEma)
                val rsi = IndicatorEngine.calculateRsi(historicalCloses, 14)

                val prevCloses = candles.subList(0, i).map { it.close }
                val prevFast = IndicatorEngine.calculateEma(prevCloses, config.fastEma)
                val prevSlow = IndicatorEngine.calculateEma(prevCloses, config.slowEma)

                if (fastEma != null && slowEma != null && prevFast != null && prevSlow != null && rsi != null) {
                    val crossedUp = prevFast <= prevSlow && fastEma > slowEma
                    if (crossedUp && rsi <= config.rsiEntryMax) {
                        val slippedEntry = bar.close * (1.0 + config.slippagePercent / 100.0)
                        val affordableQty = floor((capital * 0.95) / slippedEntry).toInt()
                        if (affordableQty > 0) {
                            inPosition = true
                            entryPrice = slippedEntry
                            entryTime = bar.timestamp
                            qty = affordableQty
                            stopLoss = entryPrice * (1.0 - config.stopLossPercent / 100.0)
                            target = entryPrice * (1.0 + config.targetPercent / 100.0)
                        }
                    }
                }
            }

            if (capital > peakCapital) peakCapital = capital
            if (peakCapital > 0) {
                val dd = ((peakCapital - capital) / peakCapital) * 100.0
                maxDrawdown = max(maxDrawdown, dd)
            }
        }

        // Close any open position on the final bar
        if (inPosition) {
            val lastBar = candles.last()
            val exitPrice = lastBar.close * (1.0 - config.slippagePercent / 100.0)
            val pnl = (exitPrice - entryPrice) * qty - config.brokeragePerTrade
            capital += pnl
            if (pnl > 0) grossProfit += pnl else grossLoss += -pnl
            trades.add(BacktestTrade(entryTime, lastBar.timestamp, entryPrice, exitPrice, pnl, "End of Data"))
        }

        val wins = trades.count { it.netPnl > 0 }
        val losses = trades.count { it.netPnl <= 0 }
        val winRate = if (trades.isNotEmpty()) (wins.toDouble() / trades.size) * 100.0 else 0.0
        val profitFactor = if (grossLoss > 0) grossProfit / grossLoss else if (grossProfit > 0) 99.0 else 0.0

        return BacktestResult(
            totalTrades = trades.size,
            winningTrades = wins,
            losingTrades = losses,
            winRatePercent = winRate,
            netProfit = capital - config.initialCapital,
            finalCapital = capital,
            maxDrawdownPercent = maxDrawdown,
            profitFactor = profitFactor,
            trades = trades
        )
    }
}
