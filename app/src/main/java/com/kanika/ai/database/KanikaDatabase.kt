package com.kanika.ai.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        WatchlistEntity::class,
        PaperPositionEntity::class,
        PaperTradeEntity::class,
        TradeJournalEntity::class,
        PriceAlertEntity::class,
        AiAuditLogEntity::class,
        FinancialAuditEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class KanikaDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun paperTradingDao(): PaperTradingDao
    abstract fun tradeJournalDao(): TradeJournalDao
    abstract fun alertDao(): AlertDao
    abstract fun aiAuditDao(): AiAuditDao
    abstract fun financialAuditDao(): FinancialAuditDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `price_alerts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `condition` TEXT NOT NULL,
                        `threshold` REAL NOT NULL,
                        `isActive` INTEGER NOT NULL DEFAULT 1,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_audit_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `model` TEXT NOT NULL,
                        `snapshotId` TEXT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `promptTokens` INTEGER NOT NULL,
                        `completionTokens` INTEGER NOT NULL,
                        `estimatedCostUsd` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }


        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `financial_audit_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `requestedAction` TEXT NOT NULL,
                        `estimatedCostUsd` REAL,
                        `approvalStatus` TEXT NOT NULL,
                        `actualUsageNote` TEXT NOT NULL,
                        `connectionStatus` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: KanikaDatabase? = null

        fun getInstance(context: Context): KanikaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KanikaDatabase::class.java,
                    "kanika_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
