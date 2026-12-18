package org.fossify.calendar.helpers

import org.joda.time.DateTime
import org.joda.time.DateTimeConstants
import org.joda.time.DateTimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerDatesTest {
    @Test fun sundayAndMondayWeekStarts() {
        val date = DateTime(2026, 12, 17, 15, 30, DateTimeZone.UTC)
        assertEquals(DateTime(2026, 12, 13, 0, 0, DateTimeZone.UTC), plannerWeekStart(date, DateTimeConstants.SUNDAY))
        assertEquals(DateTime(2026, 12, 14, 0, 0, DateTimeZone.UTC), plannerWeekStart(date, DateTimeConstants.MONDAY))
    }

    @Test fun daylightSavingTransitionUsesCalendarDays() {
        val zone = DateTimeZone.forID("America/New_York")
        val week = plannerWeekStart(DateTime(2026, 3, 11, 10, 0, zone), DateTimeConstants.SUNDAY)
        assertEquals(23L * 60 * 60 * 1000, week.plusDays(1).millis - week.millis)
        assertEquals(15, week.plusWeeks(1).dayOfMonth)
    }

    @Test fun timedEndAtMidnightIsNotShownOnFollowingDay() {
        assertTrue(plannerEventTouchesDay(23, 24, false, 0, 24))
        assertFalse(plannerEventTouchesDay(23, 24, false, 24, 48))
        assertTrue(plannerEventTouchesDay(23, 25, false, 24, 48))
    }

    @Test fun allDayAndInstantEventsUseCorrectDay() {
        assertTrue(plannerEventTouchesDay(24, 24, true, 24, 48))
        assertTrue(plannerEventTouchesDay(24, 24, false, 24, 48))
        assertFalse(plannerEventTouchesDay(24, 24, false, 0, 24))
        assertTrue(plannerEventTouchesDay(0, 24, true, 24, 48))
        assertFalse(plannerEventTouchesDay(0, 24, true, 48, 72))
    }
}
