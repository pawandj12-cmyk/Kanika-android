package com.kanika.ai.risk

import com.kanika.ai.domain.model.PositionSizeResult
import com.kanika.ai.domain.model.RiskConfig
import kotlin.math.abs
import kotlin.math.floor

object RiskCalculator {

    fun calculatePositionSize(
        config: RiskConfig,
        entryPrice: Double,
        stopLossPrice: Double,
        targetPrice: Double,
        currentOpenPositions: Int,
        todayRealizedLoss: Double
    ): PositionSizeResult {
        val warnings = mutableListOf<String>()

        if (entryPrice <= 0.0 || stopLossPrice <= 0.0) {
            return PositionSizeResult(
                riskAmount = 0.0,
                riskPerShare = 0.0,
                recommendedQty = 0,
                positionValue = 0.0,
                riskRewardRatio = 0.0,
                warnings = listOf("Entry and Stop Loss prices must be positive.")
            )
        }

        val riskPerShare = abs(entryPrice - stopLossPrice)
        if (riskPerShare < 1e-4) {
            return PositionSizeResult(
                riskAmount = 0.0,
                riskPerShare = 0.0,
                recommendedQty = 0,
                positionValue = 0.0,
                riskRewardRatio = 0.0,
                warnings = listOf("Stop loss cannot equal entry price.")
            )
        }

        val riskAmount = config.capital * (config.riskPerTradePercent / 100.0)
        val rawQty = floor(riskAmount / riskPerShare).toInt()
        val maxAffordableQty = floor(config.capital / entryPrice).toInt()
        val qty = minOf(rawQty, maxAffordableQty).coerceAtLeast(0)

        val rewardPerShare = abs(targetPrice - entryPrice)
        val rrRatio = if (riskPerShare > 0) rewardPerShare / riskPerShare else 0.0

        val dailyLossLimitAmount = config.capital * (config.dailyLossLimitPercent / 100.0)
        if (todayRealizedLoss >= dailyLossLimitAmount) {
            warnings.add("Daily loss limit (${config.dailyLossLimitPercent}%) reached or exceeded. Halt new trades.")
        }
        if (currentOpenPositions >= config.maxOpenPositions) {
            warnings.add("Maximum open positions (${config.maxOpenPositions}) reached.")
        }
        if (rrRatio in 0.01..1.49) {
            warnings.add("Risk-Reward ratio (${"%.2f".format(rrRatio)}) is below 1:1.5 threshold.")
        }
        if (config.riskPerTradePercent > 2.0) {
            warnings.add("Risk per trade (${config.riskPerTradePercent}%) exceeds conservative 2% threshold.")
        }

        return PositionSizeResult(
            riskAmount = riskAmount,
            riskPerShare = riskPerShare,
            recommendedQty = qty,
            positionValue = qty * entryPrice,
            riskRewardRatio = rrRatio,
            warnings = warnings
        )
    }
}
