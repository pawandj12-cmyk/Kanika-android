package com.kanika.ai.domain.model

import java.util.UUID

enum class OperatingMode(val label: String, val description: String) {
    AUTO("AUTO", "Use online AI when available, otherwise use supported offline functions."),
    FORCE_ONLINE("FORCE_ONLINE", "Use online services only."),
    FORCE_OFFLINE("FORCE_OFFLINE", "Disable network AI and use available local functionality.")
}

enum class KanikaThemePreset(val displayName: String, val subtitle: String) {
    JARVIS_CYAN("KANIKA CYAN", "Arc-Reactor Cyan & Deep Obsidian"),
    ULTRON_CRIMSON("KANIKA CRIMSON", "Obsidian Black & Crimson Core"),
    ALIEN_TECH("KANIKA EMERALD", "Neon Emerald & Plasma Violet")
}

enum class AiProvider(
    val displayName: String,
    val defaultEndpoint: String,
    val defaultModels: List<String>
) {
    OPENAI(
        "OpenAI",
        "https://api.openai.com/v1/chat/completions",
        listOf("gpt-4o", "gpt-4o-mini", "o3-mini")
    ),
    GEMINI(
        "Gemini",
        "https://generativelanguage.googleapis.com/v1beta/models",
        listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")
    ),
    OPENROUTER(
        "OpenRouter (Free Tier)",
        "https://openrouter.ai/api/v1/chat/completions",
        listOf(
            "meta-llama/llama-3.3-70b-instruct:free",
            "google/gemma-3-27b-it:free",
            "qwen/qwen-2.5-72b-instruct:free"
        )
    ),
    QWEN(
        "Qwen",
        "https://dashscope-intl.aliyuncs.com/compatible-mode/v1/chat/completions",
        listOf("qwen-plus", "qwen-max", "qwen-turbo")
    ),
    DEEPSEEK(
        "DeepSeek",
        "https://api.deepseek.com/v1/chat/completions",
        listOf("deepseek-chat", "deepseek-reasoner")
    ),
    CLAUDE(
        "Claude (Anthropic)",
        "https://api.anthropic.com/v1/messages",
        listOf("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest")
    ),
    CUSTOM_OPENAI(
        "OpenAI-Compatible",
        "http://localhost:11434/v1/chat/completions",
        listOf("llama3.1", "qwen2.5", "mistral")
    )
}

enum class AppLanguage(val code: String, val label: String, val speechLocale: String) {
    ENGLISH("en", "English", "en-IN"),
    HINDI("hi", "हिन्दी (Hindi)", "hi-IN")
}

enum class MarketProviderType(val displayName: String, val defaultEndpoint: String) {
    DEMO("Demo Engine (Simulated)", ""),
    UPSTOX_ANALYTICS("Upstox Analytics (Read-Only, No Static IP)", "https://api.upstox.com/v2"),
    CUSTOM_REST("Configurable Market REST API", "https://api.example-market.in/v1")
}

enum class Exchange(val code: String) {
    NSE("NSE"),
    BSE("BSE")
}

enum class Timeframe(val label: String, val minutes: Int) {
    M1("1m", 1),
    M3("3m", 3),
    M5("5m", 5),
    M10("10m", 10),
    M15("15m", 15),
    M30("30m", 30),
    H1("1h", 60),
    H2("2h", 120),
    H4("4h", 240),
    D1("1D", 1440),
    W1("1W", 10080)
}

enum class MarketStatus(val label: String) {
    OPEN("Market Open"),
    CLOSED("Market Closed"),
    DEMO("Demo Mode")
}

enum class DataFreshness(val label: String) {
    LIVE("Live"),
    DELAYED("Delayed"),
    STALE("Stale"),
    MISSING("Missing"),
    DEMO("Simulated Demo")
}

enum class TrendBias(val label: String) {
    BULLISH("Bullish"),
    BEARISH("Bearish"),
    NEUTRAL("Neutral")
}

enum class FinalTradeAction(val label: String) {
    BUY("BUY"),
    SELL("SELL"),
    WAIT("WAIT")
}

enum class AlertCondition(val label: String) {
    PRICE_ABOVE("Price Above"),
    PRICE_BELOW("Price Below"),
    RSI_ABOVE("RSI(14) Above"),
    RSI_BELOW("RSI(14) Below")
}

data class ChatMessage(
    val id: Long = 0L,
    val conversationId: Long,
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val providerUsed: String = "",
    val isError: Boolean = false
)

