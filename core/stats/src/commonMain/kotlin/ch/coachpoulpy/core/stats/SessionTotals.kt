package ch.coachpoulpy.core.stats

import ch.coachpoulpy.core.model.SessionLogEvent
import kotlin.time.Duration
import kotlinx.serialization.Serializable

/**
 * What one finished session amounts to. It is worked out from the session's plan, log and readings once and
 * saved next to the session, so the history opens without replaying every reading.
 * Machine values are null when no machine sent them.
 */
@Serializable
data class SessionTotals(
    /** From start to finish, without the pauses. */
    val active: Duration,
    /** Work phases done, skipped and planned; null when the plan is no longer on the phone. */
    val setsDone: Int? = null,
    val setsSkipped: Int? = null,
    val setsPlanned: Int? = null,
    val distanceMeters: Double? = null,
    val averageSpeedKmh: Double? = null,
    val averageHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val energyKcal: Int? = null,
    val estimatedSteps: Int? = null,
) {
    /** Nothing was done: started and stopped at once, or closed before it started. */
    val isEmpty: Boolean get() = active == Duration.ZERO && (setsDone ?: 0) == 0 && distanceMeters == null

    companion object {
        /**
         * Time between the start and the finish of a session's log (ADR 0035), without what was stopped: a pause the
         * person chose, or the app closed. It counts on the elapsed time, so a change of the phone's clock moves
         * nothing. A log that never finished ends at its last event.
         */
        fun activeTimeOf(log: List<SessionLogEvent>): Duration {
            if (log.none { it is SessionLogEvent.Started }) return Duration.ZERO
            val end = (log.lastOrNull { it is SessionLogEvent.Finished } ?: log.last()).elapsed
            var stoppedSince: Duration? = null
            var stopped = Duration.ZERO
            for (event in log) {
                when (event) {
                    is SessionLogEvent.Paused, is SessionLogEvent.Interrupted -> if (stoppedSince == null) stoppedSince = event.elapsed
                    is SessionLogEvent.Resumed -> {
                        stoppedSince?.let { stopped += event.elapsed - it }
                        stoppedSince = null
                    }
                    else -> Unit
                }
            }
            stoppedSince?.let { stopped += (end - it).coerceAtLeast(Duration.ZERO) }
            return (end - stopped).coerceAtLeast(Duration.ZERO)
        }
    }
}
