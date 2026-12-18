package org.fossify.calendar.helpers

import org.fossify.calendar.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerWeatherTest {
    @Test fun temperaturesAreConvertedWithoutRefetching() {
        val freezing = PlannerWeather.Snapshot(1, 0.0, 0, 100)
        assertEquals(0, freezing.temperature(false))
        assertEquals(32, freezing.temperature(true))
        val cold = PlannerWeather.Snapshot(1, -40.0, 71, 100)
        assertEquals(-40, cold.temperature(true))
        val warm = PlannerWeather.Snapshot(1, 20.0, 1, 100)
        assertEquals(68, warm.temperature(true))
    }

    @Test fun cacheExpiresAtOneHourAndRejectsFutureTimestamps() {
        val time = 10_000L
        val snapshot = PlannerWeather.Snapshot(1, 20.0, 0, time)
        assertFalse(snapshot.isFresh(time - 1))
        assertTrue(snapshot.isFresh(time))
        assertTrue(snapshot.isFresh(time + PlannerWeather.HOUR_MS - 1))
        assertFalse(snapshot.isFresh(time + PlannerWeather.HOUR_MS))
    }

    @Test fun invalidCoordinatesAreRejected() {
        assertTrue(PlannerWeather.Place(1, "Oakland, Maryland", 39.4, -79.4).valid())
        assertFalse(PlannerWeather.Place(1, "Invalid", Double.NaN, 0.0).valid())
        assertFalse(PlannerWeather.Place(1, "Invalid", 91.0, 0.0).valid())
        assertFalse(PlannerWeather.Place(1, "", 0.0, 0.0).valid())
    }

    @Test fun conditionCodesUseExplicitDescriptions() {
        assertEquals(R.string.planner_weather_clear, PlannerWeather.conditionResource(0))
        assertEquals(R.string.planner_weather_snow, PlannerWeather.conditionResource(75))
        assertEquals(R.string.planner_weather_freezing_rain, PlannerWeather.conditionResource(67))
        assertEquals(R.string.planner_weather_thunderstorm, PlannerWeather.conditionResource(99))
        assertEquals(R.string.planner_weather_unknown, PlannerWeather.conditionResource(-1))
    }
}
