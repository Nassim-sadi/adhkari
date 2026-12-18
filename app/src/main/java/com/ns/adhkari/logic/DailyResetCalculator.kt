package com.ns.adhkari.logic

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Computes logical Adhkar dates using a 03:00 AM local rollover cutoff so
 * late-night Evening Adhkar readers do not lose progress at midnight.
 */
object DailyResetCalculator {

    const val RESET_HOUR_OF_DAY = 3
    private const val MILLIS_PER_DAY = 86_400_000.0

    private data class LogicalDateWindow(
        val zoneId: String,
        val startMillis: Long,
        val endMillis: Long,
        val logicalDate: String
    )

    @Volatile
    private var cachedWindow: LogicalDateWindow? = null

    fun logicalDateFor(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val zoneId = timeZone.id
        val cached = cachedWindow
        if (
            cached != null &&
            cached.zoneId == zoneId &&
            nowMillis >= cached.startMillis &&
            nowMillis < cached.endMillis
        ) {
            return cached.logicalDate
        }
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            timeInMillis = nowMillis
            add(Calendar.HOUR_OF_DAY, -RESET_HOUR_OF_DAY)
        }
        val formatted = formatYmd(cal)
        val nextCutoff = nextCutoffMillis(nowMillis, timeZone)
        val prevCutoff = Calendar.getInstance(timeZone, Locale.US).apply {
            timeInMillis = nextCutoff
            add(Calendar.DAY_OF_YEAR, -1)
        }.timeInMillis
        cachedWindow = LogicalDateWindow(
            zoneId = zoneId,
            startMillis = prevCutoff,
            endMillis = nextCutoff,
            logicalDate = formatted
        )
        return formatted
    }

    fun previousLogicalDate(
        logicalDate: String,
        daysBack: Int = 1,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = parseNoonCalendar(logicalDate, timeZone)
        cal.add(Calendar.DAY_OF_YEAR, -daysBack)
        return formatYmd(cal)
    }

    /**
     * Returns calendar day difference (laterDate - earlierDate).
     * Uses local noon + rounding to prevent DST 23h/25h off-by-one anomalies.
     */
    fun daysBetween(
        earlierLogicalDate: String,
        laterLogicalDate: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val start = parseNoonCalendar(earlierLogicalDate, timeZone)
        val end = parseNoonCalendar(laterLogicalDate, timeZone)
        val diffMillis = end.timeInMillis - start.timeInMillis
        return (diffMillis / MILLIS_PER_DAY).roundToInt()
    }

    fun nextCutoffMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            timeInMillis = nowMillis
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, RESET_HOUR_OF_DAY)
            if (timeInMillis <= nowMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    private fun parseNoonCalendar(ymd: String, timeZone: TimeZone): Calendar {
        val parts = ymd.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val day = parts.getOrNull(2)?.toIntOrNull() ?: 1
        return Calendar.getInstance(timeZone, Locale.US).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun formatYmd(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }
}
