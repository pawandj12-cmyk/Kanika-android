package com.kanika.ai

import com.kanika.ai.domain.model.AiProvider
import com.kanika.ai.domain.model.FinancialPermissions
import com.kanika.ai.domain.model.OperatingMode
import com.kanika.ai.network.AiApiService
import com.kanika.ai.security.FinancialGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialControlTest {

    @Test
    fun `1_all_9_central_financial_permissions_and_providers_default_to_denied`() {
        val defaults = FinancialPermissions()
        assertFalse(defaults.apiPermission)
        assertFalse(defaults.cloudPermission)
        assertFalse(defaults.serverRentalPermission)
        assertFalse(defaults.gpuRentalPermission)
        assertFalse(defaults.subscriptionPermission)
        assertFalse(defaults.storagePurchasePermission)
        assertFalse(defaults.paidUpgradePermission)
        assertFalse(defaults.autoRenewalPermission)
        assertFalse(defaults.paidDeploymentPermission)
        assertFalse(defaults.allowUnknownCostRequests)
        assertTrue(defaults.enabledProviders.isEmpty())
        AiProvider.entries.forEach { provider ->
            assertFalse("${provider.name} must be disabled by default", defaults.isProviderEnabled(provider))
        }
    }

    @Test
    fun `2_cloud_ai_request_blocked_when_central_permissions_are_default_denied`() {
        val result = FinancialGuard.evaluateCloudAiRequest(
            operatingMode = OperatingMode.AUTO,
            permissions = FinancialPermissions(),
            provider = AiProvider.OPENAI,
            model = "gpt-4o-mini",
            todaySpendUsd = 0.0,
            monthSpendUsd = 0.0
        )
        assertFalse(result.allowed)
        assertTrue(result.reason.contains("Blocked"))
    }

    @Test
    fun `3_cloud_ai_blocked_when_global_perms_on_but_provider_not_explicitly_enabled`() {
        val perms = FinancialPermissions(
            apiPermission = true,
            cloudPermission = true,
            enabledProviders = emptySet()
        )
        val result = FinancialGuard.evaluateCloudAiRequest(
            operatingMode = OperatingMode.AUTO,
            permissions = perms,
            provider = AiProvider.GEMINI,
            model = "gemini-2.5-flash",
            todaySpendUsd = 0.0,
            monthSpendUsd = 0.0
        )
        assertFalse(result.allowed)
        assertTrue(result.reason.contains("Disabled by Default"))
    }

    @Test
    fun `4_enabling_one_provider_does_not_enable_any_other_provider`() {
        val perms = FinancialPermissions(
            apiPermission = true,
            cloudPermission = true,
            enabledProviders = setOf(AiProvider.GEMINI)
        )
        assertTrue(perms.isProviderEnabled(AiProvider.GEMINI))
        AiProvider.entries.filter { it != AiProvider.GEMINI }.forEach { other ->
            assertFalse("${other.name} must remain disabled", perms.isProviderEnabled(other))
            val check = FinancialGuard.evaluateCloudAiRequest(
                operatingMode = OperatingMode.AUTO,
                permissions = perms,
                provider = other,
                model = other.defaultModels.first(),
                todaySpendUsd = 0.0,
                monthSpendUsd = 0.0
            )
            assertFalse(check.allowed)
        }
    }

    @Test
    fun `5_provider_isolation_blocks_unapproved_paid_fallback_providers`() {
        val perms = FinancialPermissions(
            apiPermission = true,
            cloudPermission = true,
            enabledProviders = setOf(AiProvider.DEEPSEEK)
        )
        val deepseekAllowed = FinancialGuard.evaluateCloudAiRequest(
            OperatingMode.AUTO, perms, AiProvider.DEEPSEEK, "deepseek-chat", 0.0, 0.0
        )
        val openaiBlocked = FinancialGuard.evaluateCloudAiRequest(
            OperatingMode.AUTO, perms, AiProvider.OPENAI, "gpt-4o", 0.0, 0.0
        )
        val claudeBlocked = FinancialGuard.evaluateCloudAiRequest(
            OperatingMode.AUTO, perms, AiProvider.CLAUDE, "claude-3-5-sonnet-latest", 0.0, 0.0
        )
        assertTrue(deepseekAllowed.allowed)
        assertFalse(openaiBlocked.allowed)
        assertFalse(claudeBlocked.allowed)
    }

    @Test
    fun `6_two_step_approval_info_contains_all_required_disclosure_fields`() {
        val info = FinancialGuard.buildTwoStepApprovalInfoForProvider(AiProvider.CLAUDE, "claude-3-5-sonnet-latest")
        assertTrue(info.serviceName.isNotBlank())
        assertTrue(info.providerName.contains("Claude"))
        assertTrue(info.freeOrPaidStatus.isNotBlank())
        assertTrue(info.pricingModel.isNotBlank())
        assertTrue(info.estimatedCost.isNotBlank())
        assertTrue(info.recurringCharges.isNotBlank())
        assertTrue(info.billingCycle.isNotBlank())
        assertTrue(info.usageLimits.isNotBlank())
        assertEquals("OFF (Manual only)", info.autoRenewalStatus)
        assertTrue(info.cancellationConditions.isNotBlank())
    }

    @Test
    fun `7_daily_cost_limit_blocks_requests_when_reached`() {
        val perms = FinancialPermissions(
            apiPermission = true,
            cloudPermission = true,
            dailyCostLimitUsd = 1.0,
            monthlyCostLimitUsd = 10.0,
            enabledProviders = setOf(AiProvider.OPENAI)
        )
        val result = FinancialGuard.evaluateCloudAiRequest(
            OperatingMode.AUTO, perms, AiProvider.OPENAI, "gpt-4o-mini", todaySpendUsd = 1.0, monthSpendUsd = 1.0
        )
        assertFalse(result.allowed)
        assertTrue(result.reason.contains("Daily API spend cap"))
    }

    @Test
    fun `8_monthly_cost_limit_blocks_requests_when_reached`() {
        val perms = FinancialPermissions(
            apiPermission = true,
            cloudPermission = true,
            dailyCostLimitUsd = 5.0,
            monthlyCostLimitUsd = 5.0,
            enabledProviders = setOf(AiProvider.OPENAI)
        )
        val result = FinancialGuard.evaluateCloudAiRequest(
            OperatingMode.AUTO, perms, AiProvider.OPENAI, "gpt-4o-mini", todaySpendUsd = 0.2, monthSpendUsd = 5.0
        )
        assertFalse(result.allowed)
        assertTrue(result.reason.contains("Monthly API spend cap"))
    }

    @Test
    fun `9_unknown_cost_endpoint_blocked_unless_explicitly_approved`() {
        val perms = FinancialPermissions(
            apiPermission = true,
            cloudPermission = true,
            allowUnknownCostRequests = false,
            enabledProviders = setOf(AiProvider.CUSTOM_OPENAI)
        )
        val blocked = FinancialGuard.evaluateCloudAiRequest(
            OperatingMode.AUTO, perms, AiProvider.CUSTOM_OPENAI, "custom-model", 0.0, 0.0
        )
        assertFalse(blocked.allowed)
        assertTrue(blocked.requiresManualApproval)
        assertNull(blocked.estimatedRequestCostUsd)

        val approvedPerms = perms.copy(allowUnknownCostRequests = true)
        val allowed = FinancialGuard.evaluateCloudAiRequest(
            OperatingMode.AUTO, approvedPerms, AiProvider.CUSTOM_OPENAI, "custom-model", 0.0, 0.0
        )
        assertTrue(allowed.allowed)
    }

    @Test
    fun `10_force_offline_blocks_all_cloud_requests_even_when_permissions_enabled`() {
        val perms = FinancialPermissions(
            apiPermission = true,
            cloudPermission = true,
            enabledProviders = setOf(AiProvider.GEMINI, AiProvider.OPENAI)
        )
        val result = FinancialGuard.evaluateCloudAiRequest(
            OperatingMode.FORCE_OFFLINE, perms, AiProvider.GEMINI, "gemini-2.5-flash", 0.0, 0.0
        )
        assertFalse(result.allowed)
        assertTrue(result.reason.contains("FORCE_OFFLINE"))
    }

    @Test
    fun `11_claude_response_parser_extracts_text_tokens_and_cost`() {
        val apiService = AiApiService()
        val mockClaudeJson = """
            {
              "content": [{"type": "text", "text": "{\"symbol\":\"TCS\",\"trend\":\"BULLISH\"}"}],
              "usage": {"input_tokens": 300, "output_tokens": 100}
            }
        """.trimIndent()
        val parsed = apiService.parseClaudeResponse(mockClaudeJson, 180L, "claude-3-5-sonnet-latest")
        assertTrue(parsed.text.contains("TCS"))
        assertEquals(300, parsed.promptTokens)
        assertEquals(100, parsed.completionTokens)
        assertTrue(parsed.estimatedCostUsd > 0.0)
    }

    @Test
    fun `12_kill_switch_reset_immediately_blocks_previously_enabled_providers`() {
        val activePerms = FinancialPermissions(
            apiPermission = true,
            cloudPermission = true,
            enabledProviders = setOf(AiProvider.QWEN, AiProvider.GEMINI)
        )
        assertTrue(
            FinancialGuard.evaluateCloudAiRequest(
                OperatingMode.AUTO, activePerms, AiProvider.QWEN, "qwen-plus", 0.0, 0.0
            ).allowed
        )

        // Simulate Emergency Kill Switch reset
        val revokedPerms = FinancialPermissions()
        assertFalse(
            FinancialGuard.evaluateCloudAiRequest(
                OperatingMode.AUTO, revokedPerms, AiProvider.QWEN, "qwen-plus", 0.0, 0.0
            ).allowed
        )
    }

    @Test
    fun `13_openrouter_free_model_reports_zero_cost_while_paid_model_reports_positive_cost`() {
        val freeMeta = FinancialGuard.getProviderBillingMetadata(
            AiProvider.OPENROUTER,
            "meta-llama/llama-3.3-70b-instruct:free"
        )
        val paidMeta = FinancialGuard.getProviderBillingMetadata(
            AiProvider.OPENROUTER,
            "openai/gpt-4o"
        )
        assertTrue(freeMeta.isFreeTierAvailable)
        assertEquals(0.0, freeMeta.estimatedCostPer1kTokensUsd ?: -1.0, 0.00001)
        assertFalse(paidMeta.isFreeTierAvailable)
        assertTrue((paidMeta.estimatedCostPer1kTokensUsd ?: 0.0) > 0.0)
    }
}
