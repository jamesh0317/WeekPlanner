package org.fossify.calendar.helpers

import org.joda.time.DateTime

/** The planner always uses seven calendar days, independently of the hourly view's day count. */
internal fun plannerWeekStart(date: DateTime, firstDayOfWeek: Int): DateTime =
    date.withTimeAtStartOfDay().minusDays(Math.floorMod(date.dayOfWeek - firstDayOfWeek, 7))

/** Timed events use exclusive ends; all-day event end dates in Fossify are inclusive. */
internal fun plannerEventTouchesDay(
    start: Long,
    end: Long,
    allDay: Boolean,
    dayStart: Long,
    nextDayStart: Long
): Boolean {
    if (start >= nextDayStart) return false
    return when {
        allDay -> end.coerceAtLeast(start) >= dayStart
        end <= start -> start >= dayStart
        else -> end > dayStart
    }
}
