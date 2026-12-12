package com.kanika.ai.ai

import com.google.gson.JsonParser
import com.kanika.ai.domain.model.AiAdapterVerdict
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.FinalTradeAction
import com.kanika.ai.domain.model.FinalTradeReport
import com.kanika.ai.domain.model.MarketSnapshot
import com.kanika.ai.domain.model.MultiAiAnalysisReport
import com.kanika.ai.domain.model.TrendBias
import kotlin.math.abs

object AiConsensusValidator {

    fun parseAndValidateAdapterJson(
        roleTitle: String,
        raw: String,
        snapshot: MarketSnapshot,
        promptTokens: Int = 0,
        completionTokens: Int = 0,
        costUsd: Double = 0.0
    ): AiAdapterVerdict {
        return runCatching {
            val cleaned = raw.substringAfter("{").let { "{$it" }.substringBeforeLast("}").let { "$it}" }
            val obj = JsonParser.parseString(cleaned).asJsonObject
            val flags = mutableListOf<String>()

            val returnedSnapId = obj.get("snapshot_id")?.asString?.trim().orEmpty()
            if (returnedSnapId.isNotBlank() && returnedSnapId != snapshot.snapshotId) {
                flags.add("Snapshot ID mismatch (expected ${snapshot.snapshotId}, got $returnedSnapId)")
            }
            val returnedSym = obj.get("symbol")?.asString?.trim().orEmpty()
            if (returnedSym.isNotBlank() && !returnedSym.equals(snapshot.quote.symbol.nseSymbol, ignoreCase = true)) {
                flags.add("Symbol mismatch (expected ${snapshot.quote.symbol.nseSymbol}, got $returnedSym)")
            }

            val biasStr = (obj.get("trend")?.asString ?: obj.get("bias")?.asString ?: "NEUTRAL").uppercase()
            val bias = runCatching { TrendBias.valueOf(biasStr) }.getOrDefault(TrendBias.NEUTRAL)
            val conf = obj.get("confidence")?.asInt?.coerceIn(0, 100) ?: 50

            val sl = obj.get("stop_loss")?.asDouble ?: 0.0
            val t1 = obj.get("target_1")?.asDouble ?: 0.0
            val t2 = obj.get("target_2")?.asDouble ?: 0.0
            val curPrice = snapshot.quote.currentPrice
            if (curPrice > 0.0) {
                if (sl > 0.0 && abs(sl - curPrice) / curPrice > 0.25) {
                    flags.add("Stop Loss ₹$sl deviates >25% from snapshot price ₹$curPrice")
                }
                if (t1 > 0.0 && abs(t1 - curPrice) / curPrice > 0.25) {
                    flags.add("Target 1 ₹$t1 deviates >25% from snapshot price ₹$curPrice")
                }
            }

            val bullish = obj.getAsJsonArray("bullish_reasons")?.map { it.asString } ?: emptyList()
            val bearish = obj.getAsJsonArray("bearish_reasons")?.map { it.asString } ?: emptyList()
            val supporting = obj.getAsJsonArray("supporting_indicators")?.map { it.asString } ?: emptyList()
            val opposing = obj.getAsJsonArray("opposing_indicators")?.map { it.asString } ?: emptyList()
            val risks = obj.getAsJsonArray("risksAndWarnings")?.map { it.asString }
                ?: listOfNotNull(obj.get("risk_warning")?.asString)
            val summary = obj.get("opinionSummary")?.asString
                ?: "Trend=$biasStr, Confidence=$conf%"

            AiAdapterVerdict(
                adapterName = roleTitle,
                bias = if (flags.isEmpty()) bias else TrendBias.NEUTRAL,
                confidence = if (flags.isEmpty()) conf else 0,
                keyFacts = bullish + bearish,
                calculatedObservations = supporting + opposing,
                risksAndWarnings = risks + flags,
                opinionSummary = if (flags.isEmpty()) summary else "Rejected due to validation error: ${flags.first()}",
                rawJson = cleaned,
                usedFallbackLocal = false,
                snapshotId = returnedSnapId.ifBlank { snapshot.snapshotId },
                entryZone = obj.get("entry_zone")?.asString.orEmpty(),
                stopLoss = sl,
                target1 = t1,
                target2 = t2,
                promptTokens = promptTokens,
                completionTokens = completionTokens,
                estimatedCostUsd = costUsd,
                isLiveAiSuccess = flags.isEmpty(),
                hallucinationFlags = flags
            )
        }.getOrElse { err ->
            buildUnavailableVerdict(roleTitle, snapshot, "Invalid JSON schema from AI: ${err.message}")
        }
    }

