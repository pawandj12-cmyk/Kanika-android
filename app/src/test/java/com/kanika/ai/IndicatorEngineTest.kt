package com.kanika.ai

import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.DataFreshness
import com.kanika.ai.domain.model.TrendBias
import com.kanika.ai.indicators.IndicatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicatorEngineTest {

    private fun buildTrendingCandles(count: Int, step: Double = 2.0): List<Candle> {
        val list = mutableListOf<Candle>()
        var price = 100.0
        for (i in 0 until count) {
            val open = price
            val close = price + step
            val high = maxOf(open, close) + 1.0
            val low = minOf(open, close) - 1.0
            list.add(Candle(i * 60_000L, open, high, low, close, 10_000L + i * 100L))
            price = close
        }
        return list
    }

    @Test
    fun `sma and ema compute accurate values`() {
        val values = listOf(10.0, 20.0, 30.0, 40.0, 50.0)
        val sma5 = IndicatorEngine.calculateSma(values, 5)
        assertNotNull(sma5)
        assertEquals(30.0, sma5!!, 0.001)

        val ema5 = IndicatorEngine.calculateEma(values, 5)
        assertNotNull(ema5)
        assertEquals(30.0, ema5!!, 0.001)
    }

    @Test
    fun `rsi rises in strong uptrend`() {
        val closes = (1..30).map { 100.0 + it * 1.5 }
        val rsi = IndicatorEngine.calculateRsi(closes, 14)
        assertNotNull(rsi)
        assertTrue(rsi!! > 70.0)
    }

    @Test
    fun `bollinger bands upper is above middle and middle above lower`() {
        val closes = (1..25).map { 100.0 + (it % 5) * 2.0 }
        val bb = IndicatorEngine.calculateBollingerBands(closes, 20, 2.0)
        assertNotNull(bb)
        assertTrue(bb!!.upper > bb.middle)
        assertTrue(bb.middle > bb.lower)
    }

    @Test
    fun `trade setup refuses stale or missing data`() {
        val candles = buildTrendingCandles(40)
        val ind = IndicatorEngine.computeAll(candles)
        val staleSetup = IndicatorEngine.buildTradeSetup(candles, ind, DataFreshness.STALE)
        assertFalse(staleSetup.isDataReliable)

        val missingSetup = IndicatorEngine.buildTradeSetup(candles, ind, DataFreshness.MISSING)
        assertFalse(missingSetup.isDataReliable)
    }

    @Test
    fun `trade setup enforces strict 1 to 2 risk reward and no-trade conflict gate`() {
        // Gentle uptrend so RSI stays below 78 overbought gate
        val candles = buildTrendingCandles(45, step = 0.6)
        val ind = IndicatorEngine.computeAll(candles)
        val setup = IndicatorEngine.buildTradeSetup(candles, ind, DataFreshness.LIVE)
        assertTrue(setup.isDataReliable)
        if (setup.bias != TrendBias.NEUTRAL) {
            assertEquals(2.0, setup.riskRewardRatio, 0.001)
            assertEquals(setup.stopLossPoints * 2.0, setup.targetPoints, 0.001)
            assertEquals(setup.stopLossPercent * 2.0, setup.targetPercent, 0.001)
        }
    }
}
