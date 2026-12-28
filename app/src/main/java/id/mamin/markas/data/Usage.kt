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
        val day = resetDay(reset, checkedAt, zone) ?: return false
        // The reset hour is unknown, so keep the number through the reset day.
        day.add(Calendar.DAY_OF_MONTH, 1)
        return now >= day.timeInMillis
    }

    /** When to announce a reset: 3 pm on that day, as the hour is unknown. */
    fun reminderAt(
        reset: String,
        checkedAt: Long,
        zone: TimeZone = TimeZone.getDefault()
    ): Long? = resetDay(reset, checkedAt, zone)
        ?.apply { set(Calendar.HOUR_OF_DAY, 15) }
        ?.timeInMillis

    /** Midnight starting the announced reset day, for a reading at [checkedAt]. */
    private fun resetDay(reset: String, checkedAt: Long, zone: TimeZone): Calendar? {
        val match = MONTH_DAY.find(reset) ?: return null
        val month = MONTHS.indexOf(match.groupValues[1].lowercase())
        if (month < 0) return null
        val day = Calendar.getInstance(zone).apply {
            timeInMillis = checkedAt
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, match.groupValues[2].toInt())
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // "Jan 2" read on Dec 30 means next year.
        if (day.timeInMillis < checkedAt - 2 * DAY_MS) day.add(Calendar.YEAR, 1)
        return day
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
}