    fun buildUnavailableVerdict(
        roleTitle: String,
        snapshot: MarketSnapshot,
        reason: String
    ): AiAdapterVerdict {
        return AiAdapterVerdict(
            adapterName = roleTitle,
            bias = TrendBias.NEUTRAL,
            confidence = 0,
            keyFacts = listOf("Status: Unavailable ($reason)"),
            calculatedObservations = emptyList(),
            risksAndWarnings = listOf("Excluded from live AI consensus."),
            opinionSummary = "$roleTitle unavailable: $reason",
            rawJson = "{}",
            usedFallbackLocal = true,
            snapshotId = snapshot.snapshotId,
            isLiveAiSuccess = false
        )
    }

    fun buildConsensusReport(
        snapshot: MarketSnapshot,
        settings: AppSettings,
        a1: AiAdapterVerdict,
        a2: AiAdapterVerdict,
        a3: AiAdapterVerdict
    ): MultiAiAnalysisReport {
        val allVerdicts = listOf(a1, a2, a3)
        val liveValid = allVerdicts.filter { it.isLiveAiSuccess && it.hallucinationFlags.isEmpty() }
        val participatingCount = liveValid.size
        val isConsensusAvailable = participatingCount > 0

        val counts = liveValid.map { it.bias }.groupingBy { it }.eachCount()
        val consensus = if (isConsensusAvailable) {
            counts.maxByOrNull { it.value }?.key ?: TrendBias.NEUTRAL
        } else {
            TrendBias.NEUTRAL
        }
        val topVoteCount = if (isConsensusAvailable) (counts[consensus] ?: 0) else 0

        val contradictions = mutableListOf<String>()
        if (participatingCount == 0) {
            contradictions.add("0/3 live AI providers succeeded. Real AI consensus unavailable.")
        } else if (participatingCount < 3) {
            contradictions.add("Partial AI Consensus ($participatingCount/3 live providers succeeded).")
        }
        if (liveValid.map { it.bias }.distinct().size > 1) {
            contradictions.add(
                "AI conflict: " + liveValid.joinToString(", ") { "${it.adapterName}=${it.bias.label}" }
            )
        }
        allVerdicts.flatMap { it.hallucinationFlags }.forEach { flag ->
            contradictions.add("Hallucination Rejected: $flag")
        }

        if (!snapshot.tradeSetup.isDataReliable || snapshot.tradeSetup.bias == TrendBias.NEUTRAL) {
            contradictions.add(snapshot.tradeSetup.invalidationCondition)
        }
        val pcr = snapshot.fno?.pcr
        if (pcr != null && isConsensusAvailable) {
            if (consensus == TrendBias.BULLISH && pcr < 0.85) {
                contradictions.add("F&O PCR (${"%.2f".format(pcr)}) indicates call resistance despite Bullish bias.")
            } else if (consensus == TrendBias.BEARISH && pcr > 1.25) {
                contradictions.add("F&O PCR (${"%.2f".format(pcr)}) indicates strong put support despite Bearish bias.")
            }
        }
        if (snapshot.quote.isDemo) {
            contradictions.add("DEMO MODE active — simulated feed, not live exchange prices.")
        }

        val setup = snapshot.tradeSetup
        val requiredVotes = if (participatingCount >= 2) 2 else 1
        val action = when {
            !isConsensusAvailable || !setup.isDataReliable || setup.bias == TrendBias.NEUTRAL -> FinalTradeAction.WAIT
            topVoteCount >= requiredVotes && consensus == TrendBias.BULLISH && setup.bias == TrendBias.BULLISH -> FinalTradeAction.BUY
            topVoteCount >= requiredVotes && consensus == TrendBias.BEARISH && setup.bias == TrendBias.BEARISH -> FinalTradeAction.SELL
            else -> FinalTradeAction.WAIT
        }

        val avgConf = if (liveValid.isNotEmpty()) {
            liveValid.map { it.confidence }.average().toInt()
        } else 0

        val probability = when (action) {
            FinalTradeAction.WAIT -> minOf(45, avgConf)
            FinalTradeAction.BUY, FinalTradeAction.SELL -> {
                val agreementBonus = if (topVoteCount == 3) 10 else 0
                val penalty = if (contradictions.any { !it.contains("DEMO") && !it.contains("Partial") }) 10 else 0
                (avgConf + agreementBonus - penalty).coerceIn(30, 88)
            }
        }

        val riskSummary = if (action == FinalTradeAction.WAIT) {
            "Capital protection active: 0% deployed until verified AI + technical alignment."
        } else {
            "Max Risk ${"%.1f".format(settings.riskConfig.riskPerTradePercent)}% capital | SL ${"%.2f".format(setup.stopLossPercent)}% vs Target ${"%.2f".format(setup.targetPercent)}% (1:2 R:R)"
        }

        val consensusSummary = when {
            !isConsensusAvailable ->
                "Consensus unavailable: 0/3 live AI providers responded (configure ChatGPT, Gemini, or Qwen keys in Settings). Holding WAIT."
            action == FinalTradeAction.WAIT ->
                "Consensus Engine ($participatingCount/3 live AI) held trade (WAIT): ${contradictions.firstOrNull() ?: "Insufficient alignment."}"
            else ->
                "Consensus Engine: $topVoteCount/$participatingCount live AI models agree on ${action.label} (Confidence $probability%)."
        }

        val finalReport = FinalTradeReport(
            action = action,
            entryPrice = setup.buyingPrice,
            targetPrice = setup.target2,
            stopLossPrice = setup.stopLoss,
            stopLossPoints = setup.stopLossPoints,
            targetPoints = setup.targetPoints,
            probabilityPercent = probability,
            riskSummary = riskSummary,
            contradictions = contradictions,
            consensusSummary = consensusSummary
        )

        val facts = listOf(
            "Snapshot ID: ${snapshot.snapshotId}",
            "Symbol: ${snapshot.quote.symbol.nseSymbol} (${snapshot.quote.symbol.exchange.code})",
            "Price: ₹${"%.2f".format(snapshot.quote.currentPrice)} | Change: ${"%.2f".format(snapshot.quote.changePercent)}%",
            "Data Source: ${snapshot.quote.source} (${snapshot.quote.freshness.label})",
            "Snapshot Time: ${snapshot.snapshotTimestamp}"
        )
        val calculations = listOfNotNull(
            snapshot.indicators.rsi14?.let { "RSI(14): ${"%.2f".format(it)}" },
            snapshot.indicators.ema9?.let { "EMA 9: ${"%.2f".format(it)}" },
            snapshot.indicators.ema20?.let { "EMA 20: ${"%.2f".format(it)}" },
            snapshot.indicators.vwap?.let { "VWAP: ${"%.2f".format(it)}" },
            snapshot.indicators.atr14?.let { "ATR(14): ${"%.2f".format(it)}" },
            snapshot.indicators.supertrendBias?.let { "Supertrend: $it" },
            snapshot.indicators.adx14?.let { "ADX(14): ${"%.1f".format(it)}" },
            "Structure: ${snapshot.indicators.marketStructureSummary}"
        )
        val opinions = listOf(a1.opinionSummary, a2.opinionSummary, a3.opinionSummary)

        return MultiAiAnalysisReport(
            symbol = snapshot.quote.symbol.nseSymbol,
            snapshotTimestamp = snapshot.snapshotTimestamp,
            adapter1 = a1,
            adapter2 = a2,
            adapter3 = a3,
            consensusBias = consensus,
            disagreements = contradictions,
            factsSection = facts,
            calculationsSection = calculations,
            opinionsSection = opinions,
            finalReport = finalReport,
            snapshotId = snapshot.snapshotId,
            participatingAiCount = participatingCount,
            isConsensusAvailable = isConsensusAvailable
        )
    }
}
