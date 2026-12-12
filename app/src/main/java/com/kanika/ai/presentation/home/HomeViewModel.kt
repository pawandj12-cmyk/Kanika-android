package com.kanika.ai.presentation.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kanika.ai.AppContainer
import com.kanika.ai.ai.VoiceAction
import com.kanika.ai.ai.VoiceCommandRouter
import com.kanika.ai.automation.AppControlEngine
import com.kanika.ai.automation.PendingWhatsAppMessage
import com.kanika.ai.automation.PersonalAutomationRouter
import com.kanika.ai.automation.WhatsAppCommandHelper
import com.kanika.ai.database.ConversationEntity
import com.kanika.ai.database.MessageEntity
import com.kanika.ai.domain.model.AppLanguage
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.ChatMessage
import com.kanika.ai.domain.model.Conversation
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.navigation.NavRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val chatDao = container.database.chatDao()

    private val _activeConversationId = MutableStateFlow<Long?>(null)
    val activeConversationId: StateFlow<Long?> = _activeConversationId.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _isOnline = MutableStateFlow(container.aiOrchestrator.isNetworkAvailable())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _pendingWhatsApp = MutableStateFlow<PendingWhatsAppMessage?>(null)
    val pendingWhatsApp: StateFlow<PendingWhatsAppMessage?> = _pendingWhatsApp.asStateFlow()

    val isListening: StateFlow<Boolean> = container.voiceManager.isListening
    val isHandsFreeActive: StateFlow<Boolean> = container.voiceManager.isHandsFreeActive
    val voiceError: StateFlow<String?> = container.voiceManager.voiceError

    val settings: StateFlow<AppSettings> = container.settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val conversations: StateFlow<List<Conversation>> = chatDao.observeConversations()
        .map { list -> list.map { Conversation(it.id, it.title, it.createdAt, it.updatedAt) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<ChatMessage>> = _activeConversationId
        .flatMapLatest { cid ->
            if (cid == null) flowOf(emptyList())
            else chatDao.observeMessages(cid).map { list ->
                list.map {
                    ChatMessage(
                        id = it.id,
                        conversationId = it.conversationId,
                        role = it.role,
                        content = it.content,
                        timestamp = it.timestamp,
                        providerUsed = it.providerUsed,
                        isError = it.isError
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isAiConnected: StateFlow<Boolean> = combine(settings, isOnline) { s, _ ->
        container.aiOrchestrator.isAiConnected(s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            conversations.collect { list ->
                if (_activeConversationId.value == null && list.isNotEmpty()) {
                    _activeConversationId.value = list.first().id
                }
            }
        }
    }

    fun refreshConnectivity() {
        _isOnline.value = container.aiOrchestrator.isNetworkAvailable()
    }

    fun selectConversation(id: Long) {
        _activeConversationId.value = id
    }

    fun startNewConversation() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id = chatDao.insertConversation(
                ConversationEntity(title = "New Conversation", createdAt = now, updatedAt = now)
            )
            _activeConversationId.value = id
        }
    }

    fun clearCurrentChat() {
        val cid = _activeConversationId.value ?: return
        viewModelScope.launch {
            chatDao.clearConversationMessages(cid)
        }
    }

    fun toggleLanguage() {
        val next = if (settings.value.language == AppLanguage.ENGLISH) {
            AppLanguage.HINDI
        } else {
            AppLanguage.ENGLISH
        }
        viewModelScope.launch {
            container.settingsStore.updateLanguage(next)
        }
    }

    fun setThemePreset(preset: KanikaThemePreset) {
        viewModelScope.launch {
            container.settingsStore.updateThemePreset(preset)
        }
    }

    fun confirmWhatsAppSend() {
        val pending = _pendingWhatsApp.value ?: return
        _pendingWhatsApp.value = null
        val status = WhatsAppCommandHelper.openWhatsAppAfterConfirmation(container.appContext, pending)
        appendSystemStatus("WhatsApp Action", status)
    }

    fun dismissWhatsApp() {
        _pendingWhatsApp.value = null
    }

    fun handleVoiceSpoken(
        spokenText: String,
        onNavigate: (NavRoute) -> Unit,
        onOpenStock: (StockSymbol) -> Unit
    ) {
        when (val action = VoiceCommandRouter.route(spokenText)) {
            is VoiceAction.Navigate -> onNavigate(action.route)
            is VoiceAction.OpenStock -> onOpenStock(action.symbol)
            is VoiceAction.SwitchTheme -> setThemePreset(action.preset)
            is VoiceAction.SwitchLanguage -> viewModelScope.launch {
                container.settingsStore.updateLanguage(action.language)
            }
            is VoiceAction.WhatsAppCommand -> {
                _pendingWhatsApp.value = WhatsAppCommandHelper.prepareMessage(
                    container.appContext,
                    action.contactQuery,
                    action.messageText
                )
            }
            is VoiceAction.LaunchApp -> {
                val status = AppControlEngine.launchApp(container.appContext, action.appQuery)
                appendSystemStatus("App Control", status)
            }
            is VoiceAction.PlayStoreSearch -> {
                val status = AppControlEngine.openPlayStoreSearch(container.appContext, action.appQuery)
                appendSystemStatus("Play Store", status)
            }
            is VoiceAction.UninstallApp -> {
                val status = AppControlEngine.requestUninstallApp(container.appContext, action.appQuery)
                appendSystemStatus("App Uninstall", status)
            }
            is VoiceAction.OpenScanner -> onNavigate(NavRoute.Scanner)
            is VoiceAction.DeviceAutomation -> {
                val status = PersonalAutomationRouter.execute(container.appContext, action.command)
                appendSystemStatus("Personal Automation", status)
            }
            VoiceAction.NewChat -> startNewConversation()
            VoiceAction.ClearChat -> clearCurrentChat()
            is VoiceAction.SendToAi -> sendMessage(action.prompt)
        }
    }

    private fun appendSystemStatus(source: String, status: String) {
        viewModelScope.launch {
            val cid = ensureActiveConversation(source)
            chatDao.insertMessage(
                MessageEntity(
                    conversationId = cid,
                    role = "assistant",
                    content = status,
                    timestamp = System.currentTimeMillis(),
                    providerUsed = source,
                    isError = false
                )
            )
            if (settings.value.ttsEnabled) {
                container.voiceManager.speak(status, settings.value.language)
            }
        }
    }

    fun toggleHandsFree(
        onNavigate: (NavRoute) -> Unit,
        onOpenStock: (StockSymbol) -> Unit
    ) {
        val next = !isHandsFreeActive.value
        viewModelScope.launch { container.settingsStore.updateHandsFreeWakeWord(next) }
        container.voiceManager.setHandsFreeMode(next, settings.value.language) { spoken ->
            handleVoiceSpoken(spoken, onNavigate, onOpenStock)
        }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _isGenerating.value) return
        refreshConnectivity()

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            try {
                val cid = ensureActiveConversation(text.take(36))
                val now = System.currentTimeMillis()
                chatDao.insertMessage(
                    MessageEntity(
                        conversationId = cid,
                        role = "user",
                        content = text,
                        timestamp = now,
                        providerUsed = "User",
                        isError = false
                    )
                )
                chatDao.updateConversation(cid, text.take(36), now)

                val history = messages.value
                val reply = container.aiOrchestrator.generateChatReply(text, history, settings.value)
                chatDao.insertMessage(
                    MessageEntity(
                        conversationId = cid,
                        role = "assistant",
                        content = reply.text,
                        timestamp = System.currentTimeMillis(),
                        providerUsed = reply.providerUsed,
                        isError = reply.isError
                    )
                )
                if (settings.value.ttsEnabled && !reply.isError) {
                    container.voiceManager.speak(reply.text, settings.value.language)
                }
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun analyzeChartImage(uri: Uri, rawPrompt: String, context: Context) {
        if (_isGenerating.value) return
        refreshConnectivity()
        val userPrompt = rawPrompt.trim().ifBlank { "Analyze this screen or chart screenshot (key insights, levels, or actions)" }

        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            try {
                val base64Jpeg = encodeUriToJpegBase64(context, uri)
                if (base64Jpeg == null) {
                    val cid = ensureActiveConversation("Phone Intelligence")
                    chatDao.insertMessage(
                        MessageEntity(
                            conversationId = cid,
                            role = "assistant",
                            content = "Unable to read the selected image.",
                            timestamp = System.currentTimeMillis(),
                            providerUsed = "Vision Error",
                            isError = true
                        )
                    )
                    return@launch
                }

                val cid = ensureActiveConversation("Phone Intelligence")
                val now = System.currentTimeMillis()
                chatDao.insertMessage(
                    MessageEntity(
                        conversationId = cid,
                        role = "user",
                        content = "[Phone/Chart Vision] $userPrompt",
                        timestamp = now,
                        providerUsed = "User",
                        isError = false
                    )
                )
                chatDao.updateConversation(cid, "Phone Intelligence", now)

                val reply = container.aiOrchestrator.analyzeChartScreenshot(base64Jpeg, userPrompt, settings.value)
                chatDao.insertMessage(
                    MessageEntity(
                        conversationId = cid,
                        role = "assistant",
                        content = reply.text,
                        timestamp = System.currentTimeMillis(),
                        providerUsed = reply.providerUsed,
                        isError = reply.isError
                    )
                )
                if (settings.value.ttsEnabled && !reply.isError) {
                    container.voiceManager.speak(reply.text, settings.value.language)
                }
            } finally {
                _isGenerating.value = false
            }
        }
    }

    private suspend fun encodeUriToJpegBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri) ?: return@runCatching null
            val original = stream.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
            val maxDim = 1280
            val scaled = if (original.width > maxDim || original.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height)
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * ratio).toInt().coerceAtLeast(1),
                    (original.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                original
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            if (scaled !== original) scaled.recycle()
            original.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        _isGenerating.value = false
        container.voiceManager.stopSpeaking()
    }

    fun regenerateLastResponse() {
        if (_isGenerating.value) return
        val current = messages.value
        val lastUser = current.lastOrNull { it.role == "user" } ?: return
        val lastAssistant = current.lastOrNull { it.role == "assistant" }
        viewModelScope.launch {
            if (lastAssistant != null && lastAssistant.timestamp >= lastUser.timestamp) {
                chatDao.deleteMessage(lastAssistant.id)
            }
            val cid = _activeConversationId.value ?: return@launch
            _isGenerating.value = true
            try {
                val history = chatDao.getMessagesOnce(cid).dropLast(1).map {
                    ChatMessage(it.id, it.conversationId, it.role, it.content, it.timestamp, it.providerUsed, it.isError)
                }
                val reply = container.aiOrchestrator.generateChatReply(lastUser.content, history, settings.value)
                chatDao.insertMessage(
                    MessageEntity(
                        conversationId = cid,
                        role = "assistant",
                        content = reply.text,
                        timestamp = System.currentTimeMillis(),
                        providerUsed = reply.providerUsed,
                        isError = reply.isError
                    )
                )
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun startVoiceCommand(onTranscribed: (String) -> Unit) {
        container.voiceManager.startListening(settings.value.language) { recognized ->
            onTranscribed(recognized)
        }
    }

    fun stopVoice() {
        container.voiceManager.stopListening()
    }

    fun speakMessage(text: String) {
        container.voiceManager.speak(text, settings.value.language)
    }

    private suspend fun ensureActiveConversation(title: String): Long {
        val existing = _activeConversationId.value
        if (existing != null) return existing
        val now = System.currentTimeMillis()
        val id = chatDao.insertConversation(
            ConversationEntity(title = title.ifBlank { "New Chat" }, createdAt = now, updatedAt = now)
        )
        _activeConversationId.value = id
        return id
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(container) as T
        }
    }
}
