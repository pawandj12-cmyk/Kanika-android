package com.kanika.ai.ai

import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Base64
import java.util.concurrent.TimeUnit

enum class VoiceProviderType(val displayName: String, val isLocal: Boolean) {
    LOCAL_ANDROID_TTS("Local Android Neural TTS", isLocal = true),
    ELEVENLABS("ElevenLabs Studio Adapter", isLocal = false),
    GOOGLE_CLOUD_TTS("Google Cloud TTS Adapter", isLocal = false),
    AZURE_SPEECH("Azure Neural Speech Adapter", isLocal = false),
    OPEN_SOURCE_TTS("Open-Source Piper / XTTS Adapter", isLocal = true)
}

enum class VoiceAdapterStatus {
    ACTIVE,
    MANUAL_SETUP_REQUIRED,
    FUTURE_WORKSTATION
}

data class VoiceProfile(
    val id: String,
    val displayName: String,
    val languageTag: String,
    val providerType: VoiceProviderType,
    val styleLabel: String,
    val status: VoiceAdapterStatus,
    val customImportSupported: Boolean = false
)

interface VoiceProviderAdapter {
    val providerType: VoiceProviderType
    val status: VoiceAdapterStatus
    val requiresFinancialApproval: Boolean
    fun isConfigured(apiKey: String = "", endpoint: String = ""): Boolean
    fun buildPreviewUtterance(sampleText: String): String
    suspend fun testConnection(apiKey: String = "", endpoint: String = ""): Result<String>
    suspend fun synthesizeSpeech(
        text: String,
        languageTag: String = "hi-IN",
        voiceId: String = "",
        apiKey: String = "",
        endpoint: String = ""
    ): Result<ByteArray>
}

object VoiceStudioRegistry {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val profiles = listOf(
        VoiceProfile(
            id = "kanika_hi_in_default",
            displayName = "KANIKA Hindi (Default Local)",
            languageTag = "hi-IN",
            providerType = VoiceProviderType.LOCAL_ANDROID_TTS,
            styleLabel = "Clear Conversational Hindi/Hinglish",
            status = VoiceAdapterStatus.ACTIVE
        ),
        VoiceProfile(
            id = "kanika_en_in_default",
            displayName = "KANIKA English (India Local)",
            languageTag = "en-IN",
            providerType = VoiceProviderType.LOCAL_ANDROID_TTS,
            styleLabel = "Neutral Technical Assistant",
            status = VoiceAdapterStatus.ACTIVE
        ),
        VoiceProfile(
            id = "kanika_elevenlabs_slot",
            displayName = "ElevenLabs Custom Voice Slot",
            languageTag = "multi",
            providerType = VoiceProviderType.ELEVENLABS,
            styleLabel = "User-Authorized Studio Voice (No Celebrity Cloning)",
            status = VoiceAdapterStatus.MANUAL_SETUP_REQUIRED,
            customImportSupported = true
        ),
        VoiceProfile(
            id = "kanika_gcloud_slot",
            displayName = "Google Cloud WaveNet / Journey Slot",
            languageTag = "hi-IN / en-IN",
            providerType = VoiceProviderType.GOOGLE_CLOUD_TTS,
            styleLabel = "Cloud Neural Synthesis (Requires FinancialGuard Approval)",
            status = VoiceAdapterStatus.MANUAL_SETUP_REQUIRED
        ),
        VoiceProfile(
            id = "kanika_azure_slot",
            displayName = "Azure Neural Voice Slot",
            languageTag = "hi-IN / en-IN",
            providerType = VoiceProviderType.AZURE_SPEECH,
            styleLabel = "Enterprise Speech Adapter",
            status = VoiceAdapterStatus.MANUAL_SETUP_REQUIRED
        ),
        VoiceProfile(
            id = "kanika_opensource_local",
            displayName = "Open-Source Piper / XTTS Workstation Slot",
            languageTag = "multi",
            providerType = VoiceProviderType.OPEN_SOURCE_TTS,
            styleLabel = "Offline High-VRAM Workstation Voice Server",
            status = VoiceAdapterStatus.FUTURE_WORKSTATION,
            customImportSupported = true
        )
    )

    fun getAllProfiles(): List<VoiceProfile> = profiles

    fun getActiveLocalProfiles(): List<VoiceProfile> =
        profiles.filter { it.status == VoiceAdapterStatus.ACTIVE }

    fun getAdapter(type: VoiceProviderType): VoiceProviderAdapter =
        getAdapters().first { it.providerType == type }

