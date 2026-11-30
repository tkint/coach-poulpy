package ch.coachpoulpy.core.engine

import ch.coachpoulpy.core.model.SessionCheckpoint
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The elapsed time of a session on the phone's monotonic clock, which a change of the wall clock never moves
 * (ADR 0035). After the app is killed it goes on from the session's checkpoint: the time the app was not running is
 * not counted, and the session resumes at the second it was at.
 */
class SessionClock private constructor(private val from: Duration, private val mark: TimeMark) {
    fun elapsed(): Duration = from + mark.elapsedNow()

    companion object {
        fun start(source: TimeSource = TimeSource.Monotonic) = SessionClock(Duration.ZERO, source.markNow())

        fun resume(checkpoint: SessionCheckpoint, source: TimeSource = TimeSource.Monotonic) = SessionClock(checkpoint.elapsed, source.markNow())
    }
}
