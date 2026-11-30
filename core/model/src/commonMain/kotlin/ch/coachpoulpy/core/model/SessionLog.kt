package ch.coachpoulpy.core.model

import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A session event in the format of ADR 0035: a fact about the session plan's occurrences, with the values done,
 * appended to the session's log and never changed. Each kind has its own version ([SessionLogFormat]).
 *
 * [at] is the phone's wall clock, for the calendar; [elapsed] is the time since the session started on the phone's
 * monotonic clock, for durations, so a change of the phone's clock moves nothing. After the app is killed, elapsed
 * time goes on from the session's last [SessionCheckpoint]: the time the app was not running is not in it, and the
 * [Interrupted] event tells that gap apart from a pause the person chose.
 *
 * CLEANUP: #568 named apart from the engine's phase-index `SessionEvent`, which the old-format reader still uses;
 * rename this to `SessionEvent` once that reader is gone.
 */
@Serializable
sealed interface SessionLogEvent {
    val at: Instant
    val elapsed: Duration

    @Serializable @SerialName("started")
    data class Started(override val at: Instant, override val elapsed: Duration = Duration.ZERO) : SessionLogEvent

    /** A set done as planned or not: [done] holds what was actually done; the target is read from the plan. */
    @Serializable @SerialName("setDone")
    data class SetDone(override val at: Instant, override val elapsed: Duration, val set: OccurrenceId, val done: SetValues) : SessionLogEvent

    /** A set stopped before its target, with what was done by then. */
    @Serializable @SerialName("setEndedEarly")
    data class SetEndedEarly(override val at: Instant, override val elapsed: Duration, val set: OccurrenceId, val done: SetValues) : SessionLogEvent

    @Serializable @SerialName("setSkipped")
    data class SetSkipped(override val at: Instant, override val elapsed: Duration, val set: OccurrenceId) : SessionLogEvent

    /** Skips the sets of the step not ended yet. */
    @Serializable @SerialName("stepSkipped")
    data class StepSkipped(override val at: Instant, override val elapsed: Duration, val step: OccurrenceId) : SessionLogEvent

    /**
     * A step the plan did not have, added to the run with its exercise: right after the step [after], or at the end of
     * its [part] when null (the part is added when the plan has none). Each step of a free recording comes this way.
     */
    @Serializable @SerialName("stepAdded")
    data class StepAdded(
        override val at: Instant,
        override val elapsed: Duration,
        val step: OccurrenceId,
        val exercise: PlannedExercise,
        val sets: List<PlannedSet>,
        val part: PartKind = PartKind.WORK,
        val after: OccurrenceId? = null,
        val role: StepRole = StepRole.WORK,
    ) : SessionLogEvent

    /** A set the plan did not have, added at the end of a step. */
    @Serializable @SerialName("setAdded")
    data class SetAdded(override val at: Instant, override val elapsed: Duration, val step: OccurrenceId, val set: PlannedSet) : SessionLogEvent

    /** A rest begins: one of the plan's, or one the person took that it did not have (an id the plan lacks). */
    @Serializable @SerialName("restStarted")
    data class RestStarted(override val at: Instant, override val elapsed: Duration, val rest: OccurrenceId) : SessionLogEvent

    /** The running rest made longer, or shorter when [by] is negative. It counts for that rest only. */
    @Serializable @SerialName("restAdjusted")
    data class RestAdjusted(override val at: Instant, override val elapsed: Duration, val rest: OccurrenceId, val by: Duration) : SessionLogEvent

    @Serializable @SerialName("restEnded")
    data class RestEnded(override val at: Instant, override val elapsed: Duration, val rest: OccurrenceId) : SessionLogEvent

    /** A pause the person chose. */
    @Serializable @SerialName("paused")
    data class Paused(override val at: Instant, override val elapsed: Duration) : SessionLogEvent

    /**
     * The app stopped without a pause, written when it opens again: stamped with the session's last
     * [SessionCheckpoint], so the session resumes where it was. The session stays stopped until [Resumed].
     */
    @Serializable @SerialName("interrupted")
    data class Interrupted(override val at: Instant, override val elapsed: Duration) : SessionLogEvent

