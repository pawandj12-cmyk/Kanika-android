package com.kanika.ai

import com.kanika.ai.ai.AiConsensusValidator
import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.DataFreshness
import com.kanika.ai.domain.model.Exchange
import com.kanika.ai.domain.model.FinalTradeAction
import com.kanika.ai.domain.model.MarketQuote
import com.kanika.ai.domain.model.MarketSnapshot
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.domain.model.Timeframe
import com.kanika.ai.domain.model.TrendBias
import com.kanika.ai.indicators.IndicatorEngine
import com.kanika.ai.network.AiApiService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiAiAndConsensusTest {

    private val apiService = AiApiService()

    private fun buildSampleBullishSnapshot(snapId: String = "SNAP-TEST01"): MarketSnapshot {
        val sym = StockSymbol("Reliance Industries", "RELIANCE", "500325", Exchange.NSE)
        val candles = (0 until 40).map { i ->
            val p = 2900.0 + i * 2.0
            Candle(1700000000000L + i * 60_000L, p, p + 4.0, p - 2.0, p + 3.0, 100_000L)
        }
        val quote = MarketQuote(sym, 2981.0, 2900.0, 2900.0, 2985.0, 2898.0, 4_000_000L, 1700002400000L, "Upstox Live", false, DataFreshness.LIVE)
        val ind = IndicatorEngine.computeAll(candles)
        val setup = IndicatorEngine.buildTradeSetup(candles, ind, DataFreshness.LIVE)
        return MarketSnapshot(quote, Timeframe.M5, candles, ind, setup, snapshotId = snapId)
    }

    @Test
    fun `openai and qwen response parser extracts text, token usage, and estimated cost`() {
        val mockOpenAiJson = """
            {
              "choices": [{"message": {"content": "{\"symbol\":\"RELIANCE\",\"trend\":\"BULLISH\"}"}}],
              "usage": {"prompt_tokens": 500, "completion_tokens": 120}
            }
        """.trimIndent()

        val parsed = apiService.parseOpenAiResponse(mockOpenAiJson, 200L, AiProvider.OPENAI, "gpt-4o-mini")
        assertTrue(parsed.text.contains("RELIANCE"))
        assertEquals(500, parsed.promptTokens)
        assertEquals(120, parsed.completionTokens)
        assertTrue(parsed.estimatedCostUsd > 0.0)
    }

    @Test
    fun `gemini response parser extracts text and usageMetadata token counts`() {
        val mockGeminiJson = """
            {
              "candidates": [{"content": {"parts": [{"text": "{\"symbol\":\"NIFTY 50\",\"trend\":\"NEUTRAL\"}"}]}}],
              "usageMetadata": {"promptTokenCount": 400, "candidatesTokenCount": 80}
            }
        """.trimIndent()

        val parsed = apiService.parseGeminiResponse(mockGeminiJson, 150L, "gemini-2.5-flash")
        assertTrue(parsed.text.contains("NIFTY 50"))
        assertEquals(400, parsed.promptTokens)
        assertEquals(80, parsed.completionTokens)
        assertTrue(parsed.estimatedCostUsd > 0.0)
    }

    @Test
    fun `openrouter free tier models report zero estimated cost`() {
        val cost = apiService.estimateCostUsd(
            AiProvider.OPENROUTER,
            "meta-llama/llama-3.3-70b-instruct:free",
            1000,
            500
        )
        assertEquals(0.0, cost, 0.0)
    }

    @Test
    fun `hallucination validator rejects wrong snapshot_id, wrong symbol, and extreme SL`() {
        val snap = buildSampleBullishSnapshot("SNAP-TEST01")
        val badJson = """
            {"symbol":"TCS","snapshot_id":"SNAP-WRONG","trend":"BULLISH","stop_loss":1000.0,"target_1":3050.0,"confidence":85}
        """.trimIndent()

        val verdict = AiConsensusValidator.parseAndValidateAdapterJson("AI 1 • ChatGPT", badJson, snap)
        assertFalse(verdict.isLiveAiSuccess)
        assertTrue(verdict.hallucinationFlags.size >= 3)
        assertEquals(TrendBias.NEUTRAL, verdict.bias)
    }

    @Test
    fun `consensus isolates fallbacks and requires real AI responses`() {
        val snap = buildSampleBullishSnapshot("SNAP-TEST02")
        val settings = AppSettings()

        // Case 1: 0/3 live AIs succeeded -> Consensus unavailable & WAIT
        val u1 = AiConsensusValidator.buildUnavailableVerdict("AI 1 • ChatGPT", snap, "No key")
        val u2 = AiConsensusValidator.buildUnavailableVerdict("AI 2 • Gemini", snap, "No key")
        val u3 = AiConsensusValidator.buildUnavailableVerdict("AI 3 • Qwen", snap, "No key")
        val zeroReport = AiConsensusValidator.buildConsensusReport(snap, settings, u1, u2, u3)
        assertFalse(zeroReport.isConsensusAvailable)
        assertEquals(0, zeroReport.participatingAiCount)
        assertEquals(FinalTradeAction.WAIT, zeroReport.finalReport.action)

        // Case 2: 2/3 live AIs agree BULLISH, 1 unavailable -> Partial Consensus (2/3)
        val validJson = """
            {"symbol":"RELIANCE","snapshot_id":"SNAP-TEST02","trend":"BULLISH","stop_loss":2960.0,"target_1":3020.0,"confidence":75,"opinionSummary":"Bullish alignment"}
        """.trimIndent()
        val v1 = AiConsensusValidator.parseAndValidateAdapterJson("AI 1 • ChatGPT", validJson, snap)
        val v2 = AiConsensusValidator.parseAndValidateAdapterJson("AI 2 • Gemini", validJson, snap)
        val partialReport = AiConsensusValidator.buildConsensusReport(snap, settings, v1, v2, u3)
        assertTrue(partialReport.isConsensusAvailable)
        assertEquals(2, partialReport.participatingAiCount)
        assertEquals(TrendBias.BULLISH, partialReport.consensusBias)
        assertTrue(partialReport.disagreements.any { it.contains("Partial AI Consensus (2/3") })
    }
}
