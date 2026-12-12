package com.kanika.ai.market

import com.kanika.ai.domain.model.MarketStatus
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class MarketSessionInfo(
    val status: MarketStatus,
    val isTradingOpen: Boolean,
    val isHoliday: Boolean,
    val reason: String
)

object MarketSessionValidator {

    private val istZone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val marketOpen = LocalTime.of(9, 15)
    private val marketClose = LocalTime.of(15, 30)

    // Fixed national & known NSE/BSE holidays (month-day) + 2025/2026 major exchange holidays
    private val fixedMonthDayHolidays = setOf(
        "01-26", // Republic Day
        "05-01", // Maharashtra Day (BSE/NSE closed)
        "08-15", // Independence Day
        "10-02", // Mahatma Gandhi Jayanti
        "12-25"  // Christmas
    )

    private val explicitHolidayDates = setOf(
        "2025-02-26", "2025-03-14", "2025-03-31", "2025-04-10", "2025-04-14",
        "2025-04-18", "2025-10-21", "2025-10-22", "2025-11-05",
        "2026-03-03", "2026-03-26", "2026-03-31", "2026-04-03", "2026-04-14",
        "2026-05-28", "2026-06-26", "2026-09-14", "2026-10-20", "2026-11-08", "2026-11-24"
    )

    fun evaluateSession(
        isDemo: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): MarketSessionInfo {
        if (isDemo) {
            return MarketSessionInfo(
                status = MarketStatus.DEMO,
                isTradingOpen = false,
                isHoliday = false,
                reason = "Demo Mode (Simulated Indian Market)"
            )
        }

        val zdt = Instant.ofEpochMilli(nowMs).atZone(istZone)
        val date: LocalDate = zdt.toLocalDate()
        val time: LocalTime = zdt.toLocalTime()
        val day = date.dayOfWeek

        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return MarketSessionInfo(
                status = MarketStatus.CLOSED,
                isTradingOpen = false,
                isHoliday = false,
                reason = "Weekend (${day.name}) — NSE/BSE closed"
            )
        }

        val mmdd = "%02d-%02d".format(date.monthValue, date.dayOfMonth)
        val isoDate = date.toString()
        if (mmdd in fixedMonthDayHolidays || isoDate in explicitHolidayDates) {
            return MarketSessionInfo(
                status = MarketStatus.CLOSED,
                isTradingOpen = false,
                isHoliday = true,
                reason = "Exchange Trading Holiday ($isoDate)"
            )
        }

        return if (!time.isBefore(marketOpen) && !time.isAfter(marketClose)) {
            MarketSessionInfo(
                status = MarketStatus.OPEN,
                isTradingOpen = true,
                isHoliday = false,
                reason = "NSE/BSE Regular Session Open (09:15–15:30 IST)"
            )
        } else {
            MarketSessionInfo(
                status = MarketStatus.CLOSED,
                isTradingOpen = false,
                isHoliday = false,
                reason = "Outside Market Hours (${time.hour}:${"%02d".format(time.minute)} IST)"
            )
        }
    }

    fun isTradingOpen(nowMs: Long = System.currentTimeMillis()): Boolean =
        evaluateSession(isDemo = false, nowMs = nowMs).isTradingOpen
}
