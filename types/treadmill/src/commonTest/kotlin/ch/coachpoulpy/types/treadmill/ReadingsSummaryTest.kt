package ch.coachpoulpy.types.treadmill

import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.Reading
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class ReadingsSummaryTest {
    private val t0 = Instant.fromEpochSeconds(1_700_000_000)
    private val walk = OccurrenceId("walk")
    private val run = OccurrenceId("run")

    private fun reading(seconds: Int, meters: Double?, kmh: Double?, bpm: Int?, set: OccurrenceId?) =
        Reading(t0 + seconds.seconds, seconds.seconds, DeviceMetrics(speedKmh = kmh, distanceMeters = meters, heartRateBpm = bpm), set)

    private val readings = listOf(
        reading(0, 500.0, 5.0, 100, walk),
        reading(60, 580.0, 5.0, 110, walk),
        reading(120, 700.0, 9.0, 150, run),
        reading(180, 850.0, 9.0, 160, run),
    )

    @Test
    fun theTotalsRunFromTheFirstReadingToTheLast() {
        val summary = ReadingsSummary.of(readings)

        assertEquals(350.0, summary.distanceMeters)
        assertEquals(7.0, summary.averageSpeedKmh)
        assertEquals(130, summary.averageHeartRateBpm)
        assertEquals(160, summary.maxHeartRateBpm)
    }

    @Test
    fun aSetsDistanceRunsFromTheLastReadingBeforeIt() {
        val first = ReadingsSummary.during(readings, walk)
        val second = ReadingsSummary.during(readings, run)

        assertEquals(80.0, first.distanceMeters)
        assertEquals(105, first.averageHeartRateBpm)
        // The run starts from the walk's last reading, so the sets add up to the total.
        assertEquals(270.0, second.distanceMeters)
        assertEquals(9.0, second.averageSpeedKmh)
        assertEquals(155, second.averageHeartRateBpm)
    }

    @Test
    fun withoutReadingsTheresNothingToSay() {
        val none = ReadingsSummary.of(emptyList())
        assertNull(none.distanceMeters)
        assertNull(none.estimatedSteps)
        assertNull(ReadingsSummary.during(readings, OccurrenceId("other")).distanceMeters)
    }
}
