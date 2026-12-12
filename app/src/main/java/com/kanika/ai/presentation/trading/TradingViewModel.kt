package com.kanika.ai.presentation.trading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kanika.ai.AppContainer
import com.kanika.ai.database.TradeJournalEntity
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.PaperPosition
import com.kanika.ai.domain.model.PaperTrade
import com.kanika.ai.domain.model.PositionSizeResult
import com.kanika.ai.papertrading.PaperPortfolioStats
import com.kanika.ai.papertrading.PaperTradingEngine
import com.kanika.ai.risk.RiskCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TradingViewModel(private val container: AppContainer) : ViewModel() {

    private val journalDao = container.database.tradeJournalDao()

    val settings: StateFlow<AppSettings> = container.settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val openPositions: StateFlow<List<PaperPosition>> = container.paperTradingEngine.observeOpenPositions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tradeHistory: StateFlow<List<PaperTrade>> = container.paperTradingEngine.observeTradeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val journalEntries: StateFlow<List<TradeJournalEntity>> = journalDao.observeJournal()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val portfolioStats: StateFlow<PaperPortfolioStats> = combine(settings, tradeHistory) { s, trades ->
        PaperTradingEngine.computePortfolioStats(s.riskConfig.capital, trades)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PaperPortfolioStats(100000.0, 0.0, 0, 0.0, 0.0)
    )

    private val _riskPreview = MutableStateFlow<PositionSizeResult?>(null)
    val riskPreview: StateFlow<PositionSizeResult?> = _riskPreview.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun calculateRisk(entry: Double, stopLoss: Double, target: Double) {
        val todayLoss = tradeHistory.value.filter { it.netPnl < 0 }.sumOf { -it.netPnl }
        _riskPreview.value = RiskCalculator.calculatePositionSize(
            config = settings.value.riskConfig,
            entryPrice = entry,
            stopLossPrice = stopLoss,
            targetPrice = target,
            currentOpenPositions = openPositions.value.size,
            todayRealizedLoss = todayLoss
        )
    }

    fun placePaperOrder(
        symbol: String,
        side: String,
        qty: Int,
        entry: Double,
        stopLoss: Double,
        target: Double
    ) {
        viewModelScope.launch {
            val res = container.paperTradingEngine.openPaperOrder(
                symbol = symbol.uppercase(),
                side = side,
                quantity = qty,
                entryPrice = entry,
                stopLoss = stopLoss,
                targetPrice = target,
                riskConfig = settings.value.riskConfig
            )
            _statusMessage.value = res.fold(
                onSuccess = { "Paper $side order opened for $symbol (Qty: $qty)" },
                onFailure = { it.message ?: "Order rejected" }
            )
        }
    }

    fun closePaperPosition(position: PaperPosition, exitPrice: Double) {
        viewModelScope.launch {
            val trade = container.paperTradingEngine.closePosition(position, exitPrice, settings.value.riskConfig)
            _statusMessage.value = "Closed ${trade.symbol}: Net P&L ₹${"%.2f".format(trade.netPnl)}"
        }
    }

    fun addJournalNote(symbol: String, bias: String, notes: String, entry: Double, sl: Double, target: Double) {
        if (symbol.isBlank() || notes.isBlank()) return
        viewModelScope.launch {
            journalDao.insertEntry(
                TradeJournalEntity(
                    symbol = symbol.uppercase(),
                    setupNotes = notes,
                    bias = bias,
                    riskPercent = settings.value.riskConfig.riskPerTradePercent,
                    plannedEntry = entry,
                    stopLoss = sl,
                    target = target,
                    createdAt = System.currentTimeMillis()
                )
            )
            _statusMessage.value = "Saved trade journal entry for ${symbol.uppercase()}"
        }
    }

    fun resetPaperAccount() {
        viewModelScope.launch {
            container.paperTradingEngine.resetAccount()
            _statusMessage.value = "Paper trading account reset."
        }
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TradingViewModel(container) as T
        }
    }
}
