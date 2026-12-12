package com.kanika.ai.security

import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.domain.model.FinancialPermissions
import com.kanika.ai.domain.model.OperatingMode

data class ProviderBillingMetadata(
    val provider: AiProvider,
    val isFreeTierAvailable: Boolean,
    val pricingModel: String,
    val estimatedCostPer1kTokensUsd: Double?, // null = unknown cost
    val billingDashboardUrl: String,
    val hardCapNote: String
)

data class FinancialCheckResult(
    val allowed: Boolean,
    val reason: String,
    val requiresManualApproval: Boolean = false,
    val estimatedRequestCostUsd: Double? = null
)

data class TwoStepApprovalInfo(
    val actionTitle: String,
    val serviceName: String,
    val providerName: String,
    val freeOrPaidStatus: String,
    val pricingModel: String,
    val estimatedCost: String,
    val recurringCharges: String,
    val billingCycle: String,
    val usageLimits: String,
    val autoRenewalStatus: String,
    val cancellationConditions: String
)

object FinancialGuard {

    fun getProviderBillingMetadata(provider: AiProvider, model: String): ProviderBillingMetadata {
        val isFreeModel = model.contains(":free", ignoreCase = true)
        return when (provider) {
            AiProvider.OPENAI -> ProviderBillingMetadata(
                provider = provider,
                isFreeTierAvailable = false,
                pricingModel = "Pay-as-you-go per token (USD)",
                estimatedCostPer1kTokensUsd = if (model.contains("mini")) 0.0004 else 0.005,
                billingDashboardUrl = "https://platform.openai.com/settings/organization/billing/limits",
                hardCapNote = "Set a Monthly Hard Budget Limit in OpenAI Billing Dashboard."
            )
            AiProvider.GEMINI -> ProviderBillingMetadata(
                provider = provider,
                isFreeTierAvailable = true,
                pricingModel = "Free tier (rate-limited) or Pay-as-you-go (Google AI Studio)",
                estimatedCostPer1kTokensUsd = if (model.contains("flash")) 0.0002 else 0.002,
                billingDashboardUrl = "https://aistudio.google.com/app/apikey",
                hardCapNote = "Keep Cloud Billing unlinked for strict Free Tier, or set GCP Budget Alerts."
            )
            AiProvider.QWEN -> ProviderBillingMetadata(
                provider = provider,
                isFreeTierAvailable = false,
                pricingModel = "Pay-as-you-go per token (Alibaba Cloud Model Studio)",
                estimatedCostPer1kTokensUsd = 0.0008,
                billingDashboardUrl = "https://www.alibabacloud.com/help/en/model-studio/billing",
                hardCapNote = "Configure Quota & Billing Alerts in Alibaba Cloud Console."
            )
            AiProvider.DEEPSEEK -> ProviderBillingMetadata(
                provider = provider,
                isFreeTierAvailable = false,
                pricingModel = "Pay-as-you-go per token (DeepSeek Platform)",
                estimatedCostPer1kTokensUsd = 0.0005,
                billingDashboardUrl = "https://platform.deepseek.com/usage",
                hardCapNote = "Prepaid balance only; disable auto-topup in DeepSeek Console."
            )
            AiProvider.CLAUDE -> ProviderBillingMetadata(
                provider = provider,
                isFreeTierAvailable = false,
                pricingModel = "Pay-as-you-go per token (Anthropic Console)",
                estimatedCostPer1kTokensUsd = if (model.contains("haiku")) 0.001 else 0.006,
                billingDashboardUrl = "https://console.anthropic.com/settings/limits",
                hardCapNote = "Set Monthly Spend Limit in Anthropic Console."
            )
            AiProvider.OPENROUTER -> ProviderBillingMetadata(
                provider = provider,
                isFreeTierAvailable = isFreeModel,
                pricingModel = if (isFreeModel) "Free Tier (:free model)" else "Pay-as-you-go credits",
                estimatedCostPer1kTokensUsd = if (isFreeModel) 0.0 else 0.001,
                billingDashboardUrl = "https://openrouter.ai/settings/credits",
                hardCapNote = "Use `:free` models or set a Key Credit Limit in OpenRouter."
            )
            AiProvider.CUSTOM_OPENAI -> ProviderBillingMetadata(
                provider = provider,
                isFreeTierAvailable = true,
                pricingModel = "Unknown / Custom Endpoint",
                estimatedCostPer1kTokensUsd = null, // Cost Unknown
                billingDashboardUrl = "Check your custom endpoint provider dashboard",
                hardCapNote = "Verify whether your custom endpoint is local (free) or cloud (paid)."
            )
        }
    }

