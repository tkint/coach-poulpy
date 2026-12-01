package ch.coachpoulpy.core.stats

import ch.coachpoulpy.core.model.SessionLogEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class SessionTotalsTest {
    private val t0 = Instant.fromEpochSeconds(1_700_000_000)

    private fun at(elapsed: Duration) = t0 + elapsed

    @Test
    fun activeTimeLeavesOutPauses() {
        val log = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.Paused(at(5.minutes), 5.minutes),
            SessionLogEvent.Resumed(at(8.minutes), 8.minutes),
            SessionLogEvent.Finished(at(20.minutes), 20.minutes),
        )
        assertEquals(17.minutes, SessionTotals.activeTimeOf(log))
    }

    @Test
    fun finishingWhilePausedStopsTheClockAtThePause() {
        val log = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.Paused(at(10.minutes), 10.minutes),
            SessionLogEvent.Finished(at(30.minutes), 30.minutes),
        )
        assertEquals(10.minutes, SessionTotals.activeTimeOf(log))
    }

    @Test
    fun theTimeAnAppWasClosedForIsNotCounted() {
        // Killed at the 4 minute checkpoint, reopened a day later: the session resumes at 4 minutes.
        val log = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.Interrupted(at(4.minutes), 4.minutes),
            SessionLogEvent.Resumed(at(4.minutes + 1_440.minutes), 4.minutes),
            SessionLogEvent.Finished(at(6.minutes + 1_440.minutes), 6.minutes),
        )
        assertEquals(6.minutes, SessionTotals.activeTimeOf(log))
    }

    @Test
    fun aChangeOfThePhonesClockMovesNothing() {
        val log = listOf(SessionLogEvent.Started(t0), SessionLogEvent.Finished(t0 - 3_600.minutes, 12.minutes))
        assertEquals(12.minutes, SessionTotals.activeTimeOf(log))
    }

    @Test
    fun sessionNeverFinishedEndsAtItsLastEvent() {
        val log = listOf(SessionLogEvent.Started(t0), SessionLogEvent.SetSkipped(at(2.minutes), 2.minutes, ch.coachpoulpy.core.model.OccurrenceId("a")))
        assertEquals(2.minutes, SessionTotals.activeTimeOf(log))
    }

    @Test
    fun sessionClosedBeforeItStartedIsEmpty() {
        val totals = SessionTotals(active = SessionTotals.activeTimeOf(listOf(SessionLogEvent.Finished(t0, Duration.ZERO))))
        assertEquals(Duration.ZERO, totals.active)
        assertTrue(totals.isEmpty)
    }
}
