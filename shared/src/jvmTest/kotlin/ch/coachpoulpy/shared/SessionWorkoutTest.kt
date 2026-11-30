package ch.coachpoulpy.shared

import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.data.local.DriverFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** "Create a workout" from a recorded session (#224): what was actually done becomes a workout to check in the builder. */
class SessionWorkoutTest {
    private val graph = AppGraph(DriverFactory()).withSampleCatalog()
    private val start = Instant.parse("2026-10-24T18:05:00Z")

    private fun record(id: String, source: SessionSource, vararg events: SessionEvent) {
        graph.store.startSession(SessionRecord(SessionId(id), source, start), title = "Walk")
        events.forEach { graph.store.appendEvent(id, it) }
        graph.store.finishSession(id, events.maxOf { it.at })
    }

    private fun sample(at: Instant, speed: Double, meters: Double) = SessionEvent.Sample(at, DeviceMetrics(speedKmh = speed, distanceMeters = meters))

    private fun steps(id: String) = assertNotNull(graph.workoutFromSession(id, "en")).current.rows

    @Test
    fun aTreadmillRecordingGivesBlocksOfItsActualDistanceAndSpeedWithThePauseBetweenAsRest() {
        record(
            "two-runs", SessionSource.DEVICE_ONLY,
            SessionEvent.Started(start),
            sample(start + 1.seconds, 6.0, 0.0),
            sample(start + 10.minutes, 6.0, 1000.0),
            SessionEvent.Paused(start + 10.minutes),
            SessionEvent.PhaseCompleted(start + 10.minutes, 0),
            SessionEvent.Resumed(start + 11.minutes),
            sample(start + 12.minutes, 9.0, 1000.0),
            sample(start + 20.minutes, 9.0, 2200.0),
            SessionEvent.PhaseCompleted(start + 20.minutes, 1),
            SessionEvent.Finished(start + 20.minutes),
        )

        val steps = steps("two-runs")

        assertEquals(3, steps.size)
        assertTrue(steps[1].isRest)
        assertEquals(60, steps[1].restSeconds)
        assertEquals(AmountUnit.METERS, steps[0].amountUnit)
        assertEquals(1000, steps[0].amount)
        assertEquals(1200, steps[2].amount)
    }

    @Test
    fun withoutAMachineTheBlockIsTheTimeItTook() {
        record(
            "no-machine", SessionSource.DEVICE_ONLY,
            SessionEvent.Started(start),
            SessionEvent.PhaseCompleted(start + 25.minutes, 0),
            SessionEvent.Finished(start + 25.minutes),
        )

        val row = steps("no-machine").single()
        assertEquals(AmountUnit.SECONDS, row.amountUnit)
        assertEquals(25 * 60, row.amount)
    }

    @Test
    fun aSkippedStepAndTheLastRestAreLeftOut() {
        record(
            "skipped", SessionSource.DEVICE_ONLY,
            SessionEvent.Started(start),
            SessionEvent.PhaseSkipped(start + 1.minutes, 0),
            SessionEvent.Paused(start + 10.minutes),
            SessionEvent.PhaseCompleted(start + 10.minutes, 1),
            SessionEvent.Resumed(start + 12.minutes),
            SessionEvent.Finished(start + 12.minutes),
        )

        assertEquals(1, steps("skipped").size)
    }

    @Test
    fun aPauseOfAFewSecondsIsNotARest() {
        record(
            "short", SessionSource.DEVICE_ONLY,
            SessionEvent.Started(start),
            SessionEvent.Paused(start + 5.minutes),
            SessionEvent.PhaseCompleted(start + 5.minutes, 0),
            SessionEvent.Resumed(start + 5.minutes + 2.seconds),
            SessionEvent.PhaseCompleted(start + 10.minutes, 1),
            SessionEvent.Finished(start + 10.minutes),
        )

        assertEquals(2, steps("short").size)
    }

    @Test
    fun theWorkoutHasNoNameSoTheBuilderNamesIt() {
        record("named", SessionSource.DEVICE_ONLY, SessionEvent.Started(start), SessionEvent.PhaseCompleted(start + 5.minutes, 0), SessionEvent.Finished(start + 5.minutes))

        assertEquals("", assertNotNull(graph.workoutFromSession("named", "en")).current.name)
    }

    @Test
    fun aGuidedSessionOffersNothing() {
        record("guided", SessionSource.GUIDED, SessionEvent.Started(start), SessionEvent.PhaseCompleted(start + 5.minutes, 0), SessionEvent.Finished(start + 5.minutes))

        assertNull(graph.workoutFromSession("guided", "en"))
        assertFalse(assertNotNull(graph.sessionRecap("guided", "en")).canCreateWorkout)
    }

    @Test
    fun theRecapOffersItForAFreeRecordingThatEndedAStep() {
        record("offer", SessionSource.DEVICE_ONLY, SessionEvent.Started(start), SessionEvent.PhaseCompleted(start + 5.minutes, 0), SessionEvent.Finished(start + 5.minutes))
        record("none", SessionSource.DEVICE_ONLY, SessionEvent.Started(start), SessionEvent.Finished(start + 5.minutes))

        assertTrue(assertNotNull(graph.sessionRecap("offer", "en")).canCreateWorkout)
        assertFalse(assertNotNull(graph.sessionRecap("none", "en")).canCreateWorkout)
        assertNull(graph.workoutFromSession("none", "en"))
    }

    @Test
    fun aSessionThatIsGoneGivesNothing() {
        assertNull(graph.workoutFromSession("nothing", "en"))
    }
}
