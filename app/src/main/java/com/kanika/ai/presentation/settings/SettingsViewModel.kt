package com.kanika.ai.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kanika.ai.AppContainer
import com.kanika.ai.ai.VoiceProviderType
import com.kanika.ai.ai.VoiceStudioRegistry
import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.domain.model.AppLanguage
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.MarketProviderType
import com.kanika.ai.domain.model.OperatingMode
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.database.FinancialAuditEntity
import com.kanika.ai.domain.model.RiskConfig
import com.kanika.ai.security.FinancialGuard
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _connectionTestStatus = MutableStateFlow<String?>(null)
    val connectionTestStatus: StateFlow<String?> = _connectionTestStatus.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    fun getSavedAiKey(provider: AiProvider): String = container.keyStore.getAiApiKey(provider)
    fun getSavedMarketKey(): String = container.keyStore.getMarketApiKey()
    fun getSavedBackendKey(): String = container.keyStore.getBackendApiKey()
    fun getSavedVoiceKey(provider: VoiceProviderType): String = container.keyStore.getVoiceApiKey(provider)

    fun saveBackendConfig(endpoint: String, apiKey: String) {
        viewModelScope.launch {
            container.settingsStore.updateBackendEndpoint(endpoint)
            container.keyStore.saveBackendApiKey(apiKey)
            _connectionTestStatus.value = "Quant Backend configuration saved."
        }
    }

    fun testBackendConnection(endpoint: String, apiKey: String) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            container.settingsStore.updateBackendEndpoint(endpoint)
            container.keyStore.saveBackendApiKey(apiKey)
            val res = container.quantBackendClient.checkHealth(endpoint)
            _connectionTestStatus.value = res.fold(
                onSuccess = { it },
                onFailure = { "Backend Offline / Error: ${it.message}" }
            )
            _isTestingConnection.value = false
        }
    }

    fun previewLocalVoice(lang: AppLanguage, rate: Float, pitch: Float) {
        container.voiceManager.previewLocalVoice(lang, rate, pitch)
    }

    fun testExternalVoiceProvider(provider: VoiceProviderType, apiKey: String, endpoint: String) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            container.keyStore.saveVoiceApiKey(provider, apiKey)
            val adapter = VoiceStudioRegistry.getAdapter(provider)
            if (adapter.requiresFinancialApproval) {
                val perms = container.settingsStore.financialPermissionsFlow.first()
                if (settings.value.operatingMode == OperatingMode.FORCE_OFFLINE || !perms.apiPermission) {
                    _connectionTestStatus.value = "Blocked by FinancialGuard: Enable Online Mode & API Permission first."
                    _isTestingConnection.value = false
                    return@launch
                }
            }
            val keyToUse = apiKey.ifBlank { container.keyStore.getVoiceApiKey(provider) }
            val res = adapter.testConnection(keyToUse, endpoint)
            _connectionTestStatus.value = res.fold(
                onSuccess = { it },
                onFailure = { "Voice Provider Error: ${it.message}" }
            )
            _isTestingConnection.value = false
        }
    }

    fun setOperatingMode(mode: OperatingMode) {
        viewModelScope.launch { container.settingsStore.updateOperatingMode(mode) }
    }

    fun setThemePreset(preset: KanikaThemePreset) {
        viewModelScope.launch { container.settingsStore.updateThemePreset(preset) }
    }

    fun saveAiConfig(provider: AiProvider, model: String, endpoint: String, apiKey: String) {
        viewModelScope.launch {
            container.keyStore.saveAiApiKey(provider, apiKey)
            container.settingsStore.updateAiConfig(provider, model.trim(), endpoint.trim())
            _connectionTestStatus.value = "${provider.displayName} configuration saved securely."
        }
    }

    fun testAiConnection(provider: AiProvider, endpoint: String, model: String, apiKey: String) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            val perms = container.settingsStore.financialPermissionsFlow.first()
            val ist = ZoneId.of("Asia/Kolkata")
            val todayStart = LocalDate.now(ist).atStartOfDay(ist).toInstant().toEpochMilli()
            val monthStart = LocalDate.now(ist).withDayOfMonth(1).atStartOfDay(ist).toInstant().toEpochMilli()
            val todaySpend = container.database.aiAuditDao().getTotalCostSince(todayStart)
            val monthSpend = container.database.aiAuditDao().getTotalCostSince(monthStart)
            val check = FinancialGuard.evaluateCloudAiRequest(
                operatingMode = settings.value.operatingMode,
                permissions = perms,
                provider = provider,
                model = model,
                todaySpendUsd = todaySpend,
                monthSpendUsd = monthSpend
            )
            if (!check.allowed) {
                container.database.financialAuditDao().insertFinancialLog(
                    FinancialAuditEntity(
                        provider = provider.displayName,
                        requestedAction = "Settings Test Connection",
                        estimatedCostUsd = check.estimatedRequestCostUsd,
                        approvalStatus = "BLOCKED",
                        actualUsageNote = check.reason,
                        connectionStatus = "DENIED"
                    )
                )
                _connectionTestStatus.value = check.reason
                _isTestingConnection.value = false
                return@launch
            }
            _connectionTestStatus.value = "Testing connection..."
            val keyToUse = apiKey.ifBlank { container.keyStore.getAiApiKey(provider) }
            val result = container.aiApiService.testConnection(provider, endpoint, model, keyToUse)
            val msg = result.fold(
                onSuccess = { it },
                onFailure = { "Connection failed: ${it.message}" }
            )
            container.database.financialAuditDao().insertFinancialLog(
                FinancialAuditEntity(
                    provider = provider.displayName,
                    requestedAction = "Settings Test Connection",
                    estimatedCostUsd = check.estimatedRequestCostUsd,
                    approvalStatus = "EXECUTED",
                    actualUsageNote = msg,
                    connectionStatus = if (result.isSuccess) "CONNECTED" else "ERROR"
                )
            )
            _connectionTestStatus.value = msg
            _isTestingConnection.value = false
        }
    }

    fun saveLocalModel(name: String) {
        viewModelScope.launch { container.settingsStore.updateLocalModel(name.trim()) }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { container.settingsStore.updateLanguage(lang) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.updateTtsEnabled(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.updateBiometricLock(enabled) }
    }

    fun saveMarketProvider(type: MarketProviderType, endpoint: String, apiKey: String) {
        viewModelScope.launch {
            container.keyStore.saveMarketApiKey(apiKey)
            container.settingsStore.updateMarketProvider(type, endpoint.trim())
            _connectionTestStatus.value = "Market provider saved (${type.displayName})."
        }
    }

    fun saveRiskConfig(config: RiskConfig) {
        viewModelScope.launch {
            container.settingsStore.updateRiskConfig(config)
            _connectionTestStatus.value = "Risk & brokerage defaults updated."
        }
    }

    fun resetDataUsage() {
        viewModelScope.launch { container.settingsStore.resetDataUsage() }
    }

    fun clearAllSecrets() {
        container.keyStore.clearAllSecrets()
        _connectionTestStatus.value = "All encrypted API keys cleared from Keystore."
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(container) as T
        }
    }
}
