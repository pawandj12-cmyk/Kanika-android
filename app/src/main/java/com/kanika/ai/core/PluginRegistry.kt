package com.kanika.ai.core

import com.kanika.ai.domain.model.MarketSnapshot

/**
 * Extensible plugin interface so new features, custom indicators, studio workspaces,
 * or broker adapters can be registered without rewriting existing UI or core screens.
 */
interface KanikaFeaturePlugin {
    val id: String
    val title: String
    val description: String
    val category: PluginCategory
    fun execute(snapshot: MarketSnapshot?): String
}

enum class PluginCategory {
    INDICATOR,
    MARKET_ADAPTER,
    AI_TOOL,
    STRATEGY,
    VOICE_STUDIO,
    SOFTWARE_DEV_STUDIO,
    GAME_DEV_STUDIO,
    VIDEO_IMAGE_STUDIO
}

enum class ModuleInstallStatus(val label: String) {
    ACTIVE("ACTIVE"),
    MANUAL_SETUP_REQUIRED("MANUAL SETUP"),
    FUTURE_WORKSTATION("FUTURE WORKSTATION")
}

data class PluginDescriptor(
    val id: String,
    val title: String,
    val description: String,
    val version: String,
    val category: PluginCategory,
    val dependencies: List<String>,
    val compatibility: String,
    val hardwareRequirement: String,
    val requiredPermissions: List<String>,
    val installStatus: ModuleInstallStatus,
    val isEnabled: Boolean
)

object KanikaModuleRegistry {
    private val plugins = linkedMapOf<String, KanikaFeaturePlugin>()
    private val descriptors = linkedMapOf<String, PluginDescriptor>()