    @Serializable @SerialName("resumed")
    data class Resumed(override val at: Instant, override val elapsed: Duration) : SessionLogEvent

    @Serializable @SerialName("finished")
    data class Finished(override val at: Instant, override val elapsed: Duration) : SessionLogEvent
}

/** What was done in a set. Missing means not measured, never zero. */
@Serializable
data class SetValues(
    val reps: Int? = null,
    val duration: Duration? = null,
    val distanceMeters: Double? = null,
    val load: Load? = null,
    val side: Side? = null,
)

/**
 * The last moment a running session is known to have been alive, written over as it goes (each event, and every few
 * seconds by the app). After the app is killed, the session resumes from here: see [SessionLogEvent.Interrupted].
 */
data class SessionCheckpoint(val at: Instant, val elapsed: Duration)

/**
 * One reading from a connected machine during a session, with all its values. It belongs to the session always, and to
 * the [occurrence] it was taken in when that is known. Readings are kept apart from the log and written in small batches.
 */
data class Reading(val at: Instant, val elapsed: Duration, val metrics: DeviceMetrics, val occurrence: OccurrenceId? = null)

/** An event as stored: its kind and that kind's version beside the JSON of its fields. */
data class StoredLogEvent(val kind: String, val version: Int, val payload: String)

/**
 * Writes session events with the current version of their kind and reads every version a phone ever wrote. A new
 * version of a kind keeps the reader of the old one, which turns it into the new shape.
 */
object SessionLogFormat {
    private val json = Json { ignoreUnknownKeys = true }

    private class Kind<T : SessionLogEvent>(val name: String, val version: Int, val type: KClass<T>, val serializer: KSerializer<T>)

    private inline fun <reified T : SessionLogEvent> kind(name: String, version: Int, serializer: KSerializer<T>) =
        Kind(name, version, T::class, serializer)

    private val kinds: List<Kind<*>> = listOf(
        kind("started", 1, SessionLogEvent.Started.serializer()),
        kind("setDone", 1, SessionLogEvent.SetDone.serializer()),
        kind("setEndedEarly", 1, SessionLogEvent.SetEndedEarly.serializer()),
        kind("setSkipped", 1, SessionLogEvent.SetSkipped.serializer()),
        kind("stepSkipped", 1, SessionLogEvent.StepSkipped.serializer()),
        kind("stepAdded", 1, SessionLogEvent.StepAdded.serializer()),
        kind("setAdded", 1, SessionLogEvent.SetAdded.serializer()),
        kind("restStarted", 1, SessionLogEvent.RestStarted.serializer()),
        kind("restAdjusted", 1, SessionLogEvent.RestAdjusted.serializer()),
        kind("restEnded", 1, SessionLogEvent.RestEnded.serializer()),
        kind("paused", 1, SessionLogEvent.Paused.serializer()),
        kind("interrupted", 1, SessionLogEvent.Interrupted.serializer()),
        kind("resumed", 1, SessionLogEvent.Resumed.serializer()),
        kind("finished", 1, SessionLogEvent.Finished.serializer()),
    )

    fun encode(event: SessionLogEvent): StoredLogEvent {
        // The current version of each kind is the last one listed for it.
        val kind = kinds.last { it.type.isInstance(event) }
        @Suppress("UNCHECKED_CAST")
        val payload = json.encodeToString(kind.serializer as KSerializer<SessionLogEvent>, event)
        return StoredLogEvent(kind.name, kind.version, payload)
    }

    fun decode(stored: StoredLogEvent): SessionLogEvent {
        val kind = kinds.firstOrNull { it.name == stored.kind && it.version == stored.version }
            ?: throw IllegalArgumentException("No reader for session event ${stored.kind} version ${stored.version}")
        return json.decodeFromString(kind.serializer, stored.payload)
    }
}

/** Reads every format version of [SessionPlan] a phone ever wrote. */
object SessionPlanFormat {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(plan: SessionPlan): Pair<Int, String> = SessionPlan.FORMAT_VERSION to json.encodeToString(SessionPlan.serializer(), plan)

    fun decode(version: Int, content: String): SessionPlan = when (version) {
        1 -> json.decodeFromString(SessionPlan.serializer(), content)
        else -> throw IllegalArgumentException("No reader for session plan format $version")
    }
}
