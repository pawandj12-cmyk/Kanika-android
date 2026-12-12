package com.kanika.ai.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Insert
    suspend fun insertConversation(conversation: ConversationEntity): Long

    @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateConversation(id: Long, title: String, updatedAt: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: Long)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity>

    @Insert
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun clearConversationMessages(conversationId: Long)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: Long)
}

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY addedAt ASC")
    fun observeWatchlist(): Flow<List<WatchlistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchlist(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE nseSymbol = :nseSymbol")
    suspend fun removeWatchlist(nseSymbol: String)
}

@Dao
interface PaperTradingDao {
    @Query("SELECT * FROM paper_positions ORDER BY openedAt DESC")
    fun observeOpenPositions(): Flow<List<PaperPositionEntity>>

    @Query("SELECT * FROM paper_positions")
    suspend fun getOpenPositionsOnce(): List<PaperPositionEntity>

    @Insert
    suspend fun insertPosition(position: PaperPositionEntity): Long

    @Query("DELETE FROM paper_positions WHERE id = :id")
    suspend fun deletePosition(id: Long)

    @Query("SELECT * FROM paper_trades ORDER BY closedAt DESC")
    fun observeTradeHistory(): Flow<List<PaperTradeEntity>>

    @Query("SELECT * FROM paper_trades ORDER BY closedAt ASC")
    suspend fun getTradeHistoryOnce(): List<PaperTradeEntity>

    @Query("SELECT COALESCE(SUM(CASE WHEN netPnl < 0 THEN -netPnl ELSE 0 END), 0.0) FROM paper_trades WHERE closedAt >= :dayStartMs")
    suspend fun getTodayRealizedLoss(dayStartMs: Long): Double

    @Insert
    suspend fun insertTrade(trade: PaperTradeEntity): Long

    @Query("DELETE FROM paper_trades")
    suspend fun clearTradeHistory()

    @Query("DELETE FROM paper_positions")
    suspend fun clearOpenPositions()
}

@Dao
interface TradeJournalDao {
    @Query("SELECT * FROM trade_journal ORDER BY createdAt DESC")
    fun observeJournal(): Flow<List<TradeJournalEntity>>

    @Insert
    suspend fun insertEntry(entry: TradeJournalEntity): Long

    @Query("DELETE FROM trade_journal WHERE id = :id")
    suspend fun deleteEntry(id: Long)
}

@Dao
interface AlertDao {
    @Query("SELECT * FROM price_alerts ORDER BY createdAt DESC")
    fun observeAlerts(): Flow<List<PriceAlertEntity>>

    @Query("SELECT * FROM price_alerts WHERE isActive = 1")
    suspend fun getActiveAlertsOnce(): List<PriceAlertEntity>

    @Insert
    suspend fun insertAlert(alert: PriceAlertEntity): Long

    @Query("UPDATE price_alerts SET isActive = 0 WHERE id = :id")
    suspend fun deactivateAlert(id: Long)

    @Query("DELETE FROM price_alerts WHERE id = :id")
    suspend fun deleteAlert(id: Long)
}

@Dao
interface AiAuditDao {
    @Query("SELECT * FROM ai_audit_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeRecentLogs(): Flow<List<AiAuditLogEntity>>

    @Query("SELECT COALESCE(SUM(estimatedCostUsd), 0.0) FROM ai_audit_logs WHERE timestamp >= :sinceMs")
    suspend fun getTotalCostSince(sinceMs: Long): Double

    @Insert
    suspend fun insertLog(log: AiAuditLogEntity): Long

    @Query("DELETE FROM ai_audit_logs")
    suspend fun clearLogs()
}

@Dao
interface FinancialAuditDao {
    @Query("SELECT * FROM financial_audit_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeFinancialLogs(): Flow<List<FinancialAuditEntity>>

    @Insert
    suspend fun insertFinancialLog(entry: FinancialAuditEntity): Long

    @Query("DELETE FROM financial_audit_logs")
    suspend fun clearFinancialLogs()
}
