package com.kanika.ai.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.kanika.ai.database.AiAuditDao
import com.kanika.ai.database.AiAuditLogEntity
import com.kanika.ai.database.FinancialAuditDao
import com.kanika.ai.database.FinancialAuditEntity
import com.kanika.ai.security.FinancialGuard
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import com.kanika.ai.domain.model.AiAdapterVerdict
import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.domain.model.AppLanguage
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.ChatMessage
import com.kanika.ai.domain.model.DataFreshness
import com.kanika.ai.domain.model.FinalTradeAction
import com.kanika.ai.domain.model.FinalTradeReport
import com.kanika.ai.domain.model.MarketSnapshot
import com.kanika.ai.domain.model.MultiAiAnalysisReport
import com.kanika.ai.domain.model.OperatingMode
import com.kanika.ai.domain.model.TrendBias
import com.kanika.ai.network.AiApiService
import com.kanika.ai.settings.SecureKeyStore
import com.kanika.ai.settings.SettingsDataStore
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs

data class AiReplyResult(
    val text: String,
    val providerUsed: String,
    val isError: Boolean = false
)

class AiOrchestrator(
    private val context: Context,
    private val apiService: AiApiService,
    private val keyStore: SecureKeyStore,
    private val settingsStore: SettingsDataStore,
    private val aiAuditDao: AiAuditDao? = null,
    private val financialAuditDao: FinancialAuditDao? = null
) {
    private val gson = Gson()


    private suspend fun checkFinancialAuthorization(
        provider: AiProvider,
        model: String,
        operatingMode: OperatingMode,
        actionName: String
    ): com.kanika.ai.security.FinancialCheckResult {
        val perms = settingsStore.financialPermissionsFlow.first()
        val ist = ZoneId.of("Asia/Kolkata")
        val todayStart = LocalDate.now(ist).atStartOfDay(ist).toInstant().toEpochMilli()
        val monthStart = LocalDate.now(ist).withDayOfMonth(1).atStartOfDay(ist).toInstant().toEpochMilli()
        val todaySpend = aiAuditDao?.getTotalCostSince(todayStart) ?: 0.0
        val monthSpend = aiAuditDao?.getTotalCostSince(monthStart) ?: 0.0
        val res = FinancialGuard.evaluateCloudAiRequest(
            operatingMode = operatingMode,
            permissions = perms,
            provider = provider,
            model = model,
            todaySpendUsd = todaySpend,
            monthSpendUsd = monthSpend
        )
        if (!res.allowed) {
            runCatching {
                financialAuditDao?.insertFinancialLog(
                    FinancialAuditEntity(
                        provider = provider.displayName,
                        requestedAction = actionName,
                        estimatedCostUsd = res.estimatedRequestCostUsd,
                        approvalStatus = "BLOCKED",
                        actualUsageNote = res.reason,
                        connectionStatus = "DENIED"
                    )
                )
            }
        }
        return res
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isAiConnected(settings: AppSettings): Boolean {
        if (settings.operatingMode == OperatingMode.FORCE_OFFLINE) return false
        return isNetworkAvailable() && keyStore.hasAiApiKey(settings.aiProvider)
    }

    suspend fun generateChatReply(
        prompt: String,
        history: List<ChatMessage>,
        settings: AppSettings
    ): AiReplyResult {
        val online = isNetworkAvailable()
        val hasKey = keyStore.hasAiApiKey(settings.aiProvider)

        when (settings.operatingMode) {
            OperatingMode.FORCE_OFFLINE -> {
                return AiReplyResult(
                    text = buildOfflineReply(prompt, settings.language, settings.localModelName),
                    providerUsed = "Local (${settings.localModelName})"
                )
            }
            OperatingMode.FORCE_ONLINE -> {
                if (!online) {
                    return AiReplyResult(
                        text = if (settings.language == AppLanguage.HINDI) {
                            "FORCE_ONLINE मोड सक्रिय है, लेकिन इंटरनेट कनेक्शन उपलब्ध नहीं है।"
                        } else {
                            "FORCE_ONLINE mode is active, but no internet connection is available."
                        },
                        providerUsed = "Network Error",
                        isError = true
                    )
                }
                if (!hasKey) {
                    return AiReplyResult(
                        text = if (settings.language == AppLanguage.HINDI) {
                            "${settings.aiProvider.displayName} की API Key सेट नहीं है। कृपया Settings में अपनी API Key दर्ज करें।"
                        } else {
                            "${settings.aiProvider.displayName} API key is missing. Configure your API key in Settings."
                        },
                        providerUsed = "Not Connected",
                        isError = true
                    )
                }
            }
            OperatingMode.AUTO -> {
                if (!online || !hasKey) {
                    return AiReplyResult(
                        text = buildOfflineReply(prompt, settings.language, settings.localModelName),
                        providerUsed = "Local Heuristic (${settings.localModelName})"
                    )
                }
            }
        }

        val langInstruction = if (settings.language == AppLanguage.HINDI) {
            "Respond clearly in Hindi (Devanagari) unless the user asks in English."
        } else {
            "Respond clearly and concisely in English unless the user asks in Hindi."
        }
        val sysPrompt = "You are KANIKA, a helpful Android AI & quantitative market-analysis assistant. " +
            "Never fabricate live stock prices or guarantee profits. $langInstruction"

        val finCheck = checkFinancialAuthorization(
            provider = settings.aiProvider,
            model = settings.aiModel,
            operatingMode = settings.operatingMode,
            actionName = "Chat Completion (${settings.aiModel})"
        )
        if (!finCheck.allowed) {
            return AiReplyResult(
                text = finCheck.reason,
                providerUsed = "Financial Guard (Blocked)",
                isError = true
            )
        }

        val msgHistory = history.takeLast(8).map { it.role to it.content } + ("user" to prompt)
        val result = apiService.sendChatCompletion(
            provider = settings.aiProvider,
            endpoint = settings.aiEndpoint,
            model = settings.aiModel,
            apiKey = keyStore.getAiApiKey(settings.aiProvider),
            systemPrompt = sysPrompt,
            messages = msgHistory
        )

        return result.fold(
            onSuccess = { resp ->
                settingsStore.addDataUsage(resp.bytesTransferred)
                logAudit(
                    provider = settings.aiProvider.displayName,
                    model = settings.aiModel,
                    snapshotId = "CHAT",
                    symbol = "-",
                    promptTokens = resp.promptTokens,
                    completionTokens = resp.completionTokens,
                    costUsd = resp.estimatedCostUsd,
                    status = "SUCCESS",
                    error = null
                )
                AiReplyResult(
                    text = resp.text,
                    providerUsed = "${settings.aiProvider.displayName} • ${settings.aiModel}"
                )
            },
            onFailure = { err ->
                logAudit(
                    provider = settings.aiProvider.displayName,
                    model = settings.aiModel,
                    snapshotId = "CHAT",
                    symbol = "-",
                    promptTokens = 0,
                    completionTokens = 0,
                    costUsd = 0.0,
                    status = "FAILED",
                    error = err.message
                )
                if (settings.operatingMode == OperatingMode.AUTO) {
                    AiReplyResult(
                        text = "Online API failed (${err.message}). Local heuristic response:\n\n" +
                            buildOfflineReply(prompt, settings.language, settings.localModelName),
                        providerUsed = "Local Heuristic Fallback"
                    )
                } else {
                    AiReplyResult(
                        text = "Error: ${err.message ?: "Request failed"}",
                        providerUsed = settings.aiProvider.displayName,
                        isError = true
                    )
                }
            }
        )
    }

    suspend fun analyzeChartScreenshot(
        base64Jpeg: String,
        userPrompt: String,
        settings: AppSettings
    ): AiReplyResult {
        if (settings.operatingMode == OperatingMode.FORCE_OFFLINE) {
            return AiReplyResult(
                text = if (settings.language == AppLanguage.HINDI) {
                    "AI Chart Vision के लिए ऑनलाइन मोड (AUTO या FORCE_ONLINE) और Vision-समर्थित API Key (Gemini / OpenAI / OpenRouter) आवश्यक है।"
                } else {
                    "AI Chart Vision requires online mode (AUTO or FORCE_ONLINE) and a Vision-capable API key (Gemini, OpenAI, or OpenRouter)."
                },
                providerUsed = "Offline Mode",
                isError = true
            )
        }
        if (!isNetworkAvailable() || !keyStore.hasAiApiKey(settings.aiProvider)) {
            return AiReplyResult(
                text = if (settings.language == AppLanguage.HINDI) {
                    "इंटरनेट या ${settings.aiProvider.displayName} API Key उपलब्ध नहीं है। Settings में जाकर API Key सेट करें।"
                } else {
                    "Internet or ${settings.aiProvider.displayName} API key is not configured. Please add your key in Settings."
                },
                providerUsed = "Vision Setup Required",
                isError = true
            )
        }

        val langNote = if (settings.language == AppLanguage.HINDI) {
            "Answer in simple Hindi (Devanagari)."
        } else {
            "Answer clearly in English."
        }
        val visionPrompt = """
            You are KANIKA Chart Vision. Analyze this stock/index chart screenshot strictly from what is visible in the image.
            Never invent hidden prices. Provide:
            1. Visible Trend & Structure (Bullish / Bearish / Sideways)
            2. Key Support & Resistance levels visible on the chart
            3. Candlestick / Chart Patterns visible
            4. Suggested Trade Plan with strict 1:2 Risk-Reward (Entry Zone, Stop Loss, Target) or NO-TRADE if unclear.
            User note: ${userPrompt.ifBlank { "Analyze this chart." }}
            $langNote
        """.trimIndent()

        val finCheck = checkFinancialAuthorization(
            provider = settings.aiProvider,
            model = settings.aiModel,
            operatingMode = settings.operatingMode,
            actionName = "Vision Analysis (${settings.aiModel})"
        )
        if (!finCheck.allowed) {
            return AiReplyResult(
                text = finCheck.reason,
                providerUsed = "Financial Guard (Blocked)",
                isError = true
            )
        }

        val result = apiService.sendVisionAnalysis(
            provider = settings.aiProvider,
            endpoint = settings.aiEndpoint,
            model = settings.aiModel,
            apiKey = keyStore.getAiApiKey(settings.aiProvider),
            prompt = visionPrompt,
            base64Jpeg = base64Jpeg
        )

        return result.fold(
            onSuccess = { resp ->
                settingsStore.addDataUsage(resp.bytesTransferred)
                AiReplyResult(
                    text = resp.text,
                    providerUsed = "Chart Vision • ${settings.aiProvider.displayName}"
                )
            },
            onFailure = { err ->
                AiReplyResult(
                    text = "Chart Vision failed: ${err.message ?: "Unknown error"}",
                    providerUsed = "Chart Vision Error",
                    isError = true
                )
            }
        )
    }

    suspend fun runMultiAiAnalysis(
        snapshot: MarketSnapshot,
        settings: AppSettings
    ): MultiAiAnalysisReport = coroutineScope {
        val freshness = snapshot.quote.freshness
        // Data Integrity Gate: never send STALE, DELAYED, or MISSING data to AI consensus
        if (freshness == DataFreshness.STALE || freshness == DataFreshness.DELAYED || freshness == DataFreshness.MISSING) {
            val blocked = buildUnavailableVerdict("Data Integrity Gate", snapshot, "Market data is ${freshness.label}; AI analysis blocked.")
            return@coroutineScope buildConsensusReport(snapshot, settings, blocked, blocked, blocked)
        }

        val snapshotJson = serializeSnapshotForAi(snapshot, settings)
        val allowNetwork = settings.operatingMode != OperatingMode.FORCE_OFFLINE && isNetworkAvailable()

        val d1 = async { runProviderAdapter("AI 1 • ChatGPT", AiProvider.OPENAI, snapshot, snapshotJson, settings, allowNetwork) }
        val d2 = async { runProviderAdapter("AI 2 • Gemini", AiProvider.GEMINI, snapshot, snapshotJson, settings, allowNetwork) }
        val d3 = async { runProviderAdapter("AI 3 • Qwen", AiProvider.QWEN, snapshot, snapshotJson, settings, allowNetwork) }

        val a1 = d1.await()
        val a2 = d2.await()
        val a3 = d3.await()

        buildConsensusReport(snapshot, settings, a1, a2, a3)
    }

    internal fun buildConsensusReport(
        snapshot: MarketSnapshot,
        settings: AppSettings,
        a1: AiAdapterVerdict,
        a2: AiAdapterVerdict,
        a3: AiAdapterVerdict
    ): MultiAiAnalysisReport {
        val allVerdicts = listOf(a1, a2, a3)
        // Strict Fallback Isolation: only genuine live AI responses with zero hallucination flags participate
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

    private suspend fun runProviderAdapter(
        roleTitle: String,
        targetProvider: AiProvider,
        snapshot: MarketSnapshot,
        snapshotJson: String,
        settings: AppSettings,
        allowNetwork: Boolean
    ): AiAdapterVerdict {
        val providerKey = keyStore.getAiApiKey(targetProvider)
        if (!allowNetwork || providerKey.isBlank()) {
            val reason = if (!allowNetwork) "Offline mode / no internet" else "${targetProvider.displayName} API key not configured"
            return buildUnavailableVerdict(roleTitle, snapshot, reason)
        }

        val model = if (settings.aiProvider == targetProvider && settings.aiModel.isNotBlank()) {
            settings.aiModel
        } else {
            targetProvider.defaultModels.first()
        }
        val endpoint = if (settings.aiProvider == targetProvider && settings.aiEndpoint.isNotBlank()) {
            settings.aiEndpoint
        } else {
            targetProvider.defaultEndpoint
        }

        val finCheck = checkFinancialAuthorization(
            provider = targetProvider,
            model = model,
            operatingMode = settings.operatingMode,
            actionName = "Multi-AI Consensus (${snapshot.quote.symbol.nseSymbol})"
        )
        if (!finCheck.allowed) {
            return buildUnavailableVerdict(roleTitle, snapshot, finCheck.reason)
        }

        val sysPrompt = """
            You are $roleTitle in a 3-AI Consensus Engine (ChatGPT, Gemini, Qwen).
            Analyze ONLY the provided VERIFIED MARKET SNAPSHOT JSON.
            Never invent prices. Echo exact symbol and snapshot_id. Return ONLY valid JSON:
            {"symbol":"${snapshot.quote.symbol.nseSymbol}","snapshot_id":"${snapshot.snapshotId}","trend":"BULLISH|BEARISH|NEUTRAL","action":"BUY|SELL|WAIT","entry_zone":"","stop_loss":0.0,"target_1":0.0,"target_2":0.0,"risk_reward":2.0,"confidence":0,"bullish_reasons":[],"bearish_reasons":[],"supporting_indicators":[],"opposing_indicators":[],"missing_data":[],"risk_warning":"","opinionSummary":""}
        """.trimIndent()

        val resp = apiService.sendChatCompletion(
            provider = targetProvider,
            endpoint = endpoint,
            model = model,
            apiKey = providerKey,
            systemPrompt = sysPrompt,
            messages = listOf("user" to snapshotJson)
        )

        return resp.fold(
            onSuccess = { completion ->
                settingsStore.addDataUsage(completion.bytesTransferred)
                val parsed = parseAndValidateAdapterJson(
                    roleTitle = roleTitle,
                    raw = completion.text,
                    snapshot = snapshot,
                    promptTokens = completion.promptTokens,
                    completionTokens = completion.completionTokens,
                    costUsd = completion.estimatedCostUsd
                )
                val status = if (parsed.hallucinationFlags.isEmpty()) "SUCCESS" else "REJECTED_HALLUCINATION"
                logAudit(
                    provider = targetProvider.displayName,
                    model = model,
                    snapshotId = snapshot.snapshotId,
                    symbol = snapshot.quote.symbol.nseSymbol,
                    promptTokens = completion.promptTokens,
                    completionTokens = completion.completionTokens,
                    costUsd = completion.estimatedCostUsd,
                    status = status,
                    error = parsed.hallucinationFlags.joinToString("; ").ifBlank { null }
                )
                parsed
            },
            onFailure = { err ->
                logAudit(
                    provider = targetProvider.displayName,
                    model = model,
                    snapshotId = snapshot.snapshotId,
                    symbol = snapshot.quote.symbol.nseSymbol,
                    promptTokens = 0,
                    completionTokens = 0,
                    costUsd = 0.0,
                    status = "FAILED",
                    error = err.message
                )
                buildUnavailableVerdict(roleTitle, snapshot, "${targetProvider.displayName} API error: ${err.message}")
            }
        )
    }

    internal fun parseAndValidateAdapterJson(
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

    internal fun buildUnavailableVerdict(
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

    internal fun serializeSnapshotForAi(snapshot: MarketSnapshot, settings: AppSettings): String {
        val map = mapOf(
            "snapshot_id" to snapshot.snapshotId,
            "snapshot_timestamp" to snapshot.snapshotTimestamp,
            "liveData" to mapOf(
                "symbol" to snapshot.quote.symbol.nseSymbol,
                "exchange" to snapshot.quote.symbol.exchange.code,
                "timeframe" to snapshot.timeframe.label,
                "price" to snapshot.quote.currentPrice,
                "open" to snapshot.quote.open,
                "high" to snapshot.quote.high,
                "low" to snapshot.quote.low,
                "volume" to snapshot.quote.volume,
                "changePercent" to snapshot.quote.changePercent,
                "dataSource" to snapshot.quote.source,
                "dataQualityStatus" to snapshot.quote.freshness.label,
                "isDemo" to snapshot.quote.isDemo,
                "fno" to snapshot.fno,
                "news" to snapshot.news
            ),
            "analysisEngine" to mapOf(
                "technical" to mapOf(
                    "rsi14" to snapshot.indicators.rsi14,
                    "ema9" to snapshot.indicators.ema9,
                    "ema20" to snapshot.indicators.ema20,
                    "vwap" to snapshot.indicators.vwap,
                    "atr14" to snapshot.indicators.atr14,
                    "supertrend" to snapshot.indicators.supertrendBias,
                    "adx14" to snapshot.indicators.adx14,
                    "stochRsiK" to snapshot.indicators.stochRsiK,
                    "marketStructure" to snapshot.indicators.marketStructureSummary,
                    "trendBias" to snapshot.indicators.trendBias.label,
                    "trendStrength" to snapshot.indicators.trendStrength,
                    "patterns" to snapshot.indicators.detectedPatterns
                ),
                "fundamental" to snapshot.fundamental,
                "riskPerTradePercent" to settings.riskConfig.riskPerTradePercent
            )
        )
        return gson.toJson(map)
    }

    private suspend fun logAudit(
        provider: String,
        model: String,
        snapshotId: String,
        symbol: String,
        promptTokens: Int,
        completionTokens: Int,
        costUsd: Double,
        status: String,
        error: String?
    ) {
        runCatching {
            aiAuditDao?.insertLog(
                AiAuditLogEntity(
                    provider = provider,
                    model = model,
                    snapshotId = snapshotId,
                    symbol = symbol,
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    estimatedCostUsd = costUsd,
                    status = status,
                    errorMessage = error?.take(160)
                )
            )
        }
    }

    private fun buildOfflineReply(prompt: String, language: AppLanguage, localModel: String): String {
        val p = prompt.lowercase()
        val isHindi = language == AppLanguage.HINDI || p.any { it in '\u0900'..'\u097F' }
        return when {
            p.contains("nifty") || p.contains("stock") || p.contains("rsi") || p.contains("share") -> {
                if (isHindi) {
                    "[$localModel • लोकल ह्यूरिस्टिक (कोई लाइव LLM नहीं)]\nलाइव मार्केट या ऑनलाइन AI अभी उपलब्ध नहीं है। आप 'Stock Analyzer' टैब में जाकर RSI, MACD, EMA, Supertrend, ADX और 1:2 Risk-Reward सेटअप देख सकते हैं।"
                } else {
                    "[$localModel • Local Heuristic (No Live LLM)]\nOnline AI is not active. Open the Stock Analyzer tab to inspect calculated RSI, MACD, EMA, Supertrend, ADX, VWAP, and strict 1:2 Risk-Reward setups."
                }
            }
            p.contains("risk") || p.contains("position") -> {
                if (isHindi) {
                    "[$localModel • लोकल ह्यूरिस्टिक]\nरिस्क मैनेजमेंट नियम: प्रति ट्रेड डिफ़ॉल्ट रिस्क 1% और 1:2 Risk-Reward है। सटीक Quantity निकालने के लिए 'Paper & Risk' टैब देखें।"
                } else {
                    "[$localModel • Local Heuristic]\nRisk rule: Default risk per trade is 1% with strict 1:2 Risk-Reward. Use 'Paper & Risk' to compute exact position sizing."
                }
            }
            else -> {
                if (isHindi) {
                    "[$localModel • लोकल ह्यूरिस्टिक]\nमैं बिना नेटवर्क के लोकल मोड में काम कर रहा हूँ। ऑनलाइन AI (OpenAI, Gemini, Qwen, OpenRouter Free) के लिए Settings में API Key जोड़ें।"
                } else {
                    "[$localModel • Local Heuristic]\nOperating locally without a live LLM. Add an API key in Settings (OpenAI, Gemini, Qwen, OpenRouter Free) and set mode to AUTO or FORCE_ONLINE."
                }
            }
        }
    }
}
