package com.kanika.ai.market

import com.kanika.ai.domain.model.Candle
import com.kanika.ai.domain.model.Timeframe
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object CandleAggregator {

    private val istZone: ZoneId = ZoneId.of("Asia/Kolkata")

    /**
     * Parses Upstox / exchange ISO-8601 timestamps (e.g. "2026-12-11T09:15:00+05:30")
     * or epoch millisecond/second strings into UTC epoch milliseconds.
     */
    fun parseExchangeTimestampMs(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { num ->
            return if (num < 10_000_000_000L) num * 1000L else num
        }
        return runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(trimmed).toEpochMilli() }
            .recoverCatching { LocalDateTime.parse(trimmed).atZone(istZone).toInstant().toEpochMilli() }
            .getOrNull()
    }

    /**
     * Aggregates lower-timeframe candles into [targetTimeframe] aligned to IST 09:15 session start
     * for intraday timeframes, IST calendar day for D1, and Monday IST for W1.
     * Marks the trailing candle as incomplete if its bucket has not elapsed yet at [nowMs].
     */
    fun aggregate(
        candles: List<Candle>,
        targetTimeframe: Timeframe,
        nowMs: Long = System.currentTimeMillis()
    ): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val sorted = candles.distinctBy { it.timestamp }.sortedBy { it.timestamp }
        val bucketSizeMs = targetTimeframe.minutes * 60_000L
        if (targetTimeframe == Timeframe.M1) {
            return sorted.mapIndexed { idx, c ->
                val incomplete = (idx == sorted.lastIndex) && (nowMs < c.timestamp + bucketSizeMs)
                c.copy(isComplete = !incomplete)
            }
        }

        val grouped = LinkedHashMap<Long, MutableList<Candle>>()

        for (candle in sorted) {
            val zdt = Instant.ofEpochMilli(candle.timestamp).atZone(istZone)
            val bucketTs = when (targetTimeframe) {
                Timeframe.D1 -> zdt.toLocalDate().atStartOfDay(istZone).toInstant().toEpochMilli()
                Timeframe.W1 -> zdt.toLocalDate()
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .atStartOfDay(istZone)
                    .toInstant()
                    .toEpochMilli()
                else -> {
                    val sessionOpen = zdt.toLocalDate().atTime(9, 15).atZone(istZone).toInstant().toEpochMilli()
                    val diff = candle.timestamp - sessionOpen
                    if (diff >= 0L) {
                        sessionOpen + (diff / bucketSizeMs) * bucketSizeMs
                    } else {
                        (candle.timestamp / bucketSizeMs) * bucketSizeMs
                    }
                }
            }
            grouped.getOrPut(bucketTs) { mutableListOf() }.add(candle)
        }

        val entries = grouped.entries.sortedBy { it.key }
        return entries.mapIndexed { idx, (bucketTs, group) ->
            val isLast = idx == entries.lastIndex
            val incomplete = isLast && (nowMs < bucketTs + bucketSizeMs)
            Candle(
                timestamp = bucketTs,
                open = group.first().open,
                high = group.maxOf { it.high },
                low = group.minOf { it.low },
                close = group.last().close,
                volume = group.sumOf { it.volume },
                isComplete = !incomplete
            )
        }
    }
}
