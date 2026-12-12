package com.kanika.ai.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val conversationId: Long,
    val role: String,
    val content: String,
    val timestamp: Long,
    val providerUsed: String,
    val isError: Boolean
)

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val nseSymbol: String,
    val displayName: String,
    val bseCode: String,
    val exchange: String,
    val addedAt: Long
)

@Entity(tableName = "paper_positions")
data class PaperPositionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val symbol: String,
    val side: String,
    val quantity: Int,
    val entryPrice: Double,
    val stopLoss: Double,
    val targetPrice: Double,
    val openedAt: Long
)

@Entity(tableName = "paper_trades")
data class PaperTradeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val symbol: String,
    val side: String,
    val quantity: Int,
    val entryPrice: Double,
    val exitPrice: Double,
    val brokerageAndCharges: Double,
    val netPnl: Double,
    val closedAt: Long
)

@Entity(tableName = "trade_journal")
data class TradeJournalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val symbol: String,
    val setupNotes: String,
    val bias: String,
    val riskPercent: Double,
    val plannedEntry: Double,
    val stopLoss: Double,
    val target: Double,
    val createdAt: Long
)

@Entity(tableName = "price_alerts")
data class PriceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val symbol: String,
    val condition: String,
    val threshold: Double,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_audit_logs")
data class AiAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val provider: String,
    val model: String,
    val snapshotId: String,
    val symbol: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val estimatedCostUsd: Double,
    val status: String,
    val errorMessage: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "financial_audit_logs")
data class FinancialAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val provider: String,
    val requestedAction: String,
    val estimatedCostUsd: Double?,
    val approvalStatus: String,
    val actualUsageNote: String,
    val connectionStatus: String,
    val timestamp: Long = System.currentTimeMillis()
)
