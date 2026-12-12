package com.kanika.ai.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.domain.model.AppLanguage
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.FinancialPermissions
import com.kanika.ai.domain.model.MarketProviderType
import com.kanika.ai.domain.model.OperatingMode
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.domain.model.RiskConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "kanika_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val OPERATING_MODE = stringPreferencesKey("operating_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_ENDPOINT = stringPreferencesKey("ai_endpoint")
        val LOCAL_MODEL = stringPreferencesKey("local_model")
        val LANGUAGE = stringPreferencesKey("language")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val HANDS_FREE_WAKE = booleanPreferencesKey("hands_free_wake")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val MARKET_PROVIDER = stringPreferencesKey("market_provider")
        val MARKET_ENDPOINT = stringPreferencesKey("market_endpoint")
        val BACKEND_ENDPOINT = stringPreferencesKey("backend_endpoint")
        val CAPITAL = doublePreferencesKey("risk_capital")
        val RISK_PERCENT = doublePreferencesKey("risk_percent")
        val DAILY_LOSS_LIMIT = doublePreferencesKey("daily_loss_limit")
        val MAX_OPEN_POS = intPreferencesKey("max_open_pos")
        val BROKERAGE = doublePreferencesKey("brokerage_flat")
        val SLIPPAGE = doublePreferencesKey("slippage_percent")
        val DATA_USAGE_BYTES = longPreferencesKey("data_usage_bytes")

        // Part 16 Financial Permissions — ALL default FALSE (DENIED)
        val FIN_API_PERM = booleanPreferencesKey("fin_api_perm")
        val FIN_CLOUD_PERM = booleanPreferencesKey("fin_cloud_perm")
        val FIN_SERVER_PERM = booleanPreferencesKey("fin_server_perm")
        val FIN_GPU_PERM = booleanPreferencesKey("fin_gpu_perm")
        val FIN_SUB_PERM = booleanPreferencesKey("fin_sub_perm")
        val FIN_STORAGE_PERM = booleanPreferencesKey("fin_storage_perm")
        val FIN_UPGRADE_PERM = booleanPreferencesKey("fin_upgrade_perm")
        val FIN_AUTORENEW_PERM = booleanPreferencesKey("fin_autorenew_perm")
        val FIN_DEPLOY_PERM = booleanPreferencesKey("fin_deploy_perm")
        val FIN_DAILY_CAP = doublePreferencesKey("fin_daily_cap_usd")
        val FIN_MONTHLY_CAP = doublePreferencesKey("fin_monthly_cap_usd")
        val FIN_ALLOW_UNKNOWN_COST = booleanPreferencesKey("fin_allow_unknown_cost")
        val FIN_ENABLED_PROVIDERS = stringPreferencesKey("fin_enabled_providers")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val mode = prefs[Keys.OPERATING_MODE]?.let { runCatching { OperatingMode.valueOf(it) }.getOrNull() }
            ?: OperatingMode.FORCE_OFFLINE
        val themePreset = prefs[Keys.THEME_PRESET]?.let { runCatching { KanikaThemePreset.valueOf(it) }.getOrNull() }
            ?: KanikaThemePreset.ULTRON_CRIMSON
        val provider = prefs[Keys.AI_PROVIDER]?.let { runCatching { AiProvider.valueOf(it) }.getOrNull() }
            ?: AiProvider.OPENAI
        val lang = prefs[Keys.LANGUAGE]?.let { code ->
            AppLanguage.entries.firstOrNull { it.code == code }
        } ?: AppLanguage.ENGLISH
        val marketProvider = prefs[Keys.MARKET_PROVIDER]?.let {
            runCatching { MarketProviderType.valueOf(it) }.getOrNull()
        } ?: MarketProviderType.DEMO

        AppSettings(
            operatingMode = mode,
            themePreset = themePreset,
            aiProvider = provider,
            aiModel = prefs[Keys.AI_MODEL] ?: provider.defaultModels.first(),
            aiEndpoint = prefs[Keys.AI_ENDPOINT] ?: provider.defaultEndpoint,
            localModelName = prefs[Keys.LOCAL_MODEL] ?: "kanika-local-heuristic-v1",
            language = lang,
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: false,
            handsFreeWakeWord = prefs[Keys.HANDS_FREE_WAKE] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            marketProviderType = marketProvider,
            marketEndpoint = prefs[Keys.MARKET_ENDPOINT] ?: "",
            backendEndpoint = prefs[Keys.BACKEND_ENDPOINT] ?: "",
            riskConfig = RiskConfig(
                capital = prefs[Keys.CAPITAL] ?: 100000.0,
                riskPerTradePercent = prefs[Keys.RISK_PERCENT] ?: 1.0,
                dailyLossLimitPercent = prefs[Keys.DAILY_LOSS_LIMIT] ?: 3.0,
                maxOpenPositions = prefs[Keys.MAX_OPEN_POS] ?: 5,
                brokerageFlat = prefs[Keys.BROKERAGE] ?: 20.0,
                slippagePercent = prefs[Keys.SLIPPAGE] ?: 0.05
            ),
            dataUsageBytes = prefs[Keys.DATA_USAGE_BYTES] ?: 0L
        )
    }

    val financialPermissionsFlow: Flow<FinancialPermissions> = context.settingsDataStore.data.map { prefs ->
        val rawSet = prefs[Keys.FIN_ENABLED_PROVIDERS].orEmpty()
        val enabledSet = rawSet.split(",")
            .mapNotNull { token -> token.trim().takeIf { it.isNotEmpty() }?.let { runCatching { AiProvider.valueOf(it) }.getOrNull() } }
            .toSet()

        FinancialPermissions(
            apiPermission = prefs[Keys.FIN_API_PERM] ?: false,
            cloudPermission = prefs[Keys.FIN_CLOUD_PERM] ?: false,
            serverRentalPermission = prefs[Keys.FIN_SERVER_PERM] ?: false,
            gpuRentalPermission = prefs[Keys.FIN_GPU_PERM] ?: false,
            subscriptionPermission = prefs[Keys.FIN_SUB_PERM] ?: false,
            storagePurchasePermission = prefs[Keys.FIN_STORAGE_PERM] ?: false,
            paidUpgradePermission = prefs[Keys.FIN_UPGRADE_PERM] ?: false,
            autoRenewalPermission = prefs[Keys.FIN_AUTORENEW_PERM] ?: false,
            paidDeploymentPermission = prefs[Keys.FIN_DEPLOY_PERM] ?: false,
            dailyCostLimitUsd = prefs[Keys.FIN_DAILY_CAP] ?: 1.0,
            monthlyCostLimitUsd = prefs[Keys.FIN_MONTHLY_CAP] ?: 5.0,
            allowUnknownCostRequests = prefs[Keys.FIN_ALLOW_UNKNOWN_COST] ?: false,
            enabledProviders = enabledSet
        )
    }

    suspend fun updateFinancialPermissions(perms: FinancialPermissions) {
        context.settingsDataStore.edit {
            it[Keys.FIN_API_PERM] = perms.apiPermission
            it[Keys.FIN_CLOUD_PERM] = perms.cloudPermission
            it[Keys.FIN_SERVER_PERM] = perms.serverRentalPermission
            it[Keys.FIN_GPU_PERM] = perms.gpuRentalPermission
            it[Keys.FIN_SUB_PERM] = perms.subscriptionPermission
            it[Keys.FIN_STORAGE_PERM] = perms.storagePurchasePermission
            it[Keys.FIN_UPGRADE_PERM] = perms.paidUpgradePermission
            it[Keys.FIN_AUTORENEW_PERM] = perms.autoRenewalPermission
            it[Keys.FIN_DEPLOY_PERM] = perms.paidDeploymentPermission
            it[Keys.FIN_DAILY_CAP] = perms.dailyCostLimitUsd
            it[Keys.FIN_MONTHLY_CAP] = perms.monthlyCostLimitUsd
            it[Keys.FIN_ALLOW_UNKNOWN_COST] = perms.allowUnknownCostRequests
            it[Keys.FIN_ENABLED_PROVIDERS] = perms.enabledProviders.joinToString(",") { p -> p.name }
        }
    }

    suspend fun setProviderEnabled(provider: AiProvider, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.FIN_ENABLED_PROVIDERS].orEmpty()
                .split(",")
                .mapNotNull { t -> t.trim().takeIf { it.isNotEmpty() }?.let { runCatching { AiProvider.valueOf(it) }.getOrNull() } }
                .toMutableSet()
            if (enabled) current.add(provider) else current.remove(provider)
            prefs[Keys.FIN_ENABLED_PROVIDERS] = current.joinToString(",") { it.name }
        }
    }

    suspend fun revokeAllCloudAccess() {
        context.settingsDataStore.edit {
            it[Keys.FIN_API_PERM] = false
            it[Keys.FIN_CLOUD_PERM] = false
            it[Keys.FIN_SERVER_PERM] = false
            it[Keys.FIN_GPU_PERM] = false
            it[Keys.FIN_SUB_PERM] = false
            it[Keys.FIN_STORAGE_PERM] = false
            it[Keys.FIN_UPGRADE_PERM] = false
            it[Keys.FIN_AUTORENEW_PERM] = false
            it[Keys.FIN_DEPLOY_PERM] = false
            it[Keys.FIN_ALLOW_UNKNOWN_COST] = false
            it[Keys.FIN_ENABLED_PROVIDERS] = ""
        }
    }

    suspend fun updateOperatingMode(mode: OperatingMode) {
        context.settingsDataStore.edit { it[Keys.OPERATING_MODE] = mode.name }
    }

    suspend fun updateThemePreset(preset: KanikaThemePreset) {
        context.settingsDataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    suspend fun updateAiConfig(provider: AiProvider, model: String, endpoint: String) {
        context.settingsDataStore.edit {
            it[Keys.AI_PROVIDER] = provider.name
            it[Keys.AI_MODEL] = model
            it[Keys.AI_ENDPOINT] = endpoint
        }
    }

    suspend fun updateLocalModel(name: String) {
        context.settingsDataStore.edit { it[Keys.LOCAL_MODEL] = name }
    }

    suspend fun updateLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun updateTtsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun updateHandsFreeWakeWord(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HANDS_FREE_WAKE] = enabled }
    }

    suspend fun updateBiometricLock(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun updateBackendEndpoint(endpoint: String) {
        context.settingsDataStore.edit { it[Keys.BACKEND_ENDPOINT] = endpoint.trim() }
    }

    suspend fun updateMarketProvider(type: MarketProviderType, endpoint: String) {
        context.settingsDataStore.edit {
            it[Keys.MARKET_PROVIDER] = type.name
            it[Keys.MARKET_ENDPOINT] = endpoint
        }
    }

    suspend fun updateRiskConfig(config: RiskConfig) {
        context.settingsDataStore.edit {
            it[Keys.CAPITAL] = config.capital
            it[Keys.RISK_PERCENT] = config.riskPerTradePercent
            it[Keys.DAILY_LOSS_LIMIT] = config.dailyLossLimitPercent
            it[Keys.MAX_OPEN_POS] = config.maxOpenPositions
            it[Keys.BROKERAGE] = config.brokerageFlat
            it[Keys.SLIPPAGE] = config.slippagePercent
        }
    }

    suspend fun addDataUsage(bytes: Long) {
        if (bytes <= 0) return
        context.settingsDataStore.edit {
            val current = it[Keys.DATA_USAGE_BYTES] ?: 0L
            it[Keys.DATA_USAGE_BYTES] = current + bytes
        }
    }

    suspend fun resetDataUsage() {
        context.settingsDataStore.edit { it[Keys.DATA_USAGE_BYTES] = 0L }
    }
}
