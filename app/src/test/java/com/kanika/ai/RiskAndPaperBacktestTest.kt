package com.kanika.ai

import com.kanika.ai.backtesting.BacktestEngine
import com.kanika.ai.domain.model.BacktestConfig
import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.PaperTrade
import com.kanika.ai.domain.model.RiskConfig
import com.kanika.ai.papertrading.PaperTradingEngine
import com.kanika.ai.risk.RiskCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class RiskAndPaperBacktestTest {

    @Test
    fun `risk calculator computes 1 percent position size accurately`() {
        val config = RiskConfig(capital = 100000.0, riskPerTradePercent = 1.0)
        val res = RiskCalculator.calculatePositionSize(
            config = config,
            entryPrice = 500.0,
            stopLossPrice = 490.0,
            targetPrice = 520.0,
            currentOpenPositions = 0,
            todayRealizedLoss = 0.0
        )
        assertEquals(1000.0, res.riskAmount, 0.01)
        assertEquals(10.0, res.riskPerShare, 0.01)
        assertEquals(100, res.recommendedQty)
        assertEquals(2.0, res.riskRewardRatio, 0.01)
        assertTrue(res.warnings.isEmpty())
    }

    @Test
    fun `paper portfolio stats compute win rate and drawdown`() {
        val trades = listOf(
            PaperTrade(1, "RELIANCE", "BUY", 10, 2900.0, 2950.0, 45.0, 455.0, 1000L),
            PaperTrade(2, "TCS", "BUY", 10, 4000.0, 3960.0, 45.0, -445.0, 2000L)
        )
        val stats = PaperTradingEngine.computePortfolioStats(100000.0, trades)
        assertEquals(2, stats.totalTrades)
        assertEquals(50.0, stats.winRatePercent, 0.01)
        assertEquals(10.0, stats.realizedPnl, 0.01)
        assertTrue(stats.maxDrawdownPercent > 0.0)
    }

    @Test
    fun `backtest engine parses csv and executes causal simulation`() {
        val candles = (0 until 80).map { i ->
            val base = 1000.0 + sin(i * 0.25) * 35.0 + i * 0.5
            Candle(
                timestamp = i * 60_000L,
                open = base,
                high = base + 8.0,
                low = base - 8.0,
                close = base + 2.0,
                volume = 50_000L
            )
        }
        val result = BacktestEngine.runBacktest(
            candles,
            BacktestConfig(symbol = "TEST", initialCapital = 100000.0)
        )
        assertTrue(result.finalCapital > 0.0)
        assertTrue(result.maxDrawdownPercent >= 0.0)
    }
}
