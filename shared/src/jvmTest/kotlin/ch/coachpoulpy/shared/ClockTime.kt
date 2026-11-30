package ch.coachpoulpy.shared

import kotlin.time.AbstractLongTimeSource
import kotlin.time.Clock
import kotlin.time.DurationUnit

/** A test's fake wall clock as the session's monotonic clock, so both move together. */
class ClockTime(private val clock: Clock) : AbstractLongTimeSource(DurationUnit.MILLISECONDS) {
    override fun read(): Long = clock.now().toEpochMilliseconds()
}
