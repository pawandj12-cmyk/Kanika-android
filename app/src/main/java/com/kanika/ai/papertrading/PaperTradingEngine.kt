package com.kanika.ai.papertrading

import com.kanika.ai.database.PaperPositionEntity
import com.kanika.ai.database.PaperTradeEntity
import com.kanika.ai.database.PaperTradingDao
import com.kanika.ai.domain.model.PaperPosition
import com.kanika.ai.domain.model.PaperTrade
import com.kanika.ai.domain.model.RiskConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

data class PaperPortfolioStats(
    val virtualCapital: Double,
    val realizedPnl: Double,
    val totalTrades: Int,
    val winRatePercent: Double,
    val maxDrawdownPercent: Double
)

class PaperTradingEngine(private val dao: PaperTradingDao) {

    fun observeOpenPositions(): Flow<List<PaperPosition>> = dao.observeOpenPositions().map { list ->
        list.map {
            PaperPosition(
                id = it.id,
                symbol = it.symbol,
                side = it.side,
                quantity = it.quantity,
                entryPrice = it.entryPrice,
                stopLoss = it.stopLoss,
                targetPrice = it.targetPrice,
                openedAt = it.openedAt
            )
        }
    }

    fun observeTradeHistory(): Flow<List<PaperTrade>> = dao.observeTradeHistory().map { list ->
        list.map {
            PaperTrade(
                id = it.id,
                symbol = it.symbol,
                side = it.side,
                quantity = it.quantity,
                entryPrice = it.entryPrice,
                exitPrice = it.exitPrice,
                brokerageAndCharges = it.brokerageAndCharges,
                netPnl = it.netPnl,
                closedAt = it.closedAt
            )
        }
    }

    suspend fun getTodayRealizedLoss(): Double {
        val istZone = ZoneId.of("Asia/Kolkata")
        val dayStartMs = LocalDate.now(istZone).atStartOfDay(istZone).toInstant().toEpochMilli()
        return dao.getTodayRealizedLoss(dayStartMs)
    }

    suspend fun openPaperOrder(
        symbol: String,
        side: String,
        quantity: Int,
        entryPrice: Double,
        stopLoss: Double,
        targetPrice: Double,
        riskConfig: RiskConfig
    ): Result<Long> {
        if (quantity <= 0 || entryPrice <= 0.0 || stopLoss <= 0.0 || targetPrice <= 0.0) {
            return Result.failure(IllegalArgumentException("Order rejected: Quantity, Entry, Stop Loss, and Target must be positive."))
        }

        val normalizedSide = side.uppercase()
        if (normalizedSide == "BUY" && (stopLoss >= entryPrice || targetPrice <= entryPrice)) {
            return Result.failure(IllegalArgumentException("Order rejected: For BUY, Stop Loss must be below Entry and Target above Entry."))
        }
        if (normalizedSide == "SELL" && (stopLoss <= entryPrice || targetPrice >= entryPrice)) {
            return Result.failure(IllegalArgumentException("Order rejected: For SELL, Stop Loss must be above Entry and Target below Entry."))
        }

        val riskPerShare = abs(entryPrice - stopLoss)
        val rewardPerShare = abs(targetPrice - entryPrice)
        if (riskPerShare <= 0.0 || (rewardPerShare / riskPerShare) < 1.0) {
            return Result.failure(IllegalArgumentException("Order rejected: Risk-Reward ratio must be at least 1:1."))
        }

        val maxTradeRisk = riskConfig.capital * (riskConfig.riskPerTradePercent / 100.0)
        val orderRisk = riskPerShare * quantity
        if (orderRisk > maxTradeRisk * 1.05) {
            return Result.failure(
                IllegalStateException(
                    "Order rejected: Position risk ₹${"%.2f".format(orderRisk)} exceeds per-trade risk limit ₹${"%.2f".format(maxTradeRisk)}."
                )
            )
        }

        val todayLoss = getTodayRealizedLoss()
        val dailyLossLimit = riskConfig.capital * (riskConfig.dailyLossLimitPercent / 100.0)
        if (todayLoss >= dailyLossLimit) {
            return Result.failure(
                IllegalStateException(
                    "Order rejected: Today's realized loss ₹${"%.2f".format(todayLoss)} reached Daily Loss Limit ₹${"%.2f".format(dailyLossLimit)}."
                )
            )
        }

        val openPositions = dao.getOpenPositionsOnce()
        if (openPositions.size >= riskConfig.maxOpenPositions) {
            return Result.failure(IllegalStateException("Order rejected: Max open positions (${riskConfig.maxOpenPositions}) reached."))
        }

        val id = dao.insertPosition(
            PaperPositionEntity(
                symbol = symbol,
                side = normalizedSide,
                quantity = quantity,
                entryPrice = entryPrice,
                stopLoss = stopLoss,
                targetPrice = targetPrice,
                openedAt = System.currentTimeMillis()
            )
        )
        return Result.success(id)
    }

    suspend fun closePosition(
        position: PaperPosition,
        exitPrice: Double,
        riskConfig: RiskConfig
    ): PaperTrade {
        val slippageFactor = riskConfig.slippagePercent / 100.0
        val effectiveExit = if (position.side == "BUY") {
            exitPrice * (1.0 - slippageFactor)
        } else {
            exitPrice * (1.0 + slippageFactor)
        }
        val grossPnl = if (position.side == "BUY") {
            (effectiveExit - position.entryPrice) * position.quantity
        } else {
            (position.entryPrice - effectiveExit) * position.quantity
        }
        val turnover = (position.entryPrice + effectiveExit) * position.quantity
        val sttAndTaxes = turnover * 0.0005
        val totalCharges = (riskConfig.brokerageFlat * 2.0) + sttAndTaxes
        val netPnl = grossPnl - totalCharges

        dao.deletePosition(position.id)
        val closedAt = System.currentTimeMillis()
        val id = dao.insertTrade(
            PaperTradeEntity(
                symbol = position.symbol,
                side = position.side,
                quantity = position.quantity,
                entryPrice = position.entryPrice,
                exitPrice = effectiveExit,
                brokerageAndCharges = totalCharges,
                netPnl = netPnl,
                closedAt = closedAt
            )
        )
        return PaperTrade(
            id = id,
            symbol = position.symbol,
            side = position.side,
            quantity = position.quantity,
            entryPrice = position.entryPrice,
            exitPrice = effectiveExit,
            brokerageAndCharges = totalCharges,
            netPnl = netPnl,
            closedAt = closedAt
        )
    }

    suspend fun resetAccount() {
        dao.clearOpenPositions()
        dao.clearTradeHistory()
    }

    companion object {
        fun computePortfolioStats(initialCapital: Double, trades: List<PaperTrade>): PaperPortfolioStats {
            var equity = initialCapital
            var peak = initialCapital
            var maxDd = 0.0
            var wins = 0

            for (t in trades.sortedBy { it.closedAt }) {
                equity += t.netPnl
                if (t.netPnl > 0) wins++
                if (equity > peak) peak = equity
                if (peak > 0) {
                    val dd = ((peak - equity) / peak) * 100.0
                    maxDd = max(maxDd, dd)
                }
            }

            val total = trades.size
            val winRate = if (total > 0) (wins.toDouble() / total) * 100.0 else 0.0
            return PaperPortfolioStats(
                virtualCapital = equity,
                realizedPnl = equity - initialCapital,
                totalTrades = total,
                winRatePercent = winRate,
                maxDrawdownPercent = maxDd
            )
        }
    }
}
