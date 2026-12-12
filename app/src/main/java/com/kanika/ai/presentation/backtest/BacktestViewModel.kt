package com.kanika.ai.presentation.backtest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kanika.ai.AppContainer
import com.kanika.ai.backtesting.BacktestEngine
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.BacktestConfig
import com.kanika.ai.domain.model.BacktestResult
import com.kanika.ai.domain.model.Timeframe
import com.kanika.ai.market.IndianSymbolRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BacktestViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _csvInput = MutableStateFlow("")
    val csvInput: StateFlow<String> = _csvInput.asStateFlow()

    private val _result = MutableStateFlow<BacktestResult?>(null)
    val result: StateFlow<BacktestResult?> = _result.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    fun updateCsv(text: String) {
        _csvInput.value = text
    }

    fun loadSampleHistoricalCsv() {
        viewModelScope.launch {
            val snap = container.marketRepository.getMarketSnapshot(
                IndianSymbolRegistry.indices.first(),
                Timeframe.M15,
                settings.value
            ).getOrNull() ?: return@launch
            val sb = StringBuilder("timestamp,open,high,low,close,volume\n")
            snap.candles.forEach { c ->
                sb.append("${c.timestamp},${"%.2f".format(c.open)},${"%.2f".format(c.high)},${"%.2f".format(c.low)},${"%.2f".format(c.close)},${c.volume}\n")
            }
            _csvInput.value = sb.toString()
            _status.value = "Loaded ${snap.candles.size} DEMO historical candles."
        }
    }

    fun runBacktest(config: BacktestConfig) {
        val candles = BacktestEngine.parseCsvCandles(_csvInput.value)
        if (candles.size < 30) {
            _status.value = "Provide at least 30 valid CSV candles (timestamp,open,high,low,close,volume)."
            return
        }
        _result.value = BacktestEngine.runBacktest(candles, config)
        _status.value = "Backtest completed on ${candles.size} candles (zero future-candle leakage)."
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BacktestViewModel(container) as T
        }
    }
}
