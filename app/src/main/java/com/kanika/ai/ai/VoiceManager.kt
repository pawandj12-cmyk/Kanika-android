package com.kanika.ai.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.kanika.ai.domain.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class VoiceManager(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentPitch = 1.0f
    private var currentRate = 0.98f
    private val mainHandler = Handler(Looper.getMainLooper())

    private var handsFreeEnabled = false
    private var activeLanguage: AppLanguage = AppLanguage.ENGLISH
    private var onCommandCallback: ((String) -> Unit)? = null
    private var awaitingPostWakeCommand = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isHandsFreeActive = MutableStateFlow(false)
    val isHandsFreeActive: StateFlow<Boolean> = _isHandsFreeActive.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    fun initTts() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            if (ttsReady) {
                tts?.setPitch(currentPitch)
                tts?.setSpeechRate(currentRate)
            }
        }
    }

    fun speak(text: String, language: AppLanguage) {
        if (!ttsReady || text.isBlank()) return
        val locale = if (language == AppLanguage.HINDI) Locale("hi", "IN") else Locale("en", "IN")
        tts?.language = locale
        tts?.speak(text.take(600), TextToSpeech.QUEUE_FLUSH, null, "kanika_tts_${System.currentTimeMillis()}")
    }

    fun isTtsReady(): Boolean = ttsReady

    fun setVoiceTuning(rate: Float, pitch: Float) {
        currentRate = rate.coerceIn(0.6f, 1.6f)
        currentPitch = pitch.coerceIn(0.7f, 1.5f)
        tts?.setSpeechRate(currentRate)
        tts?.setPitch(currentPitch)
    }

    fun previewLocalVoice(language: AppLanguage, rate: Float = currentRate, pitch: Float = currentPitch) {
        setVoiceTuning(rate, pitch)
        val sample = if (language == AppLanguage.HINDI) {
            "नमस्ते, मैं कनिका हूँ। ऑफलाइन लोकल वॉइस इंजन तैयार है।"
        } else {
            "Hello, I am KANIKA. Your local offline voice engine is ready."
        }
        speak(sample, language)
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun startListening(language: AppLanguage, onResult: (String) -> Unit) {
        activeLanguage = language
        onCommandCallback = onResult
        awaitingPostWakeCommand = true
        beginRecognizerSession()
    }

    fun setHandsFreeMode(enabled: Boolean, language: AppLanguage, onCommand: (String) -> Unit) {
        handsFreeEnabled = enabled
        activeLanguage = language
        onCommandCallback = onCommand
        _isHandsFreeActive.value = enabled
        if (enabled) {
            awaitingPostWakeCommand = false
            beginRecognizerSession()
        } else {
            stopListening()
        }
    }

    private fun beginRecognizerSession() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _voiceError.value = "Speech recognition service is not available on this device."
            _isHandsFreeActive.value = false
            handsFreeEnabled = false
            return
        }
        _voiceError.value = null
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        _isListening.value = false
                    }
                    override fun onError(error: Int) {
                        _isListening.value = false
                        if (handsFreeEnabled) {
                            mainHandler.postDelayed({ if (handsFreeEnabled) beginRecognizerSession() }, 800L)
                        } else {
                            _voiceError.value = "Voice input error (code $error). Try again."
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty().trim()
                        if (text.isNotBlank()) {
                            handleRecognizedText(text)
                        } else if (handsFreeEnabled) {
                            mainHandler.postDelayed({ if (handsFreeEnabled) beginRecognizerSession() }, 500L)
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLanguage.speechLocale)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        }
    }

    private fun handleRecognizedText(text: String) {
        if (awaitingPostWakeCommand && !handsFreeEnabled) {
            awaitingPostWakeCommand = false
            onCommandCallback?.invoke(text)
            return
        }

        if (VoiceCommandRouter.containsWakeWord(text)) {
            val remainder = VoiceCommandRouter.stripWakeWord(text)
            if (remainder.isNotBlank()) {
                onCommandCallback?.invoke(remainder)
                if (handsFreeEnabled) {
                    mainHandler.postDelayed({ if (handsFreeEnabled) beginRecognizerSession() }, 900L)
                }
            } else {
                // Wake word heard alone: chime via TTS and listen for actual command
                speak(if (activeLanguage == AppLanguage.HINDI) "जी बोलिए" else "Yes, listening", activeLanguage)
                awaitingPostWakeCommand = true
                mainHandler.postDelayed({ if (handsFreeEnabled) beginRecognizerSession() }, 900L)
            }
        } else if (awaitingPostWakeCommand) {
            awaitingPostWakeCommand = false
            onCommandCallback?.invoke(text)
            if (handsFreeEnabled) {
                mainHandler.postDelayed({ if (handsFreeEnabled) beginRecognizerSession() }, 900L)
            }
        } else if (handsFreeEnabled) {
            mainHandler.postDelayed({ if (handsFreeEnabled) beginRecognizerSession() }, 500L)
        }
    }

    fun stopListening() {
        handsFreeEnabled = false
        _isHandsFreeActive.value = false
        _isListening.value = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.stopListening()
    }

    fun release() {
        stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
