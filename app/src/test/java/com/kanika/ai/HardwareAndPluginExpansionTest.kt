package com.kanika.ai

import com.kanika.ai.ai.VoiceAdapterStatus
import com.kanika.ai.ai.VoiceProviderType
import com.kanika.ai.ai.VoiceStudioRegistry
import com.kanika.ai.core.KanikaModuleRegistry
import com.kanika.ai.core.ModuleInstallStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareAndPluginExpansionTest {

    @Test
    fun `plugin registry exposes complete descriptors and blocks enabling unimplemented workstation modules`() {
        val descriptors = KanikaModuleRegistry.getAllDescriptors()
        assertTrue(descriptors.size >= 6)

        val vwap = KanikaModuleRegistry.getDescriptorById("vwap_mean_reversion")
        assertNotNull(vwap)
        assertEquals(ModuleInstallStatus.ACTIVE, vwap?.installStatus)
        assertTrue(vwap?.isEnabled == true)

        val gameStudio = KanikaModuleRegistry.getDescriptorById("game_dev_studio")
        assertNotNull(gameStudio)
        assertEquals(ModuleInstallStatus.FUTURE_WORKSTATION, gameStudio?.installStatus)
        assertFalse(gameStudio?.isEnabled == true)

        // Cannot falsely activate unimplemented workstation studio
        assertFalse(KanikaModuleRegistry.setModuleEnabled("game_dev_studio", true))
        assertFalse(KanikaModuleRegistry.getDescriptorById("game_dev_studio")?.isEnabled == true)
    }

    @Test
    fun `voice studio registry keeps local tts active and cloud adapters gated`() {
        val localProfiles = VoiceStudioRegistry.getActiveLocalProfiles()
        assertEquals(2, localProfiles.size)
        assertTrue(localProfiles.all { it.providerType == VoiceProviderType.LOCAL_ANDROID_TTS })

        val adapters = VoiceStudioRegistry.getAdapters()
        val localAdapter = adapters.first { it.providerType == VoiceProviderType.LOCAL_ANDROID_TTS }
        assertTrue(localAdapter.isConfigured())
        assertFalse(localAdapter.requiresFinancialApproval)

        val cloudAdapters = adapters.filter { !it.providerType.isLocal }
        assertTrue(cloudAdapters.isNotEmpty())
        assertTrue(cloudAdapters.all { it.status == VoiceAdapterStatus.MANUAL_SETUP_REQUIRED })
        assertTrue(cloudAdapters.all { it.requiresFinancialApproval })
        assertFalse(cloudAdapters.any { it.isConfigured() })
    }
}
