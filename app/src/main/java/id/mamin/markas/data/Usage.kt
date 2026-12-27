package com.markas.app.data

import java.util.Calendar
import java.util.TimeZone

/**
 * Muse's weekly quota as the app last saw it on muse.ai. The number only
 * updates when a slot shows Settings > General, so it can go out of date.
 */
object Usage {
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private val MONTHS = listOf(
        "jan", "feb", "mar", "apr", "may", "jun",
        "jul", "aug", "sep", "oct", "nov", "dec"
    )
    private val MONTH_DAY = Regex("([A-Za-z]{3})[A-Za-z]* (\\d{1,2})")

    /**
     * True once the recorded number can no longer be trusted: the reset day
     * muse.ai announced has passed, or it was read more than a week ago.
     */
    fun isStale(
        reset: String,
        checkedAt: Long,
        now: Long,
        zone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (checkedAt <= 0L || now - checkedAt >= 7 * DAY_MS) return true
        val match = MONTH_DAY.find(reset) ?: return false
        val month = MONTHS.indexOf(match.groupValues[1].lowercase())
        if (month < 0) return false
        val resetDay = Calendar.getInstance(zone).apply {
            timeInMillis = checkedAt
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, match.groupValues[2].toInt())
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // "Jan 2" read on Dec 30 means next year.
        if (resetDay.timeInMillis < checkedAt - 2 * DAY_MS) resetDay.add(Calendar.YEAR, 1)
        // The reset hour is unknown, so keep the number through the reset day.
        resetDay.add(Calendar.DAY_OF_MONTH, 1)
        return now >= resetDay.timeInMillis
    }

    fun hasReading(slot: Slot): Boolean = slot.usagePercent in 0..100

    fun isFresh(slot: Slot, now: Long): Boolean =
        hasReading(slot) && !isStale(slot.usageReset, slot.usageCheckedAt, now)

    /** Average percent used over accounts with a current reading, or null. */
    fun average(slots: List<Slot>, now: Long): Int? {
        val fresh = slots.filter { isFresh(it, now) }
        if (fresh.isEmpty()) return null
        return fresh.sumOf { it.usagePercent } / fresh.size
    }

    /** The account with the most quota left, among current readings. */
    fun roomiest(slots: List<Slot>, now: Long): Slot? =
        slots.filter { isFresh(it, now) }.minByOrNull { it.usagePercent }

    /** Current readings first (most quota left), then old ones, then unread. */
    fun ranked(slots: List<Slot>, now: Long): List<Slot> = slots.sortedWith(
        compareBy<Slot> {
            when {
                isFresh(it, now) -> 0
                hasReading(it) -> 1
                else -> 2
            }
        }.thenBy { if (isFresh(it, now)) it.usagePercent else 0 }
    )
}