data class Conversation(
    val id: Long = 0L,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class StockSymbol(
    val displayName: String,
    val nseSymbol: String,
    val bseCode: String,
    val exchange: Exchange,
    val isIndex: Boolean = false,
    val upstoxInstrumentKey: String = ""
)

data class Candle(
    val timestamp: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long,
    val isComplete: Boolean = true
)

data class MarketQuote(
    val symbol: StockSymbol,
    val currentPrice: Double,
    val previousClose: Double,
    val open: Double,
    val high: Double,
    val low: Double,
    val volume: Long,
    val timestamp: Long,
    val source: String,
    val isDemo: Boolean,
    val freshness: DataFreshness
) {
    val change: Double get() = currentPrice - previousClose
    val changePercent: Double get() = if (previousClose != 0.0) (change / previousClose) * 100.0 else 0.0
}

data class MacdResult(
    val macdLine: Double,
    val signalLine: Double,
    val histogram: Double
)

data class BollingerBands(
    val upper: Double,
    val middle: Double,
    val lower: Double
)

data class TechnicalIndicators(
    val rsi14: Double?,
    val macd: MacdResult?,
    val ema9: Double?,
    val ema20: Double?,
    val ema50: Double?,
    val ema200: Double?,
    val sma20: Double?,
    val sma50: Double?,
    val vwap: Double?,
    val bollinger: BollingerBands?,
    val atr14: Double?,
    val avgVolume20: Double?,
    val volumeRatio: Double?,
    val supportLevels: List<Double>,
    val resistanceLevels: List<Double>,
    val trendBias: TrendBias,
    val trendStrength: Int,
    val detectedPatterns: List<String>,
    val supertrendBias: String? = null,
    val adx14: Double? = null,
    val stochRsiK: Double? = null,
    val fibonacciLevels: Map<String, Double> = emptyMap(),
    val marketStructureSummary: String = "Undetermined",
    val liquiditySweepNote: String? = null,
    val breakoutStatus: String? = null
)

data class TradeSetup(
    val bias: TrendBias,
    val buyingPrice: Double,
    val entryZoneLow: Double,
    val entryZoneHigh: Double,
    val stopLoss: Double,
    val target1: Double,
    val target2: Double,
    val stopLossPoints: Double,
    val targetPoints: Double,
    val stopLossPercent: Double,
    val targetPercent: Double,
    val riskRewardRatio: Double,
    val trendStrength: Int,
    val confirmations: List<String>,
    val invalidationCondition: String,
    val isDataReliable: Boolean,
    val reliabilityNote: String
)

data class FnoMetrics(
    val pcr: Double?,
    val callOiChange: String,
    val putOiChange: String,
    val maxPain: Double?,
    val ivPercent: Double?,
    val note: String
)

data class NewsSentiment(
    val headline: String,
    val sentiment: TrendBias,
    val source: String
)

data class FundamentalSummary(
    val peRatio: Double?,
    val marketCapLabel: String,
    val sectorTrend: String,
    val note: String
)

data class MarketSnapshot(
    val quote: MarketQuote,
    val timeframe: Timeframe,
    val candles: List<Candle>,
    val indicators: TechnicalIndicators,
    val tradeSetup: TradeSetup,
    val fno: FnoMetrics? = null,
    val news: List<NewsSentiment> = emptyList(),
    val fundamental: FundamentalSummary? = null,
    val snapshotTimestamp: Long = System.currentTimeMillis(),
    val snapshotId: String = "SNAP-${UUID.randomUUID().toString().take(8).uppercase()}"
)

data class AiAdapterVerdict(
    val adapterName: String,
    val bias: TrendBias,
    val confidence: Int,
    val keyFacts: List<String>,
    val calculatedObservations: List<String>,
    val risksAndWarnings: List<String>,
    val opinionSummary: String,
    val rawJson: String,
    val usedFallbackLocal: Boolean = false,
    val snapshotId: String = "",
    val entryZone: String = "",
    val stopLoss: Double = 0.0,
    val target1: Double = 0.0,
    val target2: Double = 0.0,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val estimatedCostUsd: Double = 0.0,
    val isLiveAiSuccess: Boolean = false,
    val hallucinationFlags: List<String> = emptyList()
)

data class FinalTradeReport(
    val action: FinalTradeAction,
    val entryPrice: Double,
    val targetPrice: Double,
    val stopLossPrice: Double,
    val stopLossPoints: Double,
    val targetPoints: Double,
    val probabilityPercent: Int,
    val riskSummary: String,
    val contradictions: List<String>,
    val consensusSummary: String
)

data class MultiAiAnalysisReport(
    val symbol: String,
    val snapshotTimestamp: Long,
    val adapter1: AiAdapterVerdict,
    val adapter2: AiAdapterVerdict,
    val adapter3: AiAdapterVerdict,
    val consensusBias: TrendBias,
    val disagreements: List<String>,
    val factsSection: List<String>,
    val calculationsSection: List<String>,
    val opinionsSection: List<String>,
    val finalReport: FinalTradeReport,
    val snapshotId: String = "",
    val participatingAiCount: Int = 0,
    val isConsensusAvailable: Boolean = false
)

data class RiskConfig(
    val capital: Double = 100000.0,
    val riskPerTradePercent: Double = 1.0,
    val dailyLossLimitPercent: Double = 3.0,
    val maxOpenPositions: Int = 5,
    val brokerageFlat: Double = 20.0,
    val slippagePercent: Double = 0.05
)

data class PositionSizeResult(
    val riskAmount: Double,
    val riskPerShare: Double,
    val recommendedQty: Int,
    val positionValue: Double,
    val riskRewardRatio: Double,
    val warnings: List<String>
)

data class PaperPosition(
    val id: Long = 0L,
    val symbol: String,
    val side: String,
    val quantity: Int,
    val entryPrice: Double,
    val stopLoss: Double,
    val targetPrice: Double,
    val openedAt: Long = System.currentTimeMillis()
)

data class PaperTrade(
    val id: Long = 0L,
    val symbol: String,
    val side: String,
    val quantity: Int,
    val entryPrice: Double,
    val exitPrice: Double,
    val brokerageAndCharges: Double,
    val netPnl: Double,
    val closedAt: Long = System.currentTimeMillis()
)

data class BacktestConfig(
    val symbol: String,
    val initialCapital: Double = 100000.0,
    val fastEma: Int = 9,
    val slowEma: Int = 20,
    val rsiEntryMax: Double = 65.0,
    val stopLossPercent: Double = 1.5,
    val targetPercent: Double = 3.0,
    val brokeragePerTrade: Double = 40.0,
    val slippagePercent: Double = 0.05
)

data class BacktestTrade(
    val entryTime: Long,
    val exitTime: Long,
    val entryPrice: Double,
    val exitPrice: Double,
    val netPnl: Double,
    val exitReason: String
)

data class BacktestResult(
    val totalTrades: Int,
    val winningTrades: Int,
    val losingTrades: Int,
    val winRatePercent: Double,
    val netProfit: Double,
    val finalCapital: Double,
    val maxDrawdownPercent: Double,
    val profitFactor: Double,
    val trades: List<BacktestTrade>
)

data class AppSettings(
    val operatingMode: OperatingMode = OperatingMode.FORCE_OFFLINE,
    val themePreset: KanikaThemePreset = KanikaThemePreset.ULTRON_CRIMSON,
    val aiProvider: AiProvider = AiProvider.OPENAI,
    val aiModel: String = "gpt-4o-mini",
    val aiEndpoint: String = AiProvider.OPENAI.defaultEndpoint,
    val localModelName: String = "kanika-local-heuristic-v1",
    val language: AppLanguage = AppLanguage.ENGLISH,
    val ttsEnabled: Boolean = false,
    val handsFreeWakeWord: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val marketProviderType: MarketProviderType = MarketProviderType.DEMO,
    val marketEndpoint: String = "",
    val backendEndpoint: String = "",
    val riskConfig: RiskConfig = RiskConfig(),
    val dataUsageBytes: Long = 0L
)


data class FinancialPermissions(
    val apiPermission: Boolean = false,
    val cloudPermission: Boolean = false,
    val serverRentalPermission: Boolean = false,
    val gpuRentalPermission: Boolean = false,
    val subscriptionPermission: Boolean = false,
    val storagePurchasePermission: Boolean = false,
    val paidUpgradePermission: Boolean = false,
    val autoRenewalPermission: Boolean = false,
    val paidDeploymentPermission: Boolean = false,
    val dailyCostLimitUsd: Double = 1.0,
    val monthlyCostLimitUsd: Double = 5.0,
    val allowUnknownCostRequests: Boolean = false,
    val enabledProviders: Set<AiProvider> = emptySet()
) {
    fun isProviderEnabled(provider: AiProvider): Boolean = provider in enabledProviders
}