    fun getAdapters(): List<VoiceProviderAdapter> = listOf(
        object : VoiceProviderAdapter {
            override val providerType = VoiceProviderType.LOCAL_ANDROID_TTS
            override val status = VoiceAdapterStatus.ACTIVE
            override val requiresFinancialApproval = false
            override fun isConfigured(apiKey: String, endpoint: String) = true
            override fun buildPreviewUtterance(sampleText: String) =
                sampleText.ifBlank { "नमस्ते, मैं कनिका हूँ। लोकल वॉइस सिस्टम सक्रिय है।" }

            override suspend fun testConnection(apiKey: String, endpoint: String): Result<String> =
                Result.success("Local Android Neural TTS engine ready (Offline).")

            override suspend fun synthesizeSpeech(
                text: String,
                languageTag: String,
                voiceId: String,
                apiKey: String,
                endpoint: String
            ): Result<ByteArray> = Result.failure(
                UnsupportedOperationException("Use VoiceManager.speak() for direct on-device Android TTS playback.")
            )
        },
        object : VoiceProviderAdapter {
            override val providerType = VoiceProviderType.ELEVENLABS
            override val status = VoiceAdapterStatus.MANUAL_SETUP_REQUIRED
            override val requiresFinancialApproval = true
            override fun isConfigured(apiKey: String, endpoint: String) = apiKey.isNotBlank()
            override fun buildPreviewUtterance(sampleText: String) =
                sampleText.ifBlank { "Hello, this is KANIKA Voice Studio via ElevenLabs." }

            override suspend fun testConnection(apiKey: String, endpoint: String): Result<String> =
                withContext(Dispatchers.IO) {
                    if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key required."))
                    runCatching {
                        val req = Request.Builder()
                            .url("https://api.elevenlabs.io/v1/voices")
                            .addHeader("xi-api-key", apiKey.trim())
                            .get()
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("ElevenLabs HTTP ${resp.code}")
                            "ElevenLabs connected (HTTP ${resp.code})."
                        }
                    }
                }

            override suspend fun synthesizeSpeech(
                text: String,
                languageTag: String,
                voiceId: String,
                apiKey: String,
                endpoint: String
            ): Result<ByteArray> = withContext(Dispatchers.IO) {
                if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("ElevenLabs API key required."))
                val targetVoice = voiceId.ifBlank { "21m00Tcm4TlvDq8ikWAM" }
                runCatching {
                    val payload = gson.toJson(
                        mapOf(
                            "text" to text,
                            "model_id" to "eleven_multilingual_v2"
                        )
                    )
                    val req = Request.Builder()
                        .url("https://api.elevenlabs.io/v1/text-to-speech/$targetVoice")
                        .addHeader("xi-api-key", apiKey.trim())
                        .addHeader("Accept", "audio/mpeg")
                        .post(payload.toRequestBody(jsonMedia))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("ElevenLabs TTS HTTP ${resp.code}")
                        resp.body?.bytes() ?: error("Empty audio response")
                    }
                }
            }
        },
        object : VoiceProviderAdapter {
            override val providerType = VoiceProviderType.GOOGLE_CLOUD_TTS
            override val status = VoiceAdapterStatus.MANUAL_SETUP_REQUIRED
            override val requiresFinancialApproval = true
            override fun isConfigured(apiKey: String, endpoint: String) = apiKey.isNotBlank()
            override fun buildPreviewUtterance(sampleText: String) =
                sampleText.ifBlank { "नमस्ते, मैं कनिका हूँ।" }

            override suspend fun testConnection(apiKey: String, endpoint: String): Result<String> =
                withContext(Dispatchers.IO) {
                    if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Google Cloud TTS API key required."))
                    runCatching {
                        val req = Request.Builder()
                            .url("https://texttospeech.googleapis.com/v1/voices?key=${apiKey.trim()}")
                            .get()
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("Google Cloud TTS HTTP ${resp.code}")
                            "Google Cloud TTS connected (HTTP ${resp.code})."
                        }
                    }
                }

            override suspend fun synthesizeSpeech(
                text: String,
                languageTag: String,
                voiceId: String,
                apiKey: String,
                endpoint: String
            ): Result<ByteArray> = withContext(Dispatchers.IO) {
                if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Google Cloud TTS API key required."))
                runCatching {
                    val payload = gson.toJson(
                        mapOf(
                            "input" to mapOf("text" to text),
                            "voice" to mapOf("languageCode" to languageTag.ifBlank { "hi-IN" }),
                            "audioConfig" to mapOf("audioEncoding" to "MP3")
                        )
                    )
                    val req = Request.Builder()
                        .url("https://texttospeech.googleapis.com/v1/text:synthesize?key=${apiKey.trim()}")
                        .post(payload.toRequestBody(jsonMedia))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Google Cloud TTS HTTP ${resp.code}")
                        val raw = resp.body?.string().orEmpty()
                        val audioB64 = JsonParser.parseString(raw).asJsonObject.get("audioContent")?.asString
                            ?: error("Missing audioContent")
                        Base64.getDecoder().decode(audioB64)
                    }
                }
            }
        },
        object : VoiceProviderAdapter {
            override val providerType = VoiceProviderType.AZURE_SPEECH
            override val status = VoiceAdapterStatus.MANUAL_SETUP_REQUIRED
            override val requiresFinancialApproval = true
            override fun isConfigured(apiKey: String, endpoint: String) =
                apiKey.isNotBlank() && endpoint.isNotBlank()

            override fun buildPreviewUtterance(sampleText: String) =
                sampleText.ifBlank { "Hello from KANIKA Azure Speech adapter." }

            override suspend fun testConnection(apiKey: String, endpoint: String): Result<String> =
                withContext(Dispatchers.IO) {
                    if (apiKey.isBlank() || endpoint.isBlank()) {
                        return@withContext Result.failure(IllegalArgumentException("Azure Speech key & region endpoint required."))
                    }
                    runCatching {
                        val clean = endpoint.trim().trimEnd('/')
                        val req = Request.Builder()
                            .url("$clean/cognitiveservices/voices/list")
                            .addHeader("Ocp-Apim-Subscription-Key", apiKey.trim())
                            .get()
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("Azure Speech HTTP ${resp.code}")
                            "Azure Speech connected (HTTP ${resp.code})."
                        }
                    }
                }

            override suspend fun synthesizeSpeech(
                text: String,
                languageTag: String,
                voiceId: String,
                apiKey: String,
                endpoint: String
            ): Result<ByteArray> = withContext(Dispatchers.IO) {
                if (apiKey.isBlank() || endpoint.isBlank()) {
                    return@withContext Result.failure(IllegalArgumentException("Azure Speech key & region endpoint required."))
                }
                runCatching {
                    val clean = endpoint.trim().trimEnd('/')
                    val ssml = """<speak version='1.0' xml:lang='$languageTag'><voice name='${voiceId.ifBlank { "hi-IN-SwaraNeural" }}'>$text</voice></speak>"""
                    val req = Request.Builder()
                        .url("$clean/cognitiveservices/v1")
                        .addHeader("Ocp-Apim-Subscription-Key", apiKey.trim())
                        .addHeader("Content-Type", "application/ssml+xml")
                        .addHeader("X-Microsoft-OutputFormat", "audio-16khz-128kbitrate-mono-mp3")
                        .post(ssml.toRequestBody("application/ssml+xml".toMediaType()))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Azure TTS HTTP ${resp.code}")
                        resp.body?.bytes() ?: error("Empty Azure audio")
                    }
                }
            }
        },
        object : VoiceProviderAdapter {
            override val providerType = VoiceProviderType.OPEN_SOURCE_TTS
            override val status = VoiceAdapterStatus.FUTURE_WORKSTATION
            override val requiresFinancialApproval = false
            override fun isConfigured(apiKey: String, endpoint: String) = endpoint.isNotBlank()
            override fun buildPreviewUtterance(sampleText: String) =
                "Open-Source Piper/XTTS adapter reserved for local GPU workstation deployment."

            override suspend fun testConnection(apiKey: String, endpoint: String): Result<String> =
                withContext(Dispatchers.IO) {
                    if (endpoint.isBlank()) {
                        return@withContext Result.failure(IllegalStateException("Workstation Piper/XTTS endpoint URL not configured."))
                    }
                    runCatching {
                        val req = Request.Builder().url(endpoint.trim().trimEnd('/') + "/health").get().build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("Piper/XTTS HTTP ${resp.code}")
                            "Workstation TTS Server OK (HTTP ${resp.code})."
                        }
                    }
                }

            override suspend fun synthesizeSpeech(
                text: String,
                languageTag: String,
                voiceId: String,
                apiKey: String,
                endpoint: String
            ): Result<ByteArray> = withContext(Dispatchers.IO) {
                if (endpoint.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Workstation Piper/XTTS endpoint URL not configured."))
                }
                runCatching {
                    val payload = gson.toJson(mapOf("text" to text, "language" to languageTag))
                    val req = Request.Builder()
                        .url(endpoint.trim().trimEnd('/') + "/tts")
                        .post(payload.toRequestBody(jsonMedia))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Piper/XTTS HTTP ${resp.code}")
                        resp.body?.bytes() ?: error("Empty workstation audio")
                    }
                }
            }
        }
    )
}
