package com.kanika.ai

import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.DataFreshness
import com.kanika.ai.domain.model.Exchange
import com.kanika.ai.domain.model.MarketStatus
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.domain.model.Timeframe
import com.kanika.ai.domain.model.TrendBias
import com.kanika.ai.indicators.IndicatorEngine
import com.kanika.ai.market.CandleAggregator
import com.kanika.ai.market.DataIntegrityMonitor
import com.kanika.ai.market.MarketSessionValidator
import com.kanika.ai.market.UpstoxAnalyticsMarketProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class MarketDataAndIntegrityTest {

    private val istZone = ZoneId.of("Asia/Kolkata")

    private fun istMillis(year: Int, month: Int, day: Int, hour: Int, min: Int): Long =
        ZonedDateTime.of(year, month, day, hour, min, 0, 0, istZone).toInstant().toEpochMilli()

    @Test
    fun `candle aggregator aggregates 1m candles into 5m and 15m aligned to 0915 IST`() {
        val baseTs = istMillis(2026, 12, 11, 9, 15)
        val oneMin = (0 until 15).map { i ->
            val p = 100.0 + i
            Candle(
                timestamp = baseTs + i * 60_000L,
                open = p,
                high = p + 2.0,
                low = p - 1.0,
                close = p + 0.5,
                volume = 1000L
            )
        }

        val m5 = CandleAggregator.aggregate(oneMin, Timeframe.M5)
        assertEquals(3, m5.size)
        assertEquals(baseTs, m5[0].timestamp)
        assertEquals(100.0, m5[0].open, 0.001)
        assertEquals(106.0, m5[0].high, 0.001)
        assertEquals(99.0, m5[0].low, 0.001)
        assertEquals(104.5, m5[0].close, 0.001)
        assertEquals(5000L, m5[0].volume)

        val m15 = CandleAggregator.aggregate(oneMin, Timeframe.M15)
        assertEquals(1, m15.size)
        assertEquals(15000L, m15[0].volume)
    }

    @Test
    fun `exchange ISO-8601 timestamp with +0530 offset parses accurately`() {
        val parsed = CandleAggregator.parseExchangeTimestampMs("2026-12-11T09:15:00+05:30")
        assertNotNull(parsed)
        assertEquals(istMillis(2026, 12, 11, 9, 15), parsed!!)
    }

    @Test
    fun `upstox mock quote and candle JSON parsing preserves real exchange timestamp and staleness`() {
        val provider = UpstoxAnalyticsMarketProvider("https://api.upstox.com/v2", "mock-token")
        val sym = StockSymbol("Reliance Industries", "RELIANCE", "500325", Exchange.NSE, upstoxInstrumentKey = "NSE_EQ|INE002A01018")
        val tradeTs = istMillis(2026, 12, 11, 10, 0)
        val nowTenMinLater = istMillis(2026, 12, 11, 10, 10) // market open, 10 min stale

        val quoteJson = """
            {
              "status": "success",
              "data": {
                "NSE_EQ:RELIANCE": {
                  "last_price": 2955.5,
                  "volume": 1200000,
                  "last_trade_time": "$tradeTs",
                  "ohlc": {"open": 2940.0, "high": 2965.0, "low": 2935.0, "close": 2930.0}
                }
              }
            }
        """.trimIndent()

        val quote = provider.parseQuoteJson(quoteJson, sym, nowMs = nowTenMinLater)
        assertEquals(2955.5, quote.currentPrice, 0.001)
        assertEquals(tradeTs, quote.timestamp)
        assertEquals(DataFreshness.STALE, quote.freshness)
        assertFalse(quote.isDemo)

        val candleJson = """
            {
              "status": "success",
              "data": {
                "candles": [
                  ["2026-12-11T09:16:00+05:30", 2945.0, 2950.0, 2944.0, 2949.0, 50000, 0],
                  ["2026-12-11T09:15:00+05:30", 2940.0, 2946.0, 2939.0, 2945.0, 45000, 0]
                ]
              }
            }
        """.trimIndent()
        val parsedCandles = provider.parseCandlesJson(candleJson)
        assertEquals(2, parsedCandles.size)
    }

    @Test
    fun `market session validator detects open session, weekend, and exchange holidays`() {
        // Friday 2026-12-11 10:30 IST -> OPEN
        val openSession = MarketSessionValidator.evaluateSession(false, istMillis(2026, 12, 11, 10, 30))
        assertEquals(MarketStatus.OPEN, openSession.status)
        assertTrue(openSession.isTradingOpen)

        // Saturday 2026-12-12 10:30 IST -> CLOSED
        val weekend = MarketSessionValidator.evaluateSession(false, istMillis(2026, 12, 12, 10, 30))
        assertEquals(MarketStatus.CLOSED, weekend.status)
        assertFalse(weekend.isTradingOpen)

        // Republic Day 2026-01-26 10:30 IST -> HOLIDAY
        val holiday = MarketSessionValidator.evaluateSession(false, istMillis(2026, 1, 26, 10, 30))
        assertEquals(MarketStatus.CLOSED, holiday.status)
        assertTrue(holiday.isHoliday)
    }

    @Test
    fun `data integrity monitor flags duplicates, invalid OHLC, and stale live candles`() {
        val baseTs = istMillis(2026, 12, 11, 10, 0)
        val candles = (0 until 22).map { i ->
            Candle(baseTs + i * 60_000L, 100.0, 102.0, 99.0, 101.0, 1000L)
        }.toMutableList()
        // Inject duplicate timestamp and invalid OHLC (high < close)
        candles[5] = candles[4]
        candles[6] = Candle(candles[6].timestamp, 100.0, 98.0, 99.0, 105.0, 1000L)

        val check = DataIntegrityMonitor.validateCandles(
            candles = candles,
            timeframe = Timeframe.M1,
            reportedFreshness = DataFreshness.LIVE,
            nowMs = baseTs + 40 * 60_000L,
            checkSessionForStaleness = false
        )
        assertFalse(check.isValid)
        assertEquals(1, check.duplicateCount)
        assertEquals(1, check.invalidOhlcCount)
        assertEquals(DataFreshness.STALE, check.effectiveFreshness)
    }

    @Test
    fun `trade setup enforces WAIT on STALE, DELAYED, and MISSING data`() {
        val baseTs = istMillis(2026, 12, 11, 10, 0)
        val candles = (0 until 30).map { i ->
            Candle(baseTs + i * 60_000L, 100.0 + i, 102.0 + i, 99.0 + i, 101.0 + i, 5000L)
        }
        val indicators = IndicatorEngine.computeAll(candles)

        listOf(DataFreshness.STALE, DataFreshness.DELAYED, DataFreshness.MISSING).forEach { badFreshness ->
            val setup = IndicatorEngine.buildTradeSetup(candles, indicators, badFreshness)
            assertFalse("Expected isDataReliable=false for $badFreshness", setup.isDataReliable)
            assertEquals(TrendBias.NEUTRAL, setup.bias)
            assertTrue(setup.invalidationCondition.contains("WAIT"))
        }
    }
}
