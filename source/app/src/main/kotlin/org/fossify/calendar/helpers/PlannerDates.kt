package org.fossify.calendar.helpers

import org.joda.time.DateTime

// Physical corners in the four-row, two-column planner grid (row-major).
internal const val PLANNER_PANEL_TOP_LEFT = 0
internal const val PLANNER_PANEL_TOP_RIGHT = 1
internal const val PLANNER_PANEL_BOTTOM_LEFT = 6
internal const val PLANNER_PANEL_BOTTOM_RIGHT = 7

internal fun normalizePlannerPanelPosition(position: Int): Int = when (position) {
    PLANNER_PANEL_TOP_LEFT, PLANNER_PANEL_TOP_RIGHT, PLANNER_PANEL_BOTTOM_LEFT, PLANNER_PANEL_BOTTOM_RIGHT -> position
    else -> PLANNER_PANEL_TOP_RIGHT
}

/** Null denotes the information panel; the other seven slots retain chronological order. */
internal fun plannerDayIndex(slot: Int, position: Int): Int? {
    val panel = normalizePlannerPanelPosition(position)
    return when {
        slot == panel -> null
        slot < panel -> slot
        else -> slot - 1
    }
}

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
