package com.kanika.ai.indicators

import com.kanika.ai.domain.model.BollingerBands
import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.DataFreshness
import com.kanika.ai.domain.model.MacdResult
import com.kanika.ai.domain.model.TechnicalIndicators
import com.kanika.ai.domain.model.TradeSetup
import com.kanika.ai.domain.model.TrendBias
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object IndicatorEngine {

    fun calculateSma(values: List<Double>, period: Int): Double? {
        if (period <= 0 || values.size < period) return null
        return values.takeLast(period).average()
    }

    fun calculateEmaSeries(values: List<Double>, period: Int): List<Double> {
        if (period <= 0 || values.size < period) return emptyList()
        val k = 2.0 / (period + 1)
        val result = mutableListOf<Double>()
        var ema = values.take(period).average()
        result.add(ema)
        for (i in period until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            result.add(ema)
        }
        return result
    }

    fun calculateEma(values: List<Double>, period: Int): Double? {
        return calculateEmaSeries(values, period).lastOrNull()
    }

    fun calculateRsi(closes: List<Double>, period: Int = 14): Double? {
        if (closes.size <= period) return null
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gainSum += diff else lossSum += -diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period

        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
        }
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    fun calculateStochRsi(closes: List<Double>, period: Int = 14): Double? {
        if (closes.size < period * 2 + 2) return null
        val rsiSeries = mutableListOf<Double>()
        for (end in (period + 1)..closes.size) {
            calculateRsi(closes.subList(0, end), period)?.let { rsiSeries.add(it) }
        }
        if (rsiSeries.size < period) return null
        val window = rsiSeries.takeLast(period)
        val minRsi = window.minOrNull() ?: return null
        val maxRsi = window.maxOrNull() ?: return null
        val span = maxRsi - minRsi
        if (span < 1e-6) return 50.0
        return ((rsiSeries.last() - minRsi) / span) * 100.0
    }

    fun calculateMacd(
        closes: List<Double>,
        fastPeriod: Int = 12,
        slowPeriod: Int = 26,
        signalPeriod: Int = 9
    ): MacdResult? {
        if (closes.size < slowPeriod + signalPeriod) return null
        val fastSeries = calculateEmaSeries(closes, fastPeriod)
        val slowSeries = calculateEmaSeries(closes, slowPeriod)
        val offset = slowPeriod - fastPeriod
        if (fastSeries.size <= offset || slowSeries.isEmpty()) return null

        val macdLineSeries = mutableListOf<Double>()
        for (i in slowSeries.indices) {
            macdLineSeries.add(fastSeries[i + offset] - slowSeries[i])
        }
        val signalSeries = calculateEmaSeries(macdLineSeries, signalPeriod)
        if (signalSeries.isEmpty()) return null
        val macdLine = macdLineSeries.last()
        val signalLine = signalSeries.last()
        return MacdResult(
            macdLine = macdLine,
            signalLine = signalLine,
            histogram = macdLine - signalLine
        )
    }

    fun calculateBollingerBands(
        closes: List<Double>,
        period: Int = 20,
        stdDevMultiplier: Double = 2.0
    ): BollingerBands? {
        if (closes.size < period) return null
        val window = closes.takeLast(period)
        val mean = window.average()
        val variance = window.sumOf { (it - mean) * (it - mean) } / period
        val stdDev = sqrt(variance)
        return BollingerBands(
            upper = mean + stdDevMultiplier * stdDev,
            middle = mean,
            lower = mean - stdDevMultiplier * stdDev
        )
    }

    fun calculateVwap(candles: List<Candle>): Double? {
        if (candles.isEmpty()) return null
        var pvSum = 0.0
        var volSum = 0L
        for (c in candles) {
            val typical = (c.high + c.low + c.close) / 3.0
            pvSum += typical * c.volume
            volSum += c.volume
        }
        return if (volSum > 0) pvSum / volSum else null
    }

    fun calculateAtr(candles: List<Candle>, period: Int = 14): Double? {
        if (candles.size <= period) return null
        val trs = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prev = candles[i - 1]
            val tr = max(
                cur.high - cur.low,
                max(abs(cur.high - prev.close), abs(cur.low - prev.close))
            )
            trs.add(tr)
        }
        if (trs.size < period) return null
        var atr = trs.take(period).average()
        for (i in period until trs.size) {
            atr = (atr * (period - 1) + trs[i]) / period
        }
        return atr
    }

    fun calculateSupertrendBias(candles: List<Candle>, period: Int = 10, multiplier: Double = 3.0): String? {
        if (candles.size <= period + 2) return null
        val atr = calculateAtr(candles, period) ?: return null
        val last = candles.last()
        val hl2 = (last.high + last.low) / 2.0
        val upperBand = hl2 + multiplier * atr
        val lowerBand = hl2 - multiplier * atr
        val prev = candles[candles.size - 2]
        return when {
            last.close > prev.close && last.close > lowerBand -> "Bullish"
            last.close < prev.close && last.close < upperBand -> "Bearish"
            last.close >= hl2 -> "Bullish"
            else -> "Bearish"
        }
    }

    fun calculateAdx(candles: List<Candle>, period: Int = 14): Double? {
        if (candles.size < period * 2 + 1) return null
        val trList = mutableListOf<Double>()
        val plusDmList = mutableListOf<Double>()
        val minusDmList = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prev = candles[i - 1]
            val upMove = cur.high - prev.high
            val downMove = prev.low - cur.low
            plusDmList.add(if (upMove > downMove && upMove > 0) upMove else 0.0)
            minusDmList.add(if (downMove > upMove && downMove > 0) downMove else 0.0)
            trList.add(max(cur.high - cur.low, max(abs(cur.high - prev.close), abs(cur.low - prev.close))))
        }
        if (trList.size < period) return null
        var smTr = trList.take(period).sum()
        var smPlus = plusDmList.take(period).sum()
        var smMinus = minusDmList.take(period).sum()
        val dxValues = mutableListOf<Double>()
        for (i in period until trList.size) {
            smTr = smTr - (smTr / period) + trList[i]
            smPlus = smPlus - (smPlus / period) + plusDmList[i]
            smMinus = smMinus - (smMinus / period) + minusDmList[i]
            if (smTr > 0) {
                val plusDi = 100.0 * (smPlus / smTr)
                val minusDi = 100.0 * (smMinus / smTr)
                val sumDi = plusDi + minusDi
                if (sumDi > 0) dxValues.add(100.0 * abs(plusDi - minusDi) / sumDi)
            }
        }
        if (dxValues.size < period) return dxValues.lastOrNull()
        return dxValues.takeLast(period).average()
    }

    fun calculateFibonacciLevels(candles: List<Candle>, lookback: Int = 50): Map<String, Double> {
        if (candles.size < 10) return emptyMap()
        val window = candles.takeLast(min(lookback, candles.size))
        val swingHigh = window.maxOf { it.high }
        val swingLow = window.minOf { it.low }
        val diff = swingHigh - swingLow
        if (diff <= 0) return emptyMap()
        return linkedMapOf(
            "0.236" to (swingHigh - 0.236 * diff),
            "0.382" to (swingHigh - 0.382 * diff),
            "0.500" to (swingHigh - 0.500 * diff),
            "0.618" to (swingHigh - 0.618 * diff),
            "0.786" to (swingHigh - 0.786 * diff)
        )
    }

    data class MarketStructureAnalysis(
        val summary: String,
        val liquiditySweepNote: String?,
        val breakoutStatus: String?
    )

    fun analyzeMarketStructure(candles: List<Candle>): MarketStructureAnalysis {
        if (candles.size < 12) {
            return MarketStructureAnalysis("Insufficient bars", null, null)
        }
        val swingHighs = mutableListOf<Double>()
        val swingLows = mutableListOf<Double>()
        for (i in 2 until candles.size - 2) {
            val c = candles[i]
            if (c.high > candles[i - 1].high && c.high > candles[i - 2].high &&
                c.high > candles[i + 1].high && c.high > candles[i + 2].high
            ) swingHighs.add(c.high)
            if (c.low < candles[i - 1].low && c.low < candles[i - 2].low &&
                c.low < candles[i + 1].low && c.low < candles[i + 2].low
            ) swingLows.add(c.low)
        }
        val last = candles.last()
        val prevHigh = swingHighs.lastOrNull()
        val prevLow = swingLows.lastOrNull()

        val structureTag = when {
            swingHighs.size >= 2 && swingLows.size >= 2 -> {
                val hh = swingHighs.last() > swingHighs[swingHighs.size - 2]
                val hl = swingLows.last() > swingLows[swingLows.size - 2]
                val lh = swingHighs.last() < swingHighs[swingHighs.size - 2]
                val ll = swingLows.last() < swingLows[swingLows.size - 2]
                when {
                    hh && hl -> "HH + HL (Bullish Structure)"
                    lh && ll -> "LH + LL (Bearish Structure)"
                    hh && ll -> "CHoCH / Expanding Volatility"
                    else -> "Range / Consolidation"
                }
            }
            else -> "Developing Structure"
        }

        val msbTag = when {
            prevHigh != null && last.close > prevHigh -> " • Bullish MSB"
            prevLow != null && last.close < prevLow -> " • Bearish MSB"
            else -> ""
        }

        val sweepNote = when {
            prevHigh != null && last.high > prevHigh && last.close < prevHigh ->
                "Bearish Liquidity Sweep above ${"%.2f".format(prevHigh)}"
            prevLow != null && last.low < prevLow && last.close > prevLow ->
                "Bullish Liquidity Sweep below ${"%.2f".format(prevLow)}"
            else -> null
        }

        val avgVol = candles.takeLast(20).map { it.volume.toDouble() }.average().coerceAtLeast(1.0)
        val volSurge = last.volume / avgVol
        val breakoutStatus = when {
            prevHigh != null && last.close > prevHigh && volSurge >= 1.25 ->
                "Confirmed Upside Breakout (${"%.2f".format(volSurge)}x vol)"
            prevHigh != null && last.close > prevHigh ->
                "Low-Volume Upside Breakout (Watch for False Breakout)"
            prevLow != null && last.close < prevLow && volSurge >= 1.25 ->
                "Confirmed Breakdown (${"%.2f".format(volSurge)}x vol)"
            prevLow != null && last.close < prevLow ->
                "Low-Volume Breakdown (Watch for False Breakdown)"
            else -> "Inside Range"
        }

        return MarketStructureAnalysis(
            summary = structureTag + msbTag,
            liquiditySweepNote = sweepNote,
            breakoutStatus = breakoutStatus
        )
    }

    fun detectSupportResistance(candles: List<Candle>): Pair<List<Double>, List<Double>> {
        if (candles.size < 5) return emptyList<Double>() to emptyList()
        val supports = mutableListOf<Double>()
        val resistances = mutableListOf<Double>()
        val lastClose = candles.last().close

        for (i in 2 until candles.size - 2) {
            val c = candles[i]
            val isSwingLow = c.low < candles[i - 1].low && c.low < candles[i - 2].low &&
                c.low < candles[i + 1].low && c.low < candles[i + 2].low
            val isSwingHigh = c.high > candles[i - 1].high && c.high > candles[i - 2].high &&
                c.high > candles[i + 1].high && c.high > candles[i + 2].high

            if (isSwingLow && c.low <= lastClose) supports.add(c.low)
            if (isSwingHigh && c.high >= lastClose) resistances.add(c.high)
        }

        val topSupports = supports.sortedDescending().distinctBy { (it / 5).toInt() }.take(3)
        val topResistances = resistances.sorted().distinctBy { (it / 5).toInt() }.take(3)
        return topSupports to topResistances
    }

    fun detectCandlestickPatterns(candles: List<Candle>): List<String> {
        if (candles.size < 2) return emptyList()
        val patterns = mutableListOf<String>()
        val curr = candles.last()
        val prev = candles[candles.size - 2]

        val body = abs(curr.close - curr.open)
        val range = max(curr.high - curr.low, 1e-6)
        val upperWick = curr.high - max(curr.open, curr.close)
        val lowerWick = min(curr.open, curr.close) - curr.low

        if (body / range <= 0.12) {
            patterns.add("Doji (Indecision)")
        }
        if (lowerWick >= body * 2.0 && upperWick <= body * 0.5 && body > 0) {
            patterns.add("Hammer (Potential Bullish Reversal)")
        }
        if (upperWick >= body * 2.0 && lowerWick <= body * 0.5 && body > 0) {
            patterns.add("Shooting Star (Potential Bearish Reversal)")
        }
        if (prev.close < prev.open && curr.close > curr.open &&
            curr.open <= prev.close && curr.close >= prev.open
        ) {
            patterns.add("Bullish Engulfing")
        }
        if (prev.close > prev.open && curr.close < curr.open &&
            curr.open >= prev.close && curr.close <= prev.open
        ) {
            patterns.add("Bearish Engulfing")
        }
        return patterns
    }

    fun computeAll(candles: List<Candle>): TechnicalIndicators {
        val closes = candles.map { it.close }
        val rsi14 = calculateRsi(closes, 14)
        val macd = calculateMacd(closes)
        val ema9 = calculateEma(closes, 9)
        val ema20 = calculateEma(closes, 20)
        val ema50 = calculateEma(closes, 50)
        val ema200 = calculateEma(closes, 200)
        val sma20 = calculateSma(closes, 20)
        val sma50 = calculateSma(closes, 50)
        val vwap = calculateVwap(candles)
        val bb = calculateBollingerBands(closes, 20, 2.0)
        val atr14 = calculateAtr(candles, 14)
        val supertrend = calculateSupertrendBias(candles)
        val adx14 = calculateAdx(candles, 14)
        val stochRsi = calculateStochRsi(closes, 14)
        val fib = calculateFibonacciLevels(candles)
        val structure = analyzeMarketStructure(candles)

        val avgVol = if (candles.size >= 20) {
            candles.takeLast(20).map { it.volume.toDouble() }.average()
        } else null
        val volRatio = if (avgVol != null && avgVol > 0 && candles.isNotEmpty()) {
            candles.last().volume / avgVol
        } else null

        val (supports, resistances) = detectSupportResistance(candles)
        val patterns = detectCandlestickPatterns(candles)

        var score = 0
        val lastClose = closes.lastOrNull() ?: 0.0
        if (ema9 != null && ema20 != null) {
            score += if (ema9 > ema20) 20 else -20
        }
        if (ema20 != null && lastClose > 0.0) {
            score += if (lastClose > ema20) 15 else -15
        }
        if (macd != null) {
            score += if (macd.histogram > 0) 20 else -20
        }
        if (rsi14 != null) {
            when {
                rsi14 in 55.0..70.0 -> score += 15
                rsi14 in 30.0..45.0 -> score -= 15
                rsi14 > 75.0 -> score -= 5
                rsi14 < 25.0 -> score += 5
            }
        }
        if (vwap != null && lastClose > 0.0) {
            score += if (lastClose >= vwap) 15 else -15
        }
        if (supertrend == "Bullish") score += 10 else if (supertrend == "Bearish") score -= 10

        val bias = when {
            score >= 20 -> TrendBias.BULLISH
            score <= -20 -> TrendBias.BEARISH
            else -> TrendBias.NEUTRAL
        }
        val strength = min(100, abs(score) + 10)

        return TechnicalIndicators(
            rsi14 = rsi14,
            macd = macd,
            ema9 = ema9,
            ema20 = ema20,
            ema50 = ema50,
            ema200 = ema200,
            sma20 = sma20,
            sma50 = sma50,
            vwap = vwap,
            bollinger = bb,
            atr14 = atr14,
            avgVolume20 = avgVol,
            volumeRatio = volRatio,
            supportLevels = supports,
            resistanceLevels = resistances,
            trendBias = bias,
            trendStrength = strength,
            detectedPatterns = patterns,
            supertrendBias = supertrend,
            adx14 = adx14,
            stochRsiK = stochRsi,
            fibonacciLevels = fib,
            marketStructureSummary = structure.summary,
            liquiditySweepNote = structure.liquiditySweepNote,
            breakoutStatus = structure.breakoutStatus
        )
    }

    fun buildTradeSetup(
        candles: List<Candle>,
        indicators: TechnicalIndicators,
        freshness: DataFreshness
    ): TradeSetup {
        if (freshness == DataFreshness.MISSING || freshness == DataFreshness.STALE || freshness == DataFreshness.DELAYED || candles.size < 20) {
            return TradeSetup(
                bias = TrendBias.NEUTRAL,
                buyingPrice = 0.0,
                entryZoneLow = 0.0,
                entryZoneHigh = 0.0,
                stopLoss = 0.0,
                target1 = 0.0,
                target2 = 0.0,
                stopLossPoints = 0.0,
                targetPoints = 0.0,
                stopLossPercent = 0.0,
                targetPercent = 0.0,
                riskRewardRatio = 0.0,
                trendStrength = 0,
                confirmations = emptyList(),
                invalidationCondition = "WAIT — Signal disabled: market data is ${freshness.label} or insufficient candles.",
                isDataReliable = false,
                reliabilityNote = "No trade setup generated. Market data must be fresh and complete."
            )
        }

        val lastPrice = candles.last().close
        val atr = indicators.atr14 ?: (lastPrice * 0.008)
        val confirmations = mutableListOf<String>()

        if (indicators.ema9 != null && indicators.ema20 != null) {
            if (indicators.ema9 > indicators.ema20) confirmations.add("EMA 9 > EMA 20")
            else confirmations.add("EMA 9 < EMA 20")
        }
        indicators.rsi14?.let { confirmations.add("RSI(14) = ${"%.2f".format(it)}") }
        indicators.macd?.let {
            confirmations.add(if (it.histogram >= 0) "MACD Hist +${"%.2f".format(it.histogram)}" else "MACD Hist ${"%.2f".format(it.histogram)}")
        }
        indicators.vwap?.let {
            confirmations.add(if (lastPrice >= it) "Price >= VWAP" else "Price < VWAP")
        }
        indicators.supertrendBias?.let { confirmations.add("Supertrend: $it") }
        indicators.adx14?.let { confirmations.add("ADX(14) = ${"%.1f".format(it)}") }
        indicators.volumeRatio?.let {
            if (it >= 1.2) confirmations.add("Volume Surge (${"%.2f".format(it)}x avg)")
        }

        val rsi = indicators.rsi14
        val overboughtConflict = indicators.trendBias == TrendBias.BULLISH && rsi != null && rsi > 78.0
        val oversoldConflict = indicators.trendBias == TrendBias.BEARISH && rsi != null && rsi < 22.0
        val weakTrend = indicators.trendStrength < 35

        if (indicators.trendBias == TrendBias.NEUTRAL || weakTrend || overboughtConflict || oversoldConflict) {
            val reason = when {
                overboughtConflict -> "RSI(14) is overbought (${"%.1f".format(rsi)}) — avoiding chase entry."
                oversoldConflict -> "RSI(14) is oversold (${"%.1f".format(rsi)}) — avoiding short at bottom."
                weakTrend -> "Trend strength (${indicators.trendStrength}%) is below 35% threshold."
                else -> "Mixed indicators — wait for clear EMA/MACD/VWAP alignment."
            }
            return TradeSetup(
                bias = TrendBias.NEUTRAL,
                buyingPrice = lastPrice,
                entryZoneLow = lastPrice,
                entryZoneHigh = lastPrice,
                stopLoss = 0.0,
                target1 = 0.0,
                target2 = 0.0,
                stopLossPoints = 0.0,
                targetPoints = 0.0,
                stopLossPercent = 0.0,
                targetPercent = 0.0,
                riskRewardRatio = 2.0,
                trendStrength = indicators.trendStrength,
                confirmations = confirmations,
                invalidationCondition = "NO-TRADE / WAIT: $reason",
                isDataReliable = true,
                reliabilityNote = if (freshness == DataFreshness.DEMO) {
                    "DEMO MODE: Strict quality filter held trade to protect capital."
                } else {
                    "Strict quality filter active (${freshness.label}): NO-TRADE until clean confirmation."
                }
            )
        }

        val slPoints = (atr * 1.2).coerceIn(lastPrice * 0.004, lastPrice * 0.015)
        val targetPts = slPoints * 2.0
        val slPct = (slPoints / lastPrice) * 100.0
        val targetPct = slPct * 2.0

        val dataNote = if (freshness == DataFreshness.DEMO) {
            "Simulated DEMO data — educational analysis only, not live exchange prices."
        } else {
            "Verified from ${freshness.label} candles with strict 1:2 Risk-Reward."
        }

        return when (indicators.trendBias) {
            TrendBias.BULLISH -> {
                val sl = lastPrice - slPoints
                val t1 = lastPrice + slPoints
                val t2 = lastPrice + targetPts
                TradeSetup(
                    bias = TrendBias.BULLISH,
                    buyingPrice = lastPrice,
                    entryZoneLow = lastPrice - slPoints * 0.25,
                    entryZoneHigh = lastPrice + slPoints * 0.15,
                    stopLoss = sl,
                    target1 = t1,
                    target2 = t2,
                    stopLossPoints = slPoints,
                    targetPoints = targetPts,
                    stopLossPercent = slPct,
                    targetPercent = targetPct,
                    riskRewardRatio = 2.0,
                    trendStrength = indicators.trendStrength,
                    confirmations = confirmations,
                    invalidationCondition = "Exit if candle closes below SL ₹${"%.2f".format(sl)} (-${"%.2f".format(slPct)}%).",
                    isDataReliable = true,
                    reliabilityNote = dataNote
                )
            }
            TrendBias.BEARISH -> {
                val sl = lastPrice + slPoints
                val t1 = lastPrice - slPoints
                val t2 = lastPrice - targetPts
                TradeSetup(
                    bias = TrendBias.BEARISH,
                    buyingPrice = lastPrice,
                    entryZoneLow = lastPrice - slPoints * 0.15,
                    entryZoneHigh = lastPrice + slPoints * 0.25,
                    stopLoss = sl,
                    target1 = t1,
                    target2 = t2,
                    stopLossPoints = slPoints,
                    targetPoints = targetPts,
                    stopLossPercent = slPct,
                    targetPercent = targetPct,
                    riskRewardRatio = 2.0,
                    trendStrength = indicators.trendStrength,
                    confirmations = confirmations,
                    invalidationCondition = "Exit if candle closes above SL ₹${"%.2f".format(sl)} (+${"%.2f".format(slPct)}%).",
                    isDataReliable = true,
                    reliabilityNote = dataNote
                )
            }
            TrendBias.NEUTRAL -> error("Unreachable")
        }
    }
}