    init {
        register(
            plugin = object : KanikaFeaturePlugin {
                override val id = "vwap_mean_reversion"
                override val title = "VWAP Mean Reversion Check"
                override val description = "Checks distance of current price from intraday VWAP."
                override val category = PluginCategory.INDICATOR
                override fun execute(snapshot: MarketSnapshot?): String {
                    val snap = snapshot ?: return "No market snapshot loaded."
                    val vwap = snap.indicators.vwap ?: return "VWAP unavailable."
                    val diffPct = ((snap.quote.currentPrice - vwap) / vwap) * 100.0
                    return "${snap.quote.symbol.nseSymbol} is ${"%.2f".format(diffPct)}% from VWAP (₹${"%.2f".format(vwap)})."
                }
            },
            descriptor = PluginDescriptor(
                id = "vwap_mean_reversion",
                title = "VWAP Mean Reversion Check",
                description = "Checks distance of current price from intraday VWAP.",
                version = "1.2.0",
                category = PluginCategory.INDICATOR,
                dependencies = listOf("IndicatorEngine", "MarketSnapshot"),
                compatibility = "Android SDK 26+",
                hardwareRequirement = "Mobile CPU (Minimal RAM)",
                requiredPermissions = emptyList(),
                installStatus = ModuleInstallStatus.ACTIVE,
                isEnabled = true
            )
        )
        register(
            plugin = object : KanikaFeaturePlugin {
                override val id = "volatility_regime"
                override val title = "ATR Volatility Regime"
                override val description = "Classifies low/normal/high volatility using ATR(14)."
                override val category = PluginCategory.STRATEGY
                override fun execute(snapshot: MarketSnapshot?): String {
                    val snap = snapshot ?: return "No market snapshot loaded."
                    val atr = snap.indicators.atr14 ?: return "ATR unavailable."
                    val atrPct = (atr / snap.quote.currentPrice) * 100.0
                    val regime = when {
                        atrPct < 0.4 -> "Low Volatility"
                        atrPct > 1.5 -> "High Volatility"
                        else -> "Normal Volatility"
                    }
                    return "$regime (ATR=${"%.2f".format(atr)}, ${"%.2f".format(atrPct)}% of price)."
                }
            },
            descriptor = PluginDescriptor(
                id = "volatility_regime",
                title = "ATR Volatility Regime",
                description = "Classifies low/normal/high volatility using ATR(14).",
                version = "1.2.0",
                category = PluginCategory.STRATEGY,
                dependencies = listOf("IndicatorEngine", "RiskCalculator"),
                compatibility = "Android SDK 26+",
                hardwareRequirement = "Mobile CPU (Minimal RAM)",
                requiredPermissions = emptyList(),
                installStatus = ModuleInstallStatus.ACTIVE,
                isEnabled = true
            )
        )

        registerDescriptorOnly(
            PluginDescriptor(
                id = "voice_studio_engine",
                title = "KANIKA Voice Intelligence & Studio",
                description = "Local Android Neural TTS active; ElevenLabs, Google Cloud TTS, Azure, and Piper/XTTS adapters modularly registered.",
                version = "1.0.0",
                category = PluginCategory.VOICE_STUDIO,
                dependencies = listOf("VoiceManager", "VoiceStudioRegistry"),
                compatibility = "Android SDK 26+ (Cloud adapters require FinancialGuard)",
                hardwareRequirement = "Mobile Mic/Speaker; Workstation GPU for XTTS",
                requiredPermissions = listOf("RECORD_AUDIO"),
                installStatus = ModuleInstallStatus.ACTIVE,
                isEnabled = true
            )
        )

        registerDescriptorOnly(
            PluginDescriptor(
                id = "software_dev_studio",
                title = "Software Development Studio Adapter",
                description = "Modular contract for multi-language code generation, refactoring, unit test pipelines, and GitHub/CI integration.",
                version = "0.1.0-contract",
                category = PluginCategory.SOFTWARE_DEV_STUDIO,
                dependencies = listOf("AiOrchestrator", "FinancialGuard"),
                compatibility = "Future Workstation / Remote Build Node",
                hardwareRequirement = "32+ GB RAM Workstation Recommended",
                requiredPermissions = listOf("INTERNET (Manual Approval)"),
                installStatus = ModuleInstallStatus.FUTURE_WORKSTATION,
                isEnabled = false
            )
        )

        registerDescriptorOnly(
            PluginDescriptor(
                id = "game_dev_studio",
                title = "Game Development Studio Adapter (Godot / Unity / Unreal)",
                description = "Modular expansion contract for game mechanics, shader/asset planning, and 2D/3D engine export.",
                version = "0.1.0-contract",
                category = PluginCategory.GAME_DEV_STUDIO,
                dependencies = listOf("HardwareProfiler", "AiOrchestrator"),
                compatibility = "Desktop / GPU Workstation",
                hardwareRequirement = "64+ GB RAM & 24+ GB VRAM",
                requiredPermissions = emptyList(),
                installStatus = ModuleInstallStatus.FUTURE_WORKSTATION,
                isEnabled = false
            )
        )

        registerDescriptorOnly(
            PluginDescriptor(
                id = "video_image_studio",
                title = "Image & Video Generation Studio Adapter",
                description = "Separate modular pipeline for local diffusion / workstation video generation and timeline assembly.",
                version = "0.1.0-contract",
                category = PluginCategory.VIDEO_IMAGE_STUDIO,
                dependencies = listOf("HardwareProfiler", "FinancialGuard"),
                compatibility = "Desktop / GPU Workstation",
                hardwareRequirement = "64–256 GB VRAM Workstation",
                requiredPermissions = emptyList(),
                installStatus = ModuleInstallStatus.FUTURE_WORKSTATION,
                isEnabled = false
            )
        )
    }

    fun register(plugin: KanikaFeaturePlugin, descriptor: PluginDescriptor? = null) {
        plugins[plugin.id] = plugin
        descriptors[plugin.id] = descriptor ?: PluginDescriptor(
            id = plugin.id,
            title = plugin.title,
            description = plugin.description,
            version = "1.0.0",
            category = plugin.category,
            dependencies = emptyList(),
            compatibility = "Android SDK 26+",
            hardwareRequirement = "Mobile CPU",
            requiredPermissions = emptyList(),
            installStatus = ModuleInstallStatus.ACTIVE,
            isEnabled = true
        )
    }

    fun registerDescriptorOnly(descriptor: PluginDescriptor) {
        descriptors[descriptor.id] = descriptor
    }

    fun unregister(id: String) {
        plugins.remove(id)
        descriptors.remove(id)
    }

    fun getAllPlugins(): List<KanikaFeaturePlugin> = plugins.values.toList()

    fun getById(id: String): KanikaFeaturePlugin? = plugins[id]

    fun getAllDescriptors(): List<PluginDescriptor> = descriptors.values.toList()

    fun getDescriptorById(id: String): PluginDescriptor? = descriptors[id]

    fun setModuleEnabled(id: String, enabled: Boolean): Boolean {
        val current = descriptors[id] ?: return false
        if (enabled && current.installStatus == ModuleInstallStatus.FUTURE_WORKSTATION) {
            return false
        }
        descriptors[id] = current.copy(isEnabled = enabled)
        return true
    }
}
