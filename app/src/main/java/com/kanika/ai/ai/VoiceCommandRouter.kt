package com.kanika.ai.ai

import android.provider.Settings
import com.kanika.ai.automation.DeviceCommand
import com.kanika.ai.domain.model.AppLanguage
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.market.IndianSymbolRegistry
import com.kanika.ai.navigation.NavRoute

sealed class VoiceAction {
    data class Navigate(val route: NavRoute) : VoiceAction()
    data class OpenStock(val symbol: StockSymbol) : VoiceAction()
    data class SwitchTheme(val preset: KanikaThemePreset) : VoiceAction()
    data class SwitchLanguage(val language: AppLanguage) : VoiceAction()
    data class DeviceAutomation(val command: DeviceCommand) : VoiceAction()
    data class WhatsAppCommand(val contactQuery: String, val messageText: String) : VoiceAction()
    data class LaunchApp(val appQuery: String) : VoiceAction()
    data class PlayStoreSearch(val appQuery: String) : VoiceAction()
    data class UninstallApp(val appQuery: String) : VoiceAction()
    data class OpenScanner(val mode: String) : VoiceAction() // "STOCK", "QR", "DOC"
    data object NewChat : VoiceAction()
    data object ClearChat : VoiceAction()
    data class SendToAi(val prompt: String) : VoiceAction()
}

object VoiceCommandRouter {

    private val wakePrefixes = listOf(
        "hi kanika", "hey kanika", "ok kanika",
        "हाय कनिका", "हे कनिका", "ओके कनिका"
    )

    fun containsWakeWord(spoken: String): Boolean {
        val lower = spoken.trim().lowercase()
        return wakePrefixes.any { lower.contains(it) }
    }

    fun stripWakeWord(spoken: String): String {
        var result = spoken.trim()
        val lower = result.lowercase()
        for (prefix in wakePrefixes) {
            val idx = lower.indexOf(prefix)
            if (idx >= 0) {
                result = (result.substring(0, idx) + result.substring(idx + prefix.length)).trim()
            }
        }
        return result.trimStart(',', ' ', ':', '-')
    }

