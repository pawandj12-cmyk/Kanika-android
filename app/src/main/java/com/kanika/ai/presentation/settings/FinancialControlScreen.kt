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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanika.ai.AppContainer
import com.kanika.ai.database.FinancialAuditEntity
import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.domain.model.FinancialPermissions
import com.kanika.ai.presentation.components.KanikaCard
import com.kanika.ai.presentation.theme.LocalKanikaTheme
import com.kanika.ai.security.FinancialGuard
import com.kanika.ai.security.TwoStepApprovalInfo
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PendingFinancialApproval(
    val info: TwoStepApprovalInfo,
    val onConfirm: suspend () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancialControlScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val palette = LocalKanikaTheme.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val permissions by container.settingsStore.financialPermissionsFlow
        .collectAsState(initial = FinancialPermissions())
    val auditLogs by container.database.financialAuditDao().observeFinancialLogs()
        .collectAsState(initial = emptyList())

    var statusBanner by remember { mutableStateOf<String?>(null) }
    var pendingApproval by remember { mutableStateOf<PendingFinancialApproval?>(null) }

    // Spend caps
    var dailyCapText by remember(permissions.dailyCostLimitUsd) {
        mutableStateOf(permissions.dailyCostLimitUsd.toString())
    }
    var monthlyCapText by remember(permissions.monthlyCostLimitUsd) {
        mutableStateOf(permissions.monthlyCostLimitUsd.toString())
    }

    // Provider-wise manual controls
    var selectedProvider by remember { mutableStateOf(AiProvider.GEMINI) }
    var providerKeyText by remember(selectedProvider) {
        mutableStateOf(container.keyStore.getAiApiKey(selectedProvider))
    }
    var providerModelText by remember(selectedProvider) {
        mutableStateOf(selectedProvider.defaultModels.first())
    }
    var providerEndpointText by remember(selectedProvider) {
        mutableStateOf(selectedProvider.defaultEndpoint)
    }
    var isTestingProvider by remember { mutableStateOf(false) }

    // Usage totals from AiAuditDao
    var todaySpendUsd by remember { mutableStateOf(0.0) }
    var monthSpendUsd by remember { mutableStateOf(0.0) }

    LaunchedEffect(auditLogs.size) {
        val now = System.currentTimeMillis()
        todaySpendUsd = container.database.aiAuditDao().getTotalCostSince(now - 24L * 3600L * 1000L)
        monthSpendUsd = container.database.aiAuditDao().getTotalCostSince(now - 30L * 24L * 3600L * 1000L)
    }

    LaunchedEffect(selectedProvider) {
        providerKeyText = container.keyStore.getAiApiKey(selectedProvider)
        providerModelText = selectedProvider.defaultModels.first()
        providerEndpointText = selectedProvider.defaultEndpoint
    }

    // Two-Step Financial Approval Dialog (16.5)
    pendingApproval?.let { pending ->
        val info = pending.info
        AlertDialog(
            onDismissRequest = { pendingApproval = null },
            containerColor = palette.cardDark,
            titleContentColor = palette.primaryAccent,
            textContentColor = palette.textPrimary,
            title = {
                Text("Step 1/2: Financial Disclosure — ${info.actionTitle}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("• Service: ${info.serviceName}", fontSize = 12.sp)
                    Text("• Provider: ${info.providerName}", fontSize = 12.sp)
                    Text("• Tier: ${info.freeOrPaidStatus}", fontSize = 12.sp)
                    Text("• Pricing Model: ${info.pricingModel}", fontSize = 12.sp)
                    Text("• Estimated Cost: ${info.estimatedCost}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.amberWarn)
                    Text("• Recurring Charges: ${info.recurringCharges}", fontSize = 12.sp)
                    Text("• Billing Cycle: ${info.billingCycle}", fontSize = 12.sp)
                    Text("• Usage Limits: ${info.usageLimits}", fontSize = 12.sp)
                    Text("• Auto-Renewal: ${info.autoRenewalStatus}", fontSize = 12.sp, color = palette.bullishGreen)
                    Text("• Cancellation: ${info.cancellationConditions}", fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val action = pending.onConfirm
                        pendingApproval = null
                        scope.launch { action() }
                    }
                ) {
                    Text("Step 2: Confirm & Authorize")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingApproval = null }) {
                    Text("Deny / Cancel")
                }
            }
        )
    }

    val requestPermissionChange: (String, String, Boolean, (FinancialPermissions) -> FinancialPermissions) -> Unit =
        { title, detail, newValue, transform ->
            if (!newValue) {
                scope.launch {
                    container.settingsStore.updateFinancialPermissions(transform(permissions))
                    container.database.financialAuditDao().insertFinancialLog(
                        FinancialAuditEntity(
                            provider = "CENTRAL_POLICY",
                            requestedAction = "Disable $title",
                            estimatedCostUsd = 0.0,
                            approvalStatus = "DISABLED_BY_USER",
                            actualUsageNote = "$title turned OFF",
                            connectionStatus = "OFF"
                        )
                    )
                    statusBanner = "$title turned OFF."
                }
            } else {
                pendingApproval = PendingFinancialApproval(
                    info = TwoStepApprovalInfo(
                        actionTitle = "Enable $title",
                        serviceName = title,
                        providerName = "KANIKA Central Financial Policy",
                        freeOrPaidStatus = "Permission Gate (No automatic billing)",
                        pricingModel = detail,
                        estimatedCost = "Depends on provider & your explicit caps",
                        recurringCharges = "None from KANIKA",
                        billingCycle = "Manual / Per-Action only",
                        usageLimits = "Daily cap \$${"%.2f".format(permissions.dailyCostLimitUsd)} / Monthly cap \$${"%.2f".format(permissions.monthlyCostLimitUsd)}",
                        autoRenewalStatus = "OFF (Manual only)",
                        cancellationConditions = "Revoke anytime with one tap or Emergency Kill Switch."
                    ),
                    onConfirm = {
                        container.settingsStore.updateFinancialPermissions(transform(permissions))
                        container.database.financialAuditDao().insertFinancialLog(
                            FinancialAuditEntity(
                                provider = "CENTRAL_POLICY",
                                requestedAction = "Enable $title",
                                estimatedCostUsd = 0.0,
                                approvalStatus = "APPROVED_BY_USER",
                                actualUsageNote = "$title authorized via two-step dialog",
                                connectionStatus = "ON"
                            )
                        )
                        statusBanner = "$title enabled."
                    }
                )
            }
        }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surfaceDark),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text("Financial & API Guard", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Default DENIED • Zero Auto-Billing • Manual Only", fontSize = 11.sp, color = palette.primaryAccent)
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
            statusBanner?.let { msg ->
                item {
                    KanikaCard(highlightColor = palette.primaryAccent) {
                        Text(msg, fontSize = 13.sp, color = palette.primaryAccent)
                    }
                }
            }

            // Emergency Kill Switch
            item {
                KanikaCard(highlightColor = palette.bearishRed) {
                    Text("Emergency Kill Switch", fontWeight = FontWeight.Bold, color = palette.bearishRed)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Immediately turns OFF all 9 financial permissions and disables every cloud AI provider.",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                container.settingsStore.revokeAllCloudAccess()
                                container.database.financialAuditDao().insertFinancialLog(
                                    FinancialAuditEntity(
                                        provider = "ALL_PROVIDERS",
                                        requestedAction = "Emergency Kill Switch",
                                        estimatedCostUsd = 0.0,
                                        approvalStatus = "REVOKED",
                                        actualUsageNote = "All cloud permissions & providers disabled",
                                        connectionStatus = "OFF"
                                    )
                                )
                                statusBanner = "KILL SWITCH ACTIVATED: All cloud providers & paid permissions are now OFF."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.bearishRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Disable All Cloud Providers & APIs", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Central 9 Financial Permissions (All Default OFF)
            item {
                KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.45f)) {
                    Text("Central Financial Permissions (Default: DENIED)", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    PermissionToggleRow(
                        label = "1. API Permission",
                        description = "Allow external API calls when provider is also enabled",
                        checked = permissions.apiPermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("API Permission", "Per-request API usage", v) {
                                it.copy(apiPermission = v)
                            }
                        }
                    )
                    PermissionToggleRow(
                        label = "2. Cloud AI Permission",
                        description = "Allow cloud AI inference (OFF = Local Mode only)",
                        checked = permissions.cloudPermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("Cloud AI Permission", "Cloud LLM inference", v) {
                                it.copy(cloudPermission = v)
                            }
                        }
                    )
                    PermissionToggleRow(
                        label = "3. Server Rental Permission",
                        description = "Cloud VPS / Compute rental (must stay OFF unless manually approved)",
                        checked = permissions.serverRentalPermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("Server Rental Permission", "External VPS rental", v) {
                                it.copy(serverRentalPermission = v)
                            }
                        }
                    )
                    PermissionToggleRow(
                        label = "4. GPU Rental Permission",
                        description = "Cloud GPU compute rental",
                        checked = permissions.gpuRentalPermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("GPU Rental Permission", "Cloud GPU billing", v) {
                                it.copy(gpuRentalPermission = v)
                            }
                        }
                    )
                    PermissionToggleRow(
                        label = "5. Subscription Permission",
                        description = "Any recurring subscription service",
                        checked = permissions.subscriptionPermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("Subscription Permission", "Recurring subscription", v) {
                                it.copy(subscriptionPermission = v)
                            }
                        }
                    )
                    PermissionToggleRow(
                        label = "6. Storage Purchase Permission",
                        description = "Paid cloud storage or database upgrades",
                        checked = permissions.storagePurchasePermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("Storage Purchase Permission", "Paid cloud storage", v) {
                                it.copy(storagePurchasePermission = v)
                            }
                        }
                    )
                    PermissionToggleRow(
                        label = "7. Paid Upgrade Permission",
                        description = "Paid plan or tier upgrades",
                        checked = permissions.paidUpgradePermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("Paid Upgrade Permission", "Plan tier upgrade", v) {
                                it.copy(paidUpgradePermission = v)
                            }
                        }
                    )
                    PermissionToggleRow(
                        label = "8. Auto-Renewal Permission",
                        description = "Automatic renewals (Strongly recommended: OFF)",
                        checked = permissions.autoRenewalPermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("Auto-Renewal Permission", "Auto-renewal billing", v) {
                                it.copy(autoRenewalPermission = v)
                            }
                        }
                    )
                    PermissionToggleRow(
                        label = "9. Paid Deployment Permission",
                        description = "Paid cloud deployment or hosting",
                        checked = permissions.paidDeploymentPermission,
                        onCheckedChange = { v ->
                            requestPermissionChange("Paid Deployment Permission", "Paid hosting deployment", v) {
                                it.copy(paidDeploymentPermission = v)
                            }
                        }
                    )
                }
            }

            // Spend Caps & Unknown Cost Protection
            item {
                KanikaCard {
                    Text("API Cost Protection & Spend Caps", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tracked Usage: Today \$${"%.4f".format(todaySpendUsd)} / \$${"%.2f".format(permissions.dailyCostLimitUsd)}  |  30d \$${"%.4f".format(monthSpendUsd)} / \$${"%.2f".format(permissions.monthlyCostLimitUsd)}",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dailyCapText,
                            onValueChange = { dailyCapText = it },
                            label = { Text("Daily Cap (USD)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = monthlyCapText,
                            onValueChange = { monthlyCapText = it },
                            label = { Text("Monthly Cap (USD)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    PermissionToggleRow(
                        label = "Allow Unknown-Cost Endpoints",
                        description = "If OFF (recommended), requests with unknown pricing are blocked.",
                        checked = permissions.allowUnknownCostRequests,
                        onCheckedChange = { v ->
                            requestPermissionChange("Allow Unknown-Cost Requests", "Custom endpoints with unverified cost", v) {
                                it.copy(allowUnknownCostRequests = v)
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val d = dailyCapText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 1.0
                            val m = monthlyCapText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0
                            scope.launch {
                                container.settingsStore.updateFinancialPermissions(
                                    permissions.copy(dailyCostLimitUsd = d, monthlyCostLimitUsd = m)
                                )
                                statusBanner = "Spend caps saved: Daily \$$d / Monthly \$$m."
                            }
                        }
                    ) { Text("Save Spend Caps") }
                }
            }

            // Provider-Wise Manual Controls
            item {
                val billingMeta = remember(selectedProvider, providerModelText) {
                    FinancialGuard.getProviderBillingMetadata(selectedProvider, providerModelText)
                }
                val isEnabled = permissions.isProviderEnabled(selectedProvider)
                val hasKey = providerKeyText.isNotBlank()

                KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.45f)) {
                    Text("Provider-Wise Manual Authorization", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiProvider.entries.forEach { p ->
                            val active = permissions.isProviderEnabled(p)
                            FilterChip(
                                selected = selectedProvider == p,
                                onClick = { selectedProvider = p },
                                label = {
                                    Text(
                                        "${p.displayName} ${if (active) "[ON]" else "[OFF]"}",
                                        fontSize = 11.sp
                                    )
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Status: ${if (isEnabled) "ENABLED" else "DISABLED (Default)"} • Key: ${if (hasKey) "Stored Encrypted" else "Not Set"}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isEnabled) palette.bullishGreen else palette.amberWarn
                    )
                    Text("Pricing: ${billingMeta.pricingModel}", fontSize = 11.sp, color = palette.textSecondary)
                    Text(
                        "Est. Cost / 1K tokens: ${billingMeta.estimatedCostPer1kTokensUsd?.let { "\$$it" } ?: "UNKNOWN (Blocked unless approved)"}",
                        fontSize = 11.sp,
                        color = palette.textSecondary
                    )
                    Text(billingMeta.hardCapNote, fontSize = 11.sp, color = palette.textSecondary)

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable ${selectedProvider.displayName}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { turnOn ->
                                if (!turnOn) {
                                    scope.launch {
                                        container.settingsStore.setProviderEnabled(selectedProvider, false)
                                        container.database.financialAuditDao().insertFinancialLog(
                                            FinancialAuditEntity(
                                                provider = selectedProvider.name,
                                                requestedAction = "Disable Provider",
                                                estimatedCostUsd = 0.0,
                                                approvalStatus = "DISABLED_BY_USER",
                                                actualUsageNote = "${selectedProvider.displayName} disabled manually",
                                                connectionStatus = "OFF"
                                            )
                                        )
                                        statusBanner = "${selectedProvider.displayName} disabled."
                                    }
                                } else {
                                    val info = FinancialGuard.buildTwoStepApprovalInfoForProvider(selectedProvider, providerModelText)
                                    pendingApproval = PendingFinancialApproval(
                                        info = info,
                                        onConfirm = {
                                            container.settingsStore.setProviderEnabled(selectedProvider, true)
                                            container.database.financialAuditDao().insertFinancialLog(
                                                FinancialAuditEntity(
                                                    provider = selectedProvider.name,
                                                    requestedAction = "Enable Provider ($providerModelText)",
                                                    estimatedCostUsd = billingMeta.estimatedCostPer1kTokensUsd,
                                                    approvalStatus = "APPROVED_BY_USER",
                                                    actualUsageNote = "Provider enabled individually (no other providers affected)",
                                                    connectionStatus = "ON"
                                                )
                                            )
                                            statusBanner = "${selectedProvider.displayName} enabled individually."
                                        }
                                    )
                                }
                            }
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = providerKeyText,
                        onValueChange = { providerKeyText = it },
                        label = { Text("${selectedProvider.displayName} API Key (Manual Only)") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = providerModelText,
                        onValueChange = { providerModelText = it },
                        label = { Text("Model") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = providerEndpointText,
                        onValueChange = { providerEndpointText = it },
                        label = { Text("Endpoint") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                // Saving a key NEVER triggers an automatic API call (16.4)
                                container.keyStore.saveAiApiKey(selectedProvider, providerKeyText)
                                scope.launch {
                                    container.database.financialAuditDao().insertFinancialLog(
                                        FinancialAuditEntity(
                                            provider = selectedProvider.name,
                                            requestedAction = "Save API Key (No Network Call)",
                                            estimatedCostUsd = 0.0,
                                            approvalStatus = "KEY_STORED_ONLY",
                                            actualUsageNote = "Encrypted in Android Keystore; zero auto-call",
                                            connectionStatus = if (isEnabled) "ON" else "OFF"
                                        )
                                    )
                                }
                                statusBanner = "${selectedProvider.displayName} key saved encrypted. No automatic API call made."
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Save Key Only") }

                        OutlinedButton(
                            enabled = !isTestingProvider,
                            onClick = {
                                scope.launch {
                                    isTestingProvider = true
                                    val check = FinancialGuard.evaluateCloudAiRequest(
                                        operatingMode = com.kanika.ai.domain.model.OperatingMode.AUTO,
                                        permissions = permissions,
                                        provider = selectedProvider,
                                        model = providerModelText,
                                        todaySpendUsd = todaySpendUsd,
                                        monthSpendUsd = monthSpendUsd
                                    )
                                    if (!check.allowed) {
                                        container.database.financialAuditDao().insertFinancialLog(
                                            FinancialAuditEntity(
                                                provider = selectedProvider.name,
                                                requestedAction = "Manual Test Connection",
                                                estimatedCostUsd = check.estimatedRequestCostUsd,
                                                approvalStatus = "BLOCKED",
                                                actualUsageNote = check.reason,
                                                connectionStatus = "BLOCKED"
                                            )
                                        )
                                        statusBanner = check.reason
                                    } else {
                                        val res = container.aiApiService.testConnection(
                                            selectedProvider,
                                            providerEndpointText,
                                            providerModelText,
                                            providerKeyText
                                        )
                                        val msg = res.fold(
                                            onSuccess = { it },
                                            onFailure = { "Failed: ${it.message}" }
                                        )
                                        container.database.financialAuditDao().insertFinancialLog(
                                            FinancialAuditEntity(
                                                provider = selectedProvider.name,
                                                requestedAction = "Manual Test Connection",
                                                estimatedCostUsd = check.estimatedRequestCostUsd,
                                                approvalStatus = "EXECUTED",
                                                actualUsageNote = msg,
                                                connectionStatus = if (res.isSuccess) "CONNECTED" else "ERROR"
                                            )
                                        )
                                        statusBanner = msg
                                    }
                                    isTestingProvider = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (isTestingProvider) "Testing..." else "Test Connection") }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (billingMeta.billingDashboardUrl.startsWith("http")) {
                                    runCatching { uriHandler.openUri(billingMeta.billingDashboardUrl) }
                                } else {
                                    statusBanner = billingMeta.billingDashboardUrl
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Billing Dashboard") }

                        OutlinedButton(
                            onClick = {
                                container.keyStore.saveAiApiKey(selectedProvider, "")
                                providerKeyText = ""
                                scope.launch {
                                    container.settingsStore.setProviderEnabled(selectedProvider, false)
                                    container.database.financialAuditDao().insertFinancialLog(
                                        FinancialAuditEntity(
                                            provider = selectedProvider.name,
                                            requestedAction = "Disconnect Provider",
                                            estimatedCostUsd = 0.0,
                                            approvalStatus = "DISCONNECTED",
                                            actualUsageNote = "Key removed and provider disabled",
                                            connectionStatus = "OFF"
                                        )
                                    )
                                }
                                statusBanner = "${selectedProvider.displayName} disconnected and key removed."
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Disconnect") }
                    }
                }
            }

            // Financial Audit Log (Never stores API keys)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Financial Audit Log (${auditLogs.size})", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    TextButton(onClick = {
                        scope.launch { container.database.financialAuditDao().clearFinancialLogs() }
                    }) {
                        Text("Clear Logs", fontSize = 11.sp)
                    }
                }
            }
            if (auditLogs.isEmpty()) {
                item {
                    KanikaCard {
                        Text("No financial actions logged yet. All cloud/paid permissions start DENIED.", fontSize = 12.sp, color = palette.textSecondary)
                    }
                }
            } else {
                items(auditLogs) { entry ->
                    val timeFmt = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()) }
                    KanikaCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${entry.provider} • ${entry.requestedAction}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                entry.approvalStatus,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = when (entry.approvalStatus) {
                                    "APPROVED_BY_USER", "EXECUTED" -> palette.bullishGreen
                                    "BLOCKED", "REVOKED" -> palette.bearishRed
                                    else -> palette.amberWarn
                                }
                            )
                        }
                        Text(entry.actualUsageNote, fontSize = 11.sp, color = palette.textSecondary)
                        Text(
                            "${timeFmt.format(Date(entry.timestamp))} • Est: ${entry.estimatedCostUsd?.let { "\$$it" } ?: "N/A"} • Status: ${entry.connectionStatus}",
                            fontSize = 10.sp,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionToggleRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalKanikaTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(description, fontSize = 11.sp, color = palette.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
