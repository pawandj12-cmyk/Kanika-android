package com.kanika.ai.presentation.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanika.ai.domain.model.ChatMessage
import com.kanika.ai.domain.model.OperatingMode
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.navigation.NavRoute
import com.kanika.ai.presentation.components.CircularVoiceWaveButton
import com.kanika.ai.presentation.components.JarvisCoreOrb
import com.kanika.ai.presentation.components.PowerCoreRingWidget
import com.kanika.ai.presentation.components.SystemStatusRadarWidget
import com.kanika.ai.presentation.components.KanikaCard
import com.kanika.ai.presentation.components.StatusPill
import com.kanika.ai.presentation.theme.LocalKanikaTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onNavigate: (NavRoute) -> Unit,
    onOpenStock: (StockSymbol) -> Unit
) {
    val palette = LocalKanikaTheme.current
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val isAiConnected by viewModel.isAiConnected.collectAsState()
    val isGenerating by viewModel.isGenerating.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val isHandsFree by viewModel.isHandsFreeActive.collectAsState()
    val voiceError by viewModel.voiceError.collectAsState()
    val conversations by viewModel.conversations.collectAsState()
    val activeConvId by viewModel.activeConversationId.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val pendingWhatsApp by viewModel.pendingWhatsApp.collectAsState()

    var inputText by remember { mutableStateOf("") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    val chartPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.analyzeChartImage(uri, inputText, context)
            inputText = ""
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    LaunchedEffect(voiceError) {
        voiceError?.let { snackbarHostState.showSnackbar(it) }
    }

    pendingWhatsApp?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissWhatsApp() },
            containerColor = palette.cardDark,
            titleContentColor = palette.primaryAccent,
            textContentColor = palette.textPrimary,
            title = { Text("Confirm WhatsApp Message", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Contact: ${pending.resolvedName}", fontWeight = FontWeight.SemiBold)
                    if (pending.phoneNumber.isNotBlank()) {
                        Text("Number: +${pending.phoneNumber}", fontSize = 12.sp, color = palette.textSecondary)
                    } else {
                        Text(
                            "No exact contact number matched; WhatsApp contact picker will open.",
                            fontSize = 12.sp,
                            color = palette.amberWarn
                        )
                    }
                    Text("Message: \"${pending.message}\"", fontSize = 13.sp)
                    Text(
                        "KANIKA will open WhatsApp with this draft. You tap Send inside WhatsApp.",
                        fontSize = 11.sp,
                        color = palette.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmWhatsAppSend() }) {
                    Text("Open WhatsApp")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissWhatsApp() }) {
                    Text("Cancel")
                }
            }
        )
    }

    val triggerVoice = {
        if (!hasMicPermission) {
            onRequestMicPermission()
        } else if (isListening) {
            viewModel.stopVoice()
        } else {
            viewModel.startVoiceCommand { spoken ->
                viewModel.handleVoiceSpoken(spoken, onNavigate, onOpenStock)
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = palette.surfaceDark,
                drawerContentColor = palette.textPrimary
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(palette.primaryAccent, palette.glowAccent)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("KANIKA HUD", fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.sp)
                            Text(settings.themePreset.displayName, fontSize = 12.sp, color = palette.primaryAccent)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    TextButton(
                        onClick = {
                            viewModel.startNewConversation()
                            scope.launch { drawerState.close() }
                        }
                    ) {
                        Icon(Icons.Default.AddComment, contentDescription = null, tint = palette.primaryAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("New Neural Session", color = palette.primaryAccent)
                    }
                }
                HorizontalDivider(color = palette.cardBorder)
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(conversations) { conv ->
                        NavigationDrawerItem(
                            label = { Text(conv.title, maxLines = 1) },
                            selected = conv.id == activeConvId,
                            onClick = {
                                viewModel.selectConversation(conv.id)
                                scope.launch { drawerState.close() }
                            },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = palette.cardDark,
                                unselectedContainerColor = Color.Transparent,
                                selectedTextColor = palette.primaryAccent,
                                unselectedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                HorizontalDivider(color = palette.cardBorder)
                NavigationDrawerItem(
                    label = { Text("Stock Analyzer Pro") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigate(NavRoute.Market)
                    }
                )
                NavigationDrawerItem(
                    label = { Text("Scanner (Stock / QR / PDF)") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigate(NavRoute.Scanner)
                    }
                )
                NavigationDrawerItem(
                    label = { Text("Financial & API Guard") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigate(NavRoute.Financial)
                    }
                )
                NavigationDrawerItem(
                    label = { Text("AI & Security Settings") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigate(NavRoute.Settings)
                    }
                )
            }
        }
    ) {
        Scaffold(
            containerColor = palette.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surfaceDark),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu", tint = palette.textPrimary)
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        Brush.linearGradient(listOf(palette.primaryAccent, palette.secondaryAccent))
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("K", fontWeight = FontWeight.ExtraBold, color = palette.background)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("KANIKA", fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.2.sp)
                                Text(
                                    "${settings.themePreset.displayName} // ${settings.operatingMode.label}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.primaryAccent
                                )
                            }
                        }
                    },
                    actions = {
                        SystemStatusRadarWidget(modifier = Modifier.padding(end = 4.dp))
                        PowerCoreRingWidget(modifier = Modifier.padding(end = 2.dp))
                        TextButton(onClick = { viewModel.toggleLanguage() }) {
                            Text(
                                text = settings.language.code.uppercase(),
                                color = palette.primaryAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = { viewModel.startNewConversation() }) {
                            Icon(Icons.Default.AddComment, contentDescription = "New Chat", tint = palette.primaryAccent)
                        }
                        IconButton(onClick = { viewModel.clearCurrentChat() }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Chat", tint = palette.textSecondary)
                        }
                        IconButton(onClick = { onNavigate(NavRoute.Settings) }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = palette.textPrimary)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceDark)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val aiLabel = if (isAiConnected) "CORE: LINKED" else "CORE: LOCAL"
                    val aiDot = if (isAiConnected) palette.bullishGreen else palette.amberWarn
                    StatusPill(label = aiLabel, dotColor = aiDot)

                    val netLabel = when {
                        settings.operatingMode == OperatingMode.FORCE_OFFLINE -> "NET: ISOLATED"
                        isOnline -> "NET: ACTIVE"
                        else -> "NET: OFFLINE"
                    }
                    val netDot = when {
                        settings.operatingMode == OperatingMode.FORCE_OFFLINE -> palette.textSecondary
                        isOnline -> palette.primaryAccent
                        else -> palette.bearishRed
                    }
                    StatusPill(label = netLabel, dotColor = netDot)

                    FilterChip(
                        selected = isHandsFree,
                        onClick = {
                            if (!hasMicPermission) onRequestMicPermission()
                            else viewModel.toggleHandsFree(onNavigate, onOpenStock)
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Hearing, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        label = {
                            Text(if (isHandsFree) "Wake: ON" else "Wake: OFF", fontSize = 11.sp)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.primaryAccent.copy(alpha = 0.22f),
                            selectedLabelColor = palette.primaryAccent
                        )
                    )

                    KanikaThemePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.themePreset == preset,
                            onClick = { viewModel.setThemePreset(preset) },
                            label = {
                                Text(
                                    when (preset) {
                                        KanikaThemePreset.JARVIS_CYAN -> "Cyan"
                                        KanikaThemePreset.ULTRON_CRIMSON -> "Crimson"
                                        KanikaThemePreset.ALIEN_TECH -> "Emerald"
                                    },
                                    fontSize = 11.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.secondaryAccent.copy(alpha = 0.25f),
                                selectedLabelColor = palette.primaryAccent
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(palette.surfaceDark, palette.background)
                            )
                        )
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    JarvisCoreOrb(
                        isListening = isListening,
                        isGenerating = isGenerating,
                        isConnected = isAiConnected,
                        onClick = triggerVoice
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickCommands = listOf(
                        "स्टॉक स्कैनर",
                        "QR स्कैन करो",
                        "डॉक्यूमेंट स्कैन करो",
                        "निफ्टी 50 दिखाओ",
                        "पेपर ट्रेडिंग पर जाओ",
                        "1% Risk Rule"
                    )
                    quickCommands.forEach { cmd ->
                        AssistChip(
                            onClick = { viewModel.handleVoiceSpoken(cmd, onNavigate, onOpenStock) },
                            label = { Text(cmd, fontSize = 11.sp) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = palette.cardDark,
                                labelColor = palette.primaryAccent
                            )
                        )
                    }
                }

                AnimatedVisibility(visible = isGenerating) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.primaryAccent,
                        trackColor = palette.cardDark
                    )
                }

                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.65f)) {
                                Text(
                                    text = "KANIKA: नमस्ते! मैं तैयार हूँ।",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "How can I assist you with your trades or phone tasks today?",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                                Spacer(Modifier.height(8.dp))
                                AssistChip(
                                    onClick = { viewModel.handleVoiceSpoken("निफ्टी 50 दिखाओ", onNavigate, onOpenStock) },
                                    label = { Text("Stock Analysis: NIFTY 50 • Open Live/Demo HUD", fontSize = 11.sp) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = palette.surfaceDark,
                                        labelColor = palette.bullishGreen
                                    )
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            HudMessageBubble(
                                message = msg,
                                isLastAssistant = msg == messages.lastOrNull { it.role == "assistant" },
                                onCopy = {
                                    clipboard.setText(AnnotatedString(msg.content))
                                    scope.launch { snackbarHostState.showSnackbar("Copied response") }
                                },
                                onRegenerate = { viewModel.regenerateLastResponse() },
                                onSpeak = { viewModel.speakMessage(msg.content) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularVoiceWaveButton(
                        isListening = isListening,
                        isGenerating = isGenerating,
                        onClick = {
                            if (isGenerating) viewModel.stopGeneration() else triggerVoice()
                        }
                    )
                }

                // Pill-shaped Input Dock matching approved KANIKA HUD design
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(palette.surfaceDark)
                        .border(1.dp, palette.primaryAccent.copy(alpha = 0.45f), RoundedCornerShape(28.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = triggerVoice,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isListening) palette.bearishRed else palette.cardDark)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Voice Input",
                            tint = if (isListening) Color.White else palette.primaryAccent
                        )
                    }

                    IconButton(
                        onClick = { chartPickerLauncher.launch("image/*") },
                        enabled = !isGenerating,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.cardDark)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = "AI Chart Vision",
                            tint = palette.primaryAccent
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                if (isListening) "Listening..." else "Tap to speak or type a prompt...",
                                color = palette.textSecondary
                            )
                        },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.primaryAccent,
                            unfocusedBorderColor = palette.cardBorder,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        shape = RoundedCornerShape(14.dp)
                    )

                    if (isGenerating) {
                        IconButton(
                            onClick = { viewModel.stopGeneration() },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.bearishRed)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color.White)
                        }
                    } else {
                        IconButton(
                            onClick = {
                                if (inputText.isNotBlank()) {
                                    viewModel.handleVoiceSpoken(inputText, onNavigate, onOpenStock)
                                    inputText = ""
                                }
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.primaryAccent)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = palette.background
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudMessageBubble(
    message: ChatMessage,
    isLastAssistant: Boolean,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onSpeak: () -> Unit
) {
    val palette = LocalKanikaTheme.current
    val isUser = message.role == "user"
    val bgBrush = when {
        message.isError -> Brush.linearGradient(
            listOf(palette.bearishRed.copy(alpha = 0.22f), palette.cardDark)
        )
        isUser -> Brush.linearGradient(
            listOf(Color(0xFF1A202E), Color(0xFF10141E))
        )
        else -> Brush.linearGradient(
            listOf(Color(0xFF1A0C12), Color(0xFF0D0E14))
        )
    }
    val borderColor = when {
        message.isError -> palette.bearishRed
        isUser -> palette.secondaryAccent.copy(alpha = 0.65f)
        else -> palette.primaryAccent.copy(alpha = 0.55f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgBrush)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isUser) "CMD // USER" else "KANIKA // ${message.providerUsed}",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = if (isUser) palette.secondaryAccent else palette.primaryAccent
            )
            if (!isUser) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Default.VolumeUp,
                        contentDescription = "Speak",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp).clickable { onSpeak() }
                    )
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Copy",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp).clickable { onCopy() }
                    )
                    if (isLastAssistant) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Regenerate",
                            tint = palette.primaryAccent,
                            modifier = Modifier.size(16.dp).clickable { onRegenerate() }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = message.content,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary
        )
    }
}
