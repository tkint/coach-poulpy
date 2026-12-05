package ch.coachpoulpy.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class ChartScaleTest {
    @Test
    fun theTopIsOneTwoOrFiveTimesAPowerOfTen() {
        assertEquals(1.0, ChartScale.niceTop(0.0))
        assertEquals(0.5, ChartScale.niceTop(0.4))
        assertEquals(1.0, ChartScale.niceTop(1.0))
        assertEquals(2.0, ChartScale.niceTop(1.2))
        assertEquals(5.0, ChartScale.niceTop(3.2))
        assertEquals(10.0, ChartScale.niceTop(5.2))
        assertEquals(200.0, ChartScale.niceTop(131.0))
    }

    @Test
    fun aTimeTopIsASecondsOrMinutesStepAndThenHours() {
        assertEquals(10L, ChartScale.niceTopSeconds(0))
        assertEquals(60L, ChartScale.niceTopSeconds(53))
        assertEquals(120L, ChartScale.niceTopSeconds(61))
        assertEquals(3600L, ChartScale.niceTopSeconds(3600))
        assertEquals(7200L, ChartScale.niceTopSeconds(3601))
        assertEquals(18_000L, ChartScale.niceTopSeconds(4 * 3600))
    }
}
