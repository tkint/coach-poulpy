package ch.coachpoulpy.shared

import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.data.local.LocalStore
import kotlin.time.Duration
import kotlin.time.Instant

/** The time between each start or resume and the next pause or finish, up to [now]. */
internal fun activeTime(events: List<SessionEvent>, now: Instant): Duration {
    var total = Duration.ZERO
    var runningSince: Instant? = null
    for (event in events) {
        when (event) {
            is SessionEvent.Started, is SessionEvent.Resumed -> if (runningSince == null) runningSince = event.at
            is SessionEvent.Paused, is SessionEvent.Finished -> runningSince?.let {
                total += event.at - it
                runningSince = null
            }
            else -> Unit
        }
    }
    return total + (runningSince?.let { now - it } ?: Duration.ZERO)
}

/**
 * Closes a session left open at its last event, never at its start, and sums it up, so it shows in
 * History like any finished session. Its log ends with an interruption at the last checkpoint and the finish there.
 */
internal fun LocalStore.closeLeftOpen(record: SessionRecord) {
    val id = record.id.value
    finishSession(id, events(id).lastOrNull()?.at ?: record.startedAt)
    closeLogLeftOpen(id)
    saveSessionTotals(id)
}
