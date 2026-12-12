package com.kanika.ai.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.kanika.ai.ai.VoiceProviderType
import com.kanika.ai.domain.model.AiProvider

/**
 * Stores API keys securely using Android Keystore-backed AES-256 encryption.
 * Never logs or prints secret values.
 */
class SecureKeyStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "kanika_secure_keys",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveAiApiKey(provider: AiProvider, key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(aiKeyName(provider)).apply()
        } else {
            prefs.edit().putString(aiKeyName(provider), trimmed).apply()
        }
    }

    fun getAiApiKey(provider: AiProvider): String {
        return prefs.getString(aiKeyName(provider), "").orEmpty()
    }

    fun hasAiApiKey(provider: AiProvider): Boolean {
        return getAiApiKey(provider).isNotBlank()
    }

    fun saveMarketApiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_MARKET_API).apply()
        } else {
            prefs.edit().putString(KEY_MARKET_API, trimmed).apply()
        }
    }

    fun getMarketApiKey(): String {
        return prefs.getString(KEY_MARKET_API, "").orEmpty()
    }

    fun hasMarketApiKey(): Boolean {
        return getMarketApiKey().isNotBlank()
    }

    fun saveBackendApiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_BACKEND_API).apply()
        } else {
            prefs.edit().putString(KEY_BACKEND_API, trimmed).apply()
        }
    }

    fun getBackendApiKey(): String {
        return prefs.getString(KEY_BACKEND_API, "").orEmpty()
    }

    fun saveVoiceApiKey(provider: VoiceProviderType, key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(voiceKeyName(provider)).apply()
        } else {
            prefs.edit().putString(voiceKeyName(provider), trimmed).apply()
        }
    }

    fun getVoiceApiKey(provider: VoiceProviderType): String {
        return prefs.getString(voiceKeyName(provider), "").orEmpty()
    }

    fun clearAllSecrets() {
        prefs.edit().clear().apply()
    }

    private fun aiKeyName(provider: AiProvider) = "ai_key_${provider.name}"
    private fun voiceKeyName(provider: VoiceProviderType) = "voice_key_${provider.name}"

    companion object {
        private const val KEY_MARKET_API = "market_api_key"
        private const val KEY_BACKEND_API = "quant_backend_api_key"
    }
}