    fun evaluateCloudAiRequest(
        operatingMode: OperatingMode,
        permissions: FinancialPermissions,
        provider: AiProvider,
        model: String,
        todaySpendUsd: Double,
        monthSpendUsd: Double
    ): FinancialCheckResult {
        if (operatingMode == OperatingMode.FORCE_OFFLINE) {
            return FinancialCheckResult(
                allowed = false,
                reason = "Blocked: LOCAL / FORCE_OFFLINE mode is active. No cloud API calls allowed."
            )
        }
        if (!permissions.cloudPermission) {
            return FinancialCheckResult(
                allowed = false,
                reason = "Blocked: Global Cloud Permission is OFF. Enable it manually in Financial Controls."
            )
        }
        if (!permissions.apiPermission) {
            return FinancialCheckResult(
                allowed = false,
                reason = "Blocked: API Permission is OFF. Enable it manually in Financial Controls."
            )
        }
        if (!permissions.isProviderEnabled(provider)) {
            return FinancialCheckResult(
                allowed = false,
                reason = "Blocked: ${provider.displayName} is Disabled by Default. Enable it individually in Financial Controls."
            )
        }

        val meta = getProviderBillingMetadata(provider, model)
        if (meta.estimatedCostPer1kTokensUsd == null && !permissions.allowUnknownCostRequests) {
            return FinancialCheckResult(
                allowed = false,
                reason = "Blocked: Cost for ${provider.displayName} ($model) is UNKNOWN. Manual approval required before sending.",
                requiresManualApproval = true,
                estimatedRequestCostUsd = null
            )
        }

        if (todaySpendUsd >= permissions.dailyCostLimitUsd) {
            return FinancialCheckResult(
                allowed = false,
                reason = "Blocked: Daily API spend cap (\$${"%.4f".format(todaySpendUsd)} / \$${"%.2f".format(permissions.dailyCostLimitUsd)}) reached."
            )
        }
        if (monthSpendUsd >= permissions.monthlyCostLimitUsd) {
            return FinancialCheckResult(
                allowed = false,
                reason = "Blocked: Monthly API spend cap (\$${"%.4f".format(monthSpendUsd)} / \$${"%.2f".format(permissions.monthlyCostLimitUsd)}) reached."
            )
        }

        return FinancialCheckResult(
            allowed = true,
            reason = "Authorized by user",
            estimatedRequestCostUsd = meta.estimatedCostPer1kTokensUsd
        )
    }

    fun buildTwoStepApprovalInfoForProvider(provider: AiProvider, model: String): TwoStepApprovalInfo {
        val meta = getProviderBillingMetadata(provider, model)
        val costText = meta.estimatedCostPer1kTokensUsd?.let {
            if (it == 0.0) "\$0.00 (Free Tier model)" else "~\$${"%.4f".format(it)} per 1K tokens"
        } ?: "Unknown (depends on endpoint)"
        return TwoStepApprovalInfo(
            actionTitle = "Enable ${provider.displayName}",
            serviceName = "${provider.displayName} API",
            providerName = provider.displayName,
            freeOrPaidStatus = if (meta.isFreeTierAvailable) "Free Tier Available / Pay-Per-Use" else "Paid API (Your Key)",
            pricingModel = meta.pricingModel,
            estimatedCost = costText,
            recurringCharges = "None from KANIKA (provider bills per token if paid)",
            billingCycle = "Per-request / Provider monthly cycle",
            usageLimits = "App caps enforced; ${meta.hardCapNote}",
            autoRenewalStatus = "OFF (Manual only)",
            cancellationConditions = "Disconnect or disable anytime in Financial Controls."
        )
    }
}
