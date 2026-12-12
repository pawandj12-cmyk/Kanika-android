package com.kanika.ai.presentation.market

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kanika.ai.AppContainer
import com.kanika.ai.alerts.NotificationHelper
import com.kanika.ai.database.PriceAlertEntity
import com.kanika.ai.domain.model.AlertCondition
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.MarketQuote
import com.kanika.ai.domain.model.MarketSnapshot
import com.kanika.ai.domain.model.MarketStatus
import com.kanika.ai.domain.model.MultiAiAnalysisReport
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.domain.model.Timeframe
import com.kanika.ai.market.IndianSymbolRegistry
import com.kanika.ai.network.BackendQuantSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MarketViewModel(private val container: AppContainer) : ViewModel() {

    private val alertDao = container.database.alertDao()

    val settings: StateFlow<AppSettings> = container.settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val watchlist: StateFlow<List<StockSymbol>> = container.marketRepository.observeWatchlist()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), IndianSymbolRegistry.equities.take(5))

    val alerts: StateFlow<List<PriceAlertEntity>> = alertDao.observeAlerts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _indexQuotes = MutableStateFlow<List<MarketQuote>>(emptyList())
    val indexQuotes: StateFlow<List<MarketQuote>> = _indexQuotes.asStateFlow()

    private val _selectedSymbol = MutableStateFlow(IndianSymbolRegistry.indices.first())
    val selectedSymbol: StateFlow<StockSymbol> = _selectedSymbol.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(Timeframe.M15)
    val selectedTimeframe: StateFlow<Timeframe> = _selectedTimeframe.asStateFlow()

    private val _snapshot = MutableStateFlow<MarketSnapshot?>(null)
    val snapshot: StateFlow<MarketSnapshot?> = _snapshot.asStateFlow()

    private val _marketStatus = MutableStateFlow(MarketStatus.DEMO)
    val marketStatus: StateFlow<MarketStatus> = _marketStatus.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<StockSymbol>>(emptyList())
    val searchResults: StateFlow<List<StockSymbol>> = _searchResults.asStateFlow()

    private val _multiAiReport = MutableStateFlow<MultiAiAnalysisReport?>(null)
    val multiAiReport: StateFlow<MultiAiAnalysisReport?> = _multiAiReport.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isAnalyzingMultiAi = MutableStateFlow(false)
    val isAnalyzingMultiAi: StateFlow<Boolean> = _isAnalyzingMultiAi.asStateFlow()

    private val _quantSummary = MutableStateFlow<BackendQuantSummary?>(null)
    val quantSummary: StateFlow<BackendQuantSummary?> = _quantSummary.asStateFlow()

    private val _isAnalyzingQuant = MutableStateFlow(false)
    val isAnalyzingQuant: StateFlow<Boolean> = _isAnalyzingQuant.asStateFlow()

    private val _quantError = MutableStateFlow<String?>(null)
    val quantError: StateFlow<String?> = _quantError.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _triggeredAlertBanner = MutableStateFlow<String?>(null)
    val triggeredAlertBanner: StateFlow<String?> = _triggeredAlertBanner.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            val currentSettings = settings.value
            val indices = container.marketRepository.getIndexQuotes(currentSettings)
            _indexQuotes.value = indices
            loadSnapshot(_selectedSymbol.value, _selectedTimeframe.value, currentSettings)
            _isLoading.value = false
        }
    }

    fun selectSymbol(symbol: StockSymbol) {
        _selectedSymbol.value = symbol
        _multiAiReport.value = null
        viewModelScope.launch {
            _isLoading.value = true
            loadSnapshot(symbol, _selectedTimeframe.value, settings.value)
            _isLoading.value = false
        }
    }

    fun selectTimeframe(tf: Timeframe) {
        _selectedTimeframe.value = tf
        _multiAiReport.value = null
        viewModelScope.launch {
            _isLoading.value = true
            loadSnapshot(_selectedSymbol.value, tf, settings.value)
            _isLoading.value = false
        }
    }

    fun updateSearchQuery(q: String) {
        _searchQuery.value = q
        _searchResults.value = if (q.isBlank()) emptyList() else IndianSymbolRegistry.findByQuery(q)
    }

    fun toggleWatchlist(symbol: StockSymbol) {
        viewModelScope.launch {
            val exists = watchlist.value.any { it.nseSymbol == symbol.nseSymbol }
            if (exists) container.marketRepository.removeFromWatchlist(symbol.nseSymbol)
            else container.marketRepository.addToWatchlist(symbol)
        }
    }

    fun addAlert(condition: AlertCondition, threshold: Double) {
        val sym = _selectedSymbol.value.nseSymbol
        viewModelScope.launch {
            alertDao.insertAlert(
                PriceAlertEntity(
                    symbol = sym,
                    condition = condition.name,
                    threshold = threshold,
                    isActive = true
                )
            )
        }
    }

    fun deleteAlert(id: Long) {
        viewModelScope.launch { alertDao.deleteAlert(id) }
    }

    fun dismissAlertBanner() {
        _triggeredAlertBanner.value = null
    }

    fun runPythonQuantAnalysis() {
        val snap = _snapshot.value ?: return
        val baseUrl = settings.value.backendEndpoint.trim()
        if (baseUrl.isBlank()) {
            _quantError.value = "Quant Backend URL not configured in Settings (e.g. http://10.0.2.2:8000 for Emulator)."
            return
        }
        viewModelScope.launch {
            _isAnalyzingQuant.value = true
            _quantError.value = null
            val apiKey = container.keyStore.getBackendApiKey()
            val res = container.quantBackendClient.analyzeQuant(baseUrl, snap.candles, apiKey)
            res.fold(
                onSuccess = { summary -> _quantSummary.value = summary },
                onFailure = { err -> _quantError.value = err.message ?: "Quant Backend unreachable." }
            )
            _isAnalyzingQuant.value = false
        }
    }

    fun runMultiAiConsensus() {
        val snap = _snapshot.value ?: return
        viewModelScope.launch {
            _isAnalyzingMultiAi.value = true
            _multiAiReport.value = container.aiOrchestrator.runMultiAiAnalysis(snap, settings.value)
            _isAnalyzingMultiAi.value = false
        }
    }

    private suspend fun loadSnapshot(symbol: StockSymbol, tf: Timeframe, currentSettings: AppSettings) {
        val result = container.marketRepository.getMarketSnapshot(symbol, tf, currentSettings)
        result.fold(
            onSuccess = { snap ->
                _snapshot.value = snap
                _marketStatus.value = container.marketRepository.getCurrentMarketStatus(snap.quote.isDemo)
                _errorMessage.value = null
                evaluateActiveAlerts(snap, currentSettings)
            },
            onFailure = { err ->
                _errorMessage.value = err.message ?: "Failed to load market snapshot."
            }
        )
    }

    private suspend fun evaluateActiveAlerts(snap: MarketSnapshot, currentSettings: AppSettings) {
        val active = alertDao.getActiveAlertsOnce()
        val sym = snap.quote.symbol.nseSymbol
        val price = snap.quote.currentPrice
        val rsi = snap.indicators.rsi14

        for (alert in active) {
            if (alert.symbol != sym) continue
            val cond = runCatching { AlertCondition.valueOf(alert.condition) }.getOrNull() ?: continue
            val hit = when (cond) {
                AlertCondition.PRICE_ABOVE -> price >= alert.threshold
                AlertCondition.PRICE_BELOW -> price <= alert.threshold
                AlertCondition.RSI_ABOVE -> rsi != null && rsi >= alert.threshold
                AlertCondition.RSI_BELOW -> rsi != null && rsi <= alert.threshold
            }
            if (hit) {
                alertDao.deactivateAlert(alert.id)
                val title = "KANIKA Alert: $sym (${cond.label})"
                val body = "Triggered at ₹${"%.2f".format(price)}" +
                    (rsi?.let { " | RSI(14): ${"%.1f".format(it)}" } ?: "") +
                    " (Threshold: ${"%.2f".format(alert.threshold)})"
                _triggeredAlertBanner.value = "$title — $body"
                NotificationHelper.notifyPriceAlert(container.appContext, alert.id.toInt(), title, body)
                if (currentSettings.ttsEnabled) {
                    container.voiceManager.speak("$sym alert triggered at ${"%.0f".format(price)}", currentSettings.language)
                }
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MarketViewModel(container) as T
        }
    }
}