    fun route(spokenText: String): VoiceAction {
        val raw = spokenText.trim()
        val q = raw.lowercase()
        if (q.isEmpty()) return VoiceAction.SendToAi(spokenText)

        // WhatsApp Command (requires confirmation before opening WhatsApp)
        if (q.contains("whatsapp") || q.contains("व्हाट्सएप") || q.contains("वॉट्सऐप")) {
            val contact = extractEntityBefore(
                raw,
                listOf("को whatsapp", "को व्हाट्सएप", "to ", "on whatsapp")
            ).ifBlank { "" }
            val msg = extractAfter(raw, listOf("कि ", "लिखो ", "send ", "message ", "मैसेज "))
                .ifBlank { raw }
            return VoiceAction.WhatsAppCommand(contact, msg)
        }

        // QR & Document Scanner commands
        if (q.contains("qr") || q.contains("barcode") || q.contains("क्यूआर")) {
            return VoiceAction.OpenScanner("QR")
        }
        if (q.contains("document scan") || q.contains("scan document") || q.contains("डॉक्यूमेंट स्कैन")) {
            return VoiceAction.OpenScanner("DOC")
        }
        if (q.contains("scanner") || q.contains("स्कैनर")) {
            return VoiceAction.OpenScanner("STOCK")
        }

        // Play Store & Uninstall commands
        if (q.contains("play store") || q.contains("प्ले स्टोर") || q.contains("डाउनलोड")) {
            val appName = q.replace("play store", "")
                .replace("प्ले स्टोर", "")
                .replace("से", "")
                .replace("डाउनलोड करो", "")
                .replace("डाउनलोड", "")
                .replace("download", "")
                .trim()
            return VoiceAction.PlayStoreSearch(appName.ifBlank { "trading" })
        }
        if (q.contains("uninstall") || q.contains("अनइंस्टॉल")) {
            val appName = q.replace("uninstall", "")
                .replace("अनइंस्टॉल करो", "")
                .replace("अनइंस्टॉल", "")
                .replace("ऐप", "")
                .trim()
            return VoiceAction.UninstallApp(appName)
        }

        // Personal Automation: Alarm & Timer
        if (q.contains("alarm") || q.contains("अलार्म")) {
            val timeMatch = Regex("""(\d{1,2})(?::(\d{2}))?""").find(q)
            val hour = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7
            val minute = timeMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
            return VoiceAction.DeviceAutomation(DeviceCommand.SetAlarm(hour, minute))
        }
        if (q.contains("timer") || q.contains("टाइमर")) {
            val numMatch = Regex("""(\d+)""").find(q)
            val num = numMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 5
            val seconds = if (q.contains("sec") || q.contains("सेकंड")) num else num * 60
            return VoiceAction.DeviceAutomation(DeviceCommand.SetTimer(seconds))
        }

        // Personal Automation: Device System Settings
        if (q.contains("wifi") || q.contains("वाईफाई") || q.contains("वाई-फाई")) {
            return VoiceAction.DeviceAutomation(DeviceCommand.OpenDeviceSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings"))
        }
        if (q.contains("bluetooth") || q.contains("ब्लूटूथ")) {
            return VoiceAction.DeviceAutomation(DeviceCommand.OpenDeviceSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings"))
        }
        if (q.contains("display") || q.contains("brightness") || q.contains("डिस्प्ले")) {
            return VoiceAction.DeviceAutomation(DeviceCommand.OpenDeviceSettings(Settings.ACTION_DISPLAY_SETTINGS, "Display Settings"))
        }

        // Theme commands
                if (q.contains("crimson") || q.contains("क्रिमसन") || q.contains("ultron") || q.contains("अल्ट्रॉन") || q.contains("red theme")) {

            return VoiceAction.SwitchTheme(KanikaThemePreset.ULTRON_CRIMSON)
        }
        if (q.contains("emerald") || q.contains("एमरल्ड") || q.contains("green theme")) {
            return VoiceAction.SwitchTheme(KanikaThemePreset.ALIEN_TECH)
        }
        if (q.contains("cyan") || q.contains("सियान") || q.contains("blue theme")) {
            return VoiceAction.SwitchTheme(KanikaThemePreset.JARVIS_CYAN)
        }

        // Language commands
        if (q.contains("hindi mode") || q.contains("हिंदी मोड") || q.contains("हिन्दी मोड")) {
            return VoiceAction.SwitchLanguage(AppLanguage.HINDI)
        }
        if (q.contains("english mode") || q.contains("इंग्लिश मोड")) {
            return VoiceAction.SwitchLanguage(AppLanguage.ENGLISH)
        }

        // Chat management
        if (q.contains("new chat") || q.contains("नया चैट")) {
            return VoiceAction.NewChat
        }
        if (q.contains("clear chat") || q.contains("चैट क्लियर") || q.contains("चैट साफ")) {
            return VoiceAction.ClearChat
        }

        // Specific stock / index shortcuts
        if (q.contains("nifty 50") || q.contains("निफ्टी 50") || q.contains("निफ्टी फिफ्टी")) {
            return VoiceAction.OpenStock(IndianSymbolRegistry.indices[0])
        }
        if (q.contains("bank nifty") || q.contains("बैंक निफ्टी")) {
            return VoiceAction.OpenStock(IndianSymbolRegistry.indices[1])
        }
        if (q.contains("sensex") || q.contains("सेंसेक्स")) {
            return VoiceAction.OpenStock(IndianSymbolRegistry.indices[2])
        }
        for (eq in IndianSymbolRegistry.equities) {
            if (q.contains(eq.nseSymbol.lowercase()) || q.contains(eq.displayName.lowercase())) {
                if (q.contains("show") || q.contains("open") || q.contains("दिखाओ") || q.contains("खोलो")) {
                    return VoiceAction.OpenStock(eq)
                }
            }
        }

        // Internal Screen Navigation (before generic app launcher)
        if (q.contains("stock") || q.contains("market") || q.contains("स्टॉक") || q.contains("मार्केट") || q.contains("एनालाइज")) {
            return VoiceAction.Navigate(NavRoute.Market)
        }
        if (q.contains("paper") || q.contains("risk") || q.contains("पेपर") || q.contains("रिस्क")) {
            return VoiceAction.Navigate(NavRoute.Trading)
        }
        if (q.contains("backtest") || q.contains("बैकटेस्ट")) {
            return VoiceAction.Navigate(NavRoute.Backtest)
        }
        if (q.contains("setting") || q.contains("सेटिंग")) {
            return VoiceAction.Navigate(NavRoute.Settings)
        }
        if (q.contains("home") || q.contains("chat") || q.contains("होम")) {
            return VoiceAction.Navigate(NavRoute.Home)
        }

        // Generic Android App Launch in Hindi/English (e.g. "YouTube खोलो", "launch Chrome")
        val launchTriggers = listOf("खोलो", "चालू करो", "ओपन करो", "open ", "launch ")
        if (launchTriggers.any { q.contains(it) }) {
            var target = q
            launchTriggers.forEach { target = target.replace(it, "") }
            target = target.replace("ऐप", "").replace("app", "").trim()
            if (target.isNotBlank()) {
                return VoiceAction.LaunchApp(target)
            }
        }

        return VoiceAction.SendToAi(spokenText)
    }

    private fun extractEntityBefore(raw: String, markers: List<String>): String {
        val lower = raw.lowercase()
        for (m in markers) {
            val idx = lower.indexOf(m.lowercase())
            if (idx > 0) {
                return raw.substring(0, idx).trim().split(" ").lastOrNull().orEmpty()
            }
        }
        return ""
    }

    private fun extractAfter(raw: String, markers: List<String>): String {
        val lower = raw.lowercase()
        for (m in markers) {
            val idx = lower.indexOf(m.lowercase())
            if (idx >= 0) {
                return raw.substring(idx + m.length).trim()
            }
        }
        return ""
    }
}
