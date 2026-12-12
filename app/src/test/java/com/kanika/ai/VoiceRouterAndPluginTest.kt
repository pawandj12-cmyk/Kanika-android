package com.kanika.ai

import com.kanika.ai.ai.VoiceAction
import com.kanika.ai.ai.VoiceCommandRouter
import com.kanika.ai.core.KanikaModuleRegistry
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.navigation.NavRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceRouterAndPluginTest {

    @Test
    fun `wake word detection and stripping work for kanika in hindi and english`() {
        assertTrue(VoiceCommandRouter.containsWakeWord("Hi Kanika निफ्टी 50 दिखाओ"))
        assertTrue(VoiceCommandRouter.containsWakeWord("Hey Kanika open stock analyzer"))
        assertTrue(VoiceCommandRouter.containsWakeWord("हाय कनिका निफ्टी 50 दिखाओ"))
        assertFalse(VoiceCommandRouter.containsWakeWord("Hi Pawan open settings"))
        assertFalse(VoiceCommandRouter.containsWakeWord("open settings"))

        assertEquals(
            "निफ्टी 50 दिखाओ",
            VoiceCommandRouter.stripWakeWord("Hi Kanika निफ्टी 50 दिखाओ")
        )
        assertEquals(
            "निफ्टी 50 दिखाओ",
            VoiceCommandRouter.stripWakeWord("हाय कनिका निफ्टी 50 दिखाओ")
        )
    }

    @Test
    fun `voice command router maps stock, screen, and theme commands`() {
        val niftyAction = VoiceCommandRouter.route("निफ्टी 50 दिखाओ")
        assertTrue(niftyAction is VoiceAction.OpenStock)
        assertEquals("NIFTY 50", (niftyAction as VoiceAction.OpenStock).symbol.nseSymbol)

        val paperAction = VoiceCommandRouter.route("पेपर ट्रेडिंग पर जाओ")
        assertEquals(VoiceAction.Navigate(NavRoute.Trading), paperAction)

        val ultronAction = VoiceCommandRouter.route("अल्ट्रॉन थीम लगाओ")
        assertEquals(VoiceAction.SwitchTheme(KanikaThemePreset.ULTRON_CRIMSON), ultronAction)

        val alienAction = VoiceCommandRouter.route("Switch to Emerald")
        assertEquals(VoiceAction.SwitchTheme(KanikaThemePreset.ALIEN_TECH), alienAction)
    }

    @Test
    fun `voice command router maps whatsapp, app control, and scanner commands`() {
        val waAction = VoiceCommandRouter.route("Rahul को WhatsApp पर मैसेज send करो कि कल मिलते हैं")
        assertTrue(waAction is VoiceAction.WhatsAppCommand)

        val launchAction = VoiceCommandRouter.route("YouTube खोलो")
        assertTrue(launchAction is VoiceAction.LaunchApp)
        assertEquals("youtube", (launchAction as VoiceAction.LaunchApp).appQuery)

        val playStoreAction = VoiceCommandRouter.route("Play Store से Zerodha डाउनलोड करो")
        assertTrue(playStoreAction is VoiceAction.PlayStoreSearch)

        val uninstallAction = VoiceCommandRouter.route("Telegram अनइंस्टॉल करो")
        assertTrue(uninstallAction is VoiceAction.UninstallApp)

        val qrAction = VoiceCommandRouter.route("QR स्कैन करो")
        assertEquals(VoiceAction.OpenScanner("QR"), qrAction)

        val docAction = VoiceCommandRouter.route("डॉक्यूमेंट स्कैन करो")
        assertEquals(VoiceAction.OpenScanner("DOC"), docAction)

        val stockScanAction = VoiceCommandRouter.route("स्टॉक स्कैनर")
        assertEquals(VoiceAction.OpenScanner("STOCK"), stockScanAction)
    }

    @Test
    fun `plugin registry contains built-in extensible modules`() {
        val plugins = KanikaModuleRegistry.getAllPlugins()
        assertTrue(plugins.any { it.id == "vwap_mean_reversion" })
        assertTrue(plugins.any { it.id == "volatility_regime" })
    }
}
