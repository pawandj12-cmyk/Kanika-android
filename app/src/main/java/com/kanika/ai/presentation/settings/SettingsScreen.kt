package com.kanika.ai.presentation.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanika.ai.ai.VoiceProviderType
import com.kanika.ai.ai.VoiceStudioRegistry
import com.kanika.ai.core.HardwareProfiler
import com.kanika.ai.core.ModuleInstallStatus
import com.kanika.ai.core.KanikaModuleRegistry
import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.domain.model.AppLanguage
import com.kanika.ai.domain.model.MarketProviderType
import com.kanika.ai.domain.model.OperatingMode
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.domain.model.RiskConfig
import com.kanika.ai.market.DataIntegrityMonitor
import com.kanika.ai.presentation.components.KanikaCard
import com.kanika.ai.presentation.theme.LocalKanikaTheme
import com.kanika.ai.security.PrivacyPermissionHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onOpenFinancialControls: () -> Unit = {}) {
    val palette = LocalKanikaTheme.current
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val testStatus by viewModel.connectionTestStatus.collectAsState()
    val isTesting by viewModel.isTestingConnection.collectAsState()
    val apiHealth by DataIntegrityMonitor.apiHealth.collectAsState()

    var selectedProvider by remember(settings.aiProvider) { mutableStateOf(settings.aiProvider) }
    var modelText by remember(settings.aiModel) { mutableStateOf(settings.aiModel) }
    var endpointText by remember(settings.aiEndpoint) { mutableStateOf(settings.aiEndpoint) }
    var apiKeyText by remember(selectedProvider) { mutableStateOf(viewModel.getSavedAiKey(selectedProvider)) }
    var localModelText by remember(settings.localModelName) { mutableStateOf(settings.localModelName) }

    var marketType by remember(settings.marketProviderType) { mutableStateOf(settings.marketProviderType) }
    var marketEndpoint by remember(settings.marketEndpoint) { mutableStateOf(settings.marketEndpoint) }
    var marketKeyText by remember { mutableStateOf(viewModel.getSavedMarketKey()) }

    var capitalText by remember(settings.riskConfig.capital) { mutableStateOf(settings.riskConfig.capital.toString()) }
    var riskPctText by remember(settings.riskConfig.riskPerTradePercent) { mutableStateOf(settings.riskConfig.riskPerTradePercent.toString()) }
    var dailyLossText by remember(settings.riskConfig.dailyLossLimitPercent) { mutableStateOf(settings.riskConfig.dailyLossLimitPercent.toString()) }
    var maxPosText by remember(settings.riskConfig.maxOpenPositions) { mutableStateOf(settings.riskConfig.maxOpenPositions.toString()) }
    var brokerageText by remember(settings.riskConfig.brokerageFlat) { mutableStateOf(settings.riskConfig.brokerageFlat.toString()) }

    LaunchedEffect(selectedProvider) {
        apiKeyText = viewModel.getSavedAiKey(selectedProvider)
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surfaceDark),
                title = {
                    Column {
                        Text("Settings & Security", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Themes, Permissions, API Health & Keys", fontSize = 11.sp, color = palette.primaryAccent)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            testStatus?.let { msg ->
                item {
                    KanikaCard(highlightColor = palette.primaryAccent) {
                        Text(msg, fontSize = 13.sp, color = palette.primaryAccent)
                    }
                }
            }

            // Part 16: Strict Financial Control & Manual API Authorization
            item {
                KanikaCard(highlightColor = palette.amberWarn.copy(alpha = 0.7f)) {
                    Text("Financial & API Guard (Default: DENIED)", fontWeight = FontWeight.Bold, color = palette.amberWarn)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "All paid APIs, cloud providers, and server/GPU permissions start OFF. Manage manual provider approvals, spend caps, kill switch, and audit logs.",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onOpenFinancialControls,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Financial & Paid Action Guard")
                    }
                }
            }

            // API Health & Data Integrity Monitor
            item {
                KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.45f)) {
                    Text("API Health & Data Integrity Monitor", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    Text("Last Provider: ${apiHealth.lastProvider}", fontSize = 12.sp)
                    Text("Last Latency: ${apiHealth.lastLatencyMs} ms", fontSize = 12.sp)
                    Text(
                        "Requests: ${apiHealth.successCount} OK / ${apiHealth.errorCount} Errors",
                        fontSize = 12.sp,
                        color = if (apiHealth.errorCount == 0) palette.bullishGreen else palette.amberWarn
                    )
                    apiHealth.lastError?.let { err ->
                        Text("Last Error: $err", fontSize = 11.sp, color = palette.bearishRed)
                    }
                }
            }

            // Interface Theme Selector
            item {
                KanikaCard {
                    Text("HUD Interface Theme", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KanikaThemePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.themePreset == preset,
                                onClick = { viewModel.setThemePreset(preset) },
                                label = { Text(preset.displayName, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text(settings.themePreset.subtitle, fontSize = 12.sp, color = palette.textSecondary)
                }
            }

            // Operating Mode
            item {
                KanikaCard {
                    Text("Operating Mode", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OperatingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.operatingMode == mode,
                                onClick = { viewModel.setOperatingMode(mode) },
                                label = { Text(mode.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text(settings.operatingMode.description, fontSize = 12.sp, color = palette.textSecondary)
                }
            }

            // AI Provider & Credentials
            item {
                KanikaCard {
                    Text("AI Provider Configuration", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiProvider.entries.forEach { p ->
                            FilterChip(
                                selected = selectedProvider == p,
                                onClick = {
                                    selectedProvider = p
                                    modelText = p.defaultModels.first()
                                    endpointText = p.defaultEndpoint
                                },
                                label = { Text(p.displayName, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (selectedProvider == AiProvider.OPENROUTER) {
                        Text(
                            "OpenRouter Free Tier: Use `:free` models (Llama 3.3 70B, Gemma 3 27B, Qwen 2.5 72B) with your OpenRouter key.",
                            fontSize = 11.sp,
                            color = palette.bullishGreen
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = modelText,
                        onValueChange = { modelText = it },
                        label = { Text("Model Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = endpointText,
                        onValueChange = { endpointText = it },
                        label = { Text("API Endpoint") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = apiKeyText,
                        onValueChange = { apiKeyText = it },
                        label = { Text("${selectedProvider.displayName} API Key (Encrypted)") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.saveAiConfig(selectedProvider, modelText, endpointText, apiKeyText) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Save AI Config") }
                        OutlinedButton(
                            onClick = { viewModel.testAiConnection(selectedProvider, endpointText, modelText, apiKeyText) },
                            enabled = !isTesting,
                            modifier = Modifier.weight(1f)
                        ) { Text(if (isTesting) "Testing..." else "Test Connection") }
                    }
                }
            }

            // Market Data Engine
            item {
                KanikaCard {
                    Text("Market Data Engine", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MarketProviderType.entries.forEach { t ->
                            FilterChip(
                                selected = marketType == t,
                                onClick = {
                                    marketType = t
                                    marketEndpoint = t.defaultEndpoint
                                },
                                label = { Text(t.displayName, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (marketType != MarketProviderType.DEMO) {
                        OutlinedTextField(
                            value = marketEndpoint,
                            onValueChange = { marketEndpoint = it },
                            label = { Text("Market API Endpoint") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = marketKeyText,
                            onValueChange = { marketKeyText = it },
                            label = {
                                Text(
                                    if (marketType == MarketProviderType.UPSTOX_ANALYTICS) {
                                        "Upstox Read-Only Analytics Token (Encrypted)"
                                    } else {
                                        "Market API Key (Encrypted)"
                                    }
                                )
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { viewModel.saveMarketProvider(marketType, marketEndpoint, marketKeyText) }) {
                        Text("Save Market Provider")
                    }
                }
            }

            // Local Model & Data Usage
            item {
                KanikaCard {
                    Text("Local Model & Data Usage", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = localModelText,
                        onValueChange = { localModelText = it },
                        label = { Text("Local Fallback Model Identifier") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val kb = settings.dataUsageBytes / 1024.0
                        Text("Network Data Used: ${"%.2f".format(kb)} KB", fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { viewModel.saveLocalModel(localModelText) }) { Text("Save Local") }
                            OutlinedButton(onClick = { viewModel.resetDataUsage() }) { Text("Reset Usage") }
                        }
                    }
                }
            }

            // Risk & Brokerage Defaults
            item {
                KanikaCard {
                    Text("Risk & Paper Brokerage Defaults", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = capitalText,
                            onValueChange = { capitalText = it },
                            label = { Text("Capital (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = riskPctText,
                            onValueChange = { riskPctText = it },
                            label = { Text("Risk %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dailyLossText,
                            onValueChange = { dailyLossText = it },
                            label = { Text("Daily Loss %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = maxPosText,
                            onValueChange = { maxPosText = it },
                            label = { Text("Max Positions") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = brokerageText,
                            onValueChange = { brokerageText = it },
                            label = { Text("Brokerage ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.saveRiskConfig(
                                RiskConfig(
                                    capital = capitalText.toDoubleOrNull() ?: 100000.0,
                                    riskPerTradePercent = riskPctText.toDoubleOrNull() ?: 1.0,
                                    dailyLossLimitPercent = dailyLossText.toDoubleOrNull() ?: 3.0,
                                    maxOpenPositions = maxPosText.toIntOrNull() ?: 5,
                                    brokerageFlat = brokerageText.toDoubleOrNull() ?: 20.0
                                )
                            )
                        }
                    ) { Text("Save Risk Defaults") }
                }
            }

            // Privacy & Permission Manager
            item {
                val permList = PrivacyPermissionHelper.getPermissionChecklist(context, settings.biometricLockEnabled)
                KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.45f)) {
                    Text("Privacy & Permission Manager", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    permList.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(item.description, fontSize = 11.sp, color = palette.textSecondary)
                            }
                            Text(
                                text = if (item.granted) "ALLOWED" else "OFF / DENIED",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (item.granted) palette.bullishGreen else palette.amberWarn
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { PrivacyPermissionHelper.openAppPermissionSettings(context) }) {
                        Text("Manage Permissions in Android Settings")
                    }
                }
            }

            // Hardware Profiler (Real Device Detection)
            item {
                val hw = remember(context) { HardwareProfiler.inspect(context) }
                KanikaCard {
                    Text("Hardware Profile & Workstation Readiness", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(4.dp))
                    Text("Device: ${hw.deviceModel} (${hw.androidVersion})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("CPU: ${hw.cpuCores} cores (${hw.supportedAbis})", fontSize = 11.sp, color = palette.textSecondary)
                    Text("Memory: ${HardwareProfiler.formatRamSummary(hw)}", fontSize = 11.sp, color = palette.textSecondary)
                    Text("Storage: ${HardwareProfiler.formatStorageSummary(hw)}", fontSize = 11.sp, color = palette.textSecondary)
                    Text("GPU/VRAM: ${hw.gpuVramStatus}", fontSize = 11.sp, color = palette.amberWarn)
                    Text("Active Tier: ${hw.currentTier.label}", fontSize = 11.sp, color = palette.bullishGreen)
                }
            }

            // Voice Studio & Modular Extension Registry
            item {
                val descriptors = remember { KanikaModuleRegistry.getAllDescriptors() }
                val voiceProfiles = remember { VoiceStudioRegistry.getAllProfiles() }
                KanikaCard {
                    Text("Modular Extension Registry (${descriptors.size})", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(4.dp))
                    descriptors.forEach { d ->
                        val statusColor = when (d.installStatus) {
                            ModuleInstallStatus.ACTIVE -> palette.bullishGreen
                            ModuleInstallStatus.MANUAL_SETUP_REQUIRED -> palette.amberWarn
                            ModuleInstallStatus.FUTURE_WORKSTATION -> palette.textSecondary
                        }
                        Text(
                            "• ${d.title} v${d.version} [${d.installStatus.label}]",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor
                        )
                        Text("  ${d.description}", fontSize = 11.sp, color = palette.textSecondary)
                        Text("  HW: ${d.hardwareRequirement}", fontSize = 10.sp, color = palette.textSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("KANIKA Voice Studio Profiles (${voiceProfiles.size})", fontWeight = FontWeight.Bold, color = palette.primaryAccent, fontSize = 13.sp)
                    voiceProfiles.forEach { vp ->
                        Text(
                            "• ${vp.displayName} (${vp.languageTag}) — ${vp.status.name}",
                            fontSize = 11.sp,
                            color = if (vp.status.name == "ACTIVE") palette.bullishGreen else palette.textSecondary
                        )
                    }
                }
            }

            // Python Quantitative Backend Configuration
            item {
                var backendUrlInput by remember(settings.backendEndpoint) { mutableStateOf(settings.backendEndpoint) }
                var backendKeyInput by remember { mutableStateOf(viewModel.getSavedBackendKey()) }
                KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.45f)) {
                    Text("Python Quant Backend (FastAPI)", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Text(
                        "Emulator: http://10.0.2.2:8000 | Physical Phone: http://<PC-LAN-IP>:8000 (Manual local setup)",
                        fontSize = 11.sp,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = backendUrlInput,
                        onValueChange = { backendUrlInput = it },
                        label = { Text("Quant Backend Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = backendKeyInput,
                        onValueChange = { backendKeyInput = it },
                        label = { Text("Optional X-Kanika-Backend-Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.saveBackendConfig(backendUrlInput, backendKeyInput) }) {
                            Text("Save Backend")
                        }
                        OutlinedButton(onClick = { viewModel.testBackendConnection(backendUrlInput, backendKeyInput) }) {
                            Text("Test Health")
                        }
                    }
                }
            }

            // Voice Studio Controls (Local Offline TTS + Gated External Adapters)
            item {
                var speechRate by remember { mutableStateOf(0.98f) }
                var pitch by remember { mutableStateOf(1.0f) }
                var selectedVoiceProvider by remember { mutableStateOf(VoiceProviderType.ELEVENLABS) }
                var voiceKeyInput by remember(selectedVoiceProvider) { mutableStateOf(viewModel.getSavedVoiceKey(selectedVoiceProvider)) }
                var voiceEndpointInput by remember { mutableStateOf("") }

                KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.45f)) {
                    Text("KANIKA Voice Studio (Local & External)", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Text("Local Android TTS (${settings.language.label}): Rate ${"%.2f".format(speechRate)}x | Pitch ${"%.2f".format(pitch)}x", fontSize = 11.sp, color = palette.textSecondary)
                    Slider(value = speechRate, onValueChange = { speechRate = it }, valueRange = 0.7f..1.4f)
                    Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.75f..1.35f)
                    OutlinedButton(onClick = { viewModel.previewLocalVoice(settings.language, speechRate, pitch) }) {
                        Text("Preview Offline Local Voice")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("External Voice Providers (Default OFF — Requires FinancialGuard Approval)", fontSize = 11.sp, color = palette.amberWarn)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VoiceProviderType.entries.filter { it != VoiceProviderType.LOCAL_ANDROID_TTS }.forEach { vp ->
                            FilterChip(
                                selected = selectedVoiceProvider == vp,
                                onClick = { selectedVoiceProvider = vp },
                                label = { Text(vp.displayName, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = voiceKeyInput,
                        onValueChange = { voiceKeyInput = it },
                        label = { Text("${selectedVoiceProvider.displayName} API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (selectedVoiceProvider == VoiceProviderType.AZURE_SPEECH || selectedVoiceProvider == VoiceProviderType.OPEN_SOURCE_TTS) {
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = voiceEndpointInput,
                            onValueChange = { voiceEndpointInput = it },
                            label = { Text("Provider Endpoint URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { viewModel.testExternalVoiceProvider(selectedVoiceProvider, voiceKeyInput, voiceEndpointInput) }) {
                        Text("Test Voice Provider")
                    }
                }
            }

            // Language, Voice, Biometric Lock & Privacy
            item {
                KanikaCard {
                    Text("Language, Voice & Biometric Lock", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { viewModel.setLanguage(lang) },
                                label = { Text(lang.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Speak AI Replies (TTS)", fontSize = 13.sp)
                        Switch(checked = settings.ttsEnabled, onCheckedChange = { viewModel.setTtsEnabled(it) })
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Biometric App Lock (Fingerprint / Face)", fontSize = 13.sp)
                        Switch(checked = settings.biometricLockEnabled, onCheckedChange = { viewModel.setBiometricLock(it) })
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.clearAllSecrets() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.bearishRed)
                    ) {
                        Text("Clear All Encrypted API Keys")
                    }
                }
            }
        }
    }
}
