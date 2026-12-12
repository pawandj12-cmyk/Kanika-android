package com.kanika.ai

import android.app.Application
import com.kanika.ai.ai.AiOrchestrator
import com.kanika.ai.ai.VoiceManager
import com.kanika.ai.database.KanikaDatabase
import com.kanika.ai.market.MarketDataRepository
import com.kanika.ai.market.NewsAndFundamentalRepository
import com.kanika.ai.network.AiApiService
import com.kanika.ai.network.QuantBackendClient
import com.kanika.ai.papertrading.PaperTradingEngine
import com.kanika.ai.scanner.StockScannerEngine
import com.kanika.ai.settings.SecureKeyStore
import com.kanika.ai.settings.SettingsDataStore

class AppContainer(application: Application) {
    val appContext: Application = application
    val database: KanikaDatabase = KanikaDatabase.getInstance(application)
    val keyStore: SecureKeyStore = SecureKeyStore(application)
    val settingsStore: SettingsDataStore = SettingsDataStore(application)
    val aiApiService: AiApiService = AiApiService()
    val quantBackendClient: QuantBackendClient = QuantBackendClient()
    val aiOrchestrator: AiOrchestrator = AiOrchestrator(
        context = application,
        apiService = aiApiService,
        keyStore = keyStore,
        settingsStore = settingsStore,
        aiAuditDao = database.aiAuditDao(),
        financialAuditDao = database.financialAuditDao()
    )
    val voiceManager: VoiceManager = VoiceManager(application).apply { initTts() }
    val newsRepository: NewsAndFundamentalRepository = NewsAndFundamentalRepository()
    val marketRepository: MarketDataRepository = MarketDataRepository(database.watchlistDao(), keyStore, newsRepository)
    val stockScannerEngine: StockScannerEngine = StockScannerEngine(marketRepository)
    val paperTradingEngine: PaperTradingEngine = PaperTradingEngine(database.paperTradingDao())
}

class KanikaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        super.onTerminate()
        container.voiceManager.release()
    }
}
