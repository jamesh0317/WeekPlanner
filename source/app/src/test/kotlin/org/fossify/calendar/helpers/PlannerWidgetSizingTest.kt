package org.fossify.calendar.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerWidgetSizingTest {
    @Test fun normalWidgetUsesInformationPanelSizedAppointmentText() {
        assertEquals(12f, plannerWidgetEventFont(15f, 320), 0.001f)
        assertEquals(11.5f, plannerWidgetEventFont(15f, 240), 0.001f)
        assertEquals(11f, plannerWidgetEventFont(15f, 180), 0.001f)
    }

    @Test fun resizingAndSmallerPreferencesNeverEnlargeAppointments() {
        for (heading in 10..15) {
            var previous = 0f
            for (width in 160..400) {
                val current = plannerWidgetEventFont(heading.toFloat(), width)
                assertTrue(current in 9f..12f)
                assertTrue(current < heading)
                assertTrue(current >= previous)
                previous = current
            }
        }
    }

    @Test fun capacityCountsOnlyCompleteRows() {
        assertEquals(4, plannerWidgetEventCapacity(110, 10, 24, 19))
        assertEquals(3, plannerWidgetEventCapacity(109, 10, 24, 19))
        assertEquals(1, plannerWidgetEventCapacity(59, 10, 24, 19))
        assertEquals(0, plannerWidgetEventCapacity(50, 10, 24, 19))
    }

    @Test fun capacityRespectsLargeTextAndUpperBound() {
        assertEquals(2, plannerWidgetEventCapacity(110, 10, 30, 30))
        assertEquals(8, plannerWidgetEventCapacity(500, 10, 24, 19))
        assertEquals(0, plannerWidgetEventCapacity(24, 10, 24, 19))
    }
}
