package ch.coachpoulpy.core.engine

import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.PlannedRestAt
import ch.coachpoulpy.core.model.PlannedSet
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.SessionCheckpoint
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.Target
import kotlin.time.Duration
import kotlin.time.Instant

/** How a set ended. A set not reached has no row. */
enum class SetStatus { DONE, ENDED_EARLY, SKIPPED }

/** How a step stands from its sets: all done (or ended early), all skipped, or anything in between. */
enum class StepStatus { DONE, PARTLY_DONE, SKIPPED }

/**
 * One set that ended, at its [position] in the run: its target from the plan beside what was [done]. [active] is the
 * time spent on it without pauses; a skipped set has none.
 */
data class SetDone(
    val set: OccurrenceId,
    val step: OccurrenceId,
    val position: Int,
    val part: PartKind,
    val round: Int?,
    val index: Int,
    val exercise: ExerciseSlug,
    val planned: PlannedSet,
    val status: SetStatus,
    val done: SetValues?,
    val startedAt: Instant,
    val endedAt: Instant,
    val active: Duration,
)

/** One step with at least one set ended, summed from its sets; [added] when the plan did not have it. */
data class StepDone(
    val step: OccurrenceId,
    val position: Int,
    val part: PartKind,
    val round: Int?,
    val exercise: ExerciseSlug,
    val added: Boolean,
    val status: StepStatus,
    val setsPlanned: Int,
    val setsDone: Int,
    val startedAt: Instant,
    val endedAt: Instant,
    val active: Duration,
)

/**
 * One rest that ended. [planned] is the plan's length, null for a rest the plan did not have, and [adjustedBy] what
 * the person added or took off. [follows] is the set it came after, when there is one.
 */
data class RestDone(
    val rest: OccurrenceId,
    val position: Int,
    val part: PartKind?,
    val follows: OccurrenceId?,
    val planned: Duration?,
    val adjustedBy: Duration,
    val startedAt: Instant,
    val endedAt: Instant,
    val active: Duration,
)

/** Where a session stands: what [SessionDone.of] reads from a log beside its derived rows. */
data class SessionProgress(
    val status: Status,
    /** The set or rest under way, or the next set to do; null once nothing is left. */
    val current: OccurrenceId?,
    /** Time spent on [current] without pauses, at the moment asked for, or when the session stopped. */
    val currentElapsed: Duration,
    /** Time left on a timed set or a rest; null for a set that waits for a tap. */
    val currentRemaining: Duration?,
) {
    enum class Status { NOT_STARTED, RUNNING, PAUSED, INTERRUPTED, FINISHED }
}

/**
 * The tables derived from a session's log (ADR 0035): its sets, steps and rests done. Written in the same transaction
 * as each event, and rebuilt from the log at any time; both give the same rows because both come from here. A later
 * event about the same occurrence replaces the earlier one's row, so a correction would show its latest value.
 */
data class SessionDone(val steps: List<StepDone>, val sets: List<SetDone>, val rests: List<RestDone>) {
    companion object {
        fun of(plan: SessionPlan, events: List<SessionLogEvent>): SessionDone = Fold(plan, events).done()

        /** Where the session stands at [now], an elapsed time on the session's clock. */
        fun progress(plan: SessionPlan, events: List<SessionLogEvent>, now: Duration): SessionProgress = Fold(plan, events).progress(now)

        /**
         * The event to write when the app opens on a session it did not close: stamped with [checkpoint], so the
         * session resumes at the second it was last known to be at. Null when the session never started or finished.
         */
        fun interruption(events: List<SessionLogEvent>, checkpoint: SessionCheckpoint): SessionLogEvent.Interrupted? {
            if (events.none { it is SessionLogEvent.Started } || events.any { it is SessionLogEvent.Finished }) return null
            val last = events.lastOrNull()
            // A checkpoint is written with every event, so it is never behind the log; this guards a lost write.
            val elapsed = maxOf(checkpoint.elapsed, last?.elapsed ?: Duration.ZERO)
            val at = maxOf(checkpoint.at, last?.at ?: checkpoint.at)
            return SessionLogEvent.Interrupted(at, elapsed)
        }
    }
}

private class Fold(plan: SessionPlan, private val events: List<SessionLogEvent>) {
    private val run = plan.run(events)
    private val places = run.items()
    private val setsById = places.filterIsInstance<PlannedSetAt>().associateBy { it.id }
    private val restsById = places.filterIsInstance<PlannedRestAt>().associateBy { it.id }
    private val position = places.withIndex().associate { (i, place) -> place.id to i }
    private val plannedSteps = plan.items().filterIsInstance<PlannedSetAt>().map { it.step.id }.toSet()

    private val sets = linkedMapOf<OccurrenceId, SetDone>()
    private val rests = linkedMapOf<OccurrenceId, RestDone>()

    private var status = SessionProgress.Status.NOT_STARTED

    /** The moment the set or rest under way began, and the time it has been stopped since. */
    private var segmentAt: Instant? = null
    private var segmentElapsed = Duration.ZERO
    private var stoppedInSegment = Duration.ZERO
    private var stoppedSince: Duration? = null

    private var rest: OccurrenceId? = null
    private var restAdjusted = Duration.ZERO
    private var lastEnded: OccurrenceId? = null

    init {
        events.forEach(::apply)
    }

    private fun apply(event: SessionLogEvent) {
        when (event) {
            is SessionLogEvent.Started -> {
                status = SessionProgress.Status.RUNNING
                newSegment(event)
            }
            is SessionLogEvent.SetDone -> endSet(event, event.set, SetStatus.DONE, event.done)
            is SessionLogEvent.SetEndedEarly -> endSet(event, event.set, SetStatus.ENDED_EARLY, event.done)
            is SessionLogEvent.SetSkipped -> endSet(event, event.set, SetStatus.SKIPPED, null)
            is SessionLogEvent.StepSkipped -> {
                endRest(event)
                places.filterIsInstance<PlannedSetAt>()
                    .filter { it.step.id == event.step && it.id !in sets }
                    .forEach { sets[it.id] = row(it, SetStatus.SKIPPED, null, event.at, event.at, Duration.ZERO) }
                newSegment(event)
            }
            is SessionLogEvent.StepAdded, is SessionLogEvent.SetAdded -> Unit
            is SessionLogEvent.RestStarted -> {
                endRest(event)
                rest = event.rest
                restAdjusted = Duration.ZERO
                newSegment(event)
            }
            is SessionLogEvent.RestAdjusted -> if (event.rest == rest) restAdjusted += event.by
            is SessionLogEvent.RestEnded -> if (event.rest == rest) {
                endRest(event)
                newSegment(event)
            }
            is SessionLogEvent.Paused -> stop(event, SessionProgress.Status.PAUSED)
            is SessionLogEvent.Interrupted -> stop(event, SessionProgress.Status.INTERRUPTED)
            is SessionLogEvent.Resumed -> {
                stoppedSince?.let { stoppedInSegment += event.elapsed - it }
                stoppedSince = null
                if (status != SessionProgress.Status.FINISHED) status = SessionProgress.Status.RUNNING
            }
            is SessionLogEvent.Finished -> {
                endRest(event)
                status = SessionProgress.Status.FINISHED
            }
        }
    }

    private fun stop(event: SessionLogEvent, newStatus: SessionProgress.Status) {
        // Killed while paused: the pause goes on from when the person chose it.
        if (stoppedSince == null) stoppedSince = event.elapsed
        if (status != SessionProgress.Status.FINISHED) status = newStatus
    }

    private fun newSegment(event: SessionLogEvent) {
        segmentAt = event.at
        segmentElapsed = event.elapsed
        stoppedInSegment = Duration.ZERO
        // Ended while stopped: the next set's share of the stop starts here.
        if (stoppedSince != null) stoppedSince = event.elapsed
    }

    private fun activeUntil(elapsed: Duration): Duration {
        val stopped = stoppedInSegment + (stoppedSince?.let { elapsed - it } ?: Duration.ZERO)
        return (elapsed - segmentElapsed - stopped).coerceAtLeast(Duration.ZERO)
    }

    private fun endSet(event: SessionLogEvent, id: OccurrenceId, status: SetStatus, done: SetValues?) {
        // A set that begins during a rest ends the rest there.
        if (rest != null) {
            endRest(event)
            newSegment(event)
        }
        val place = setsById[id] ?: return
        sets[id] = if (status == SetStatus.SKIPPED) {
            row(place, status, null, event.at, event.at, Duration.ZERO)
        } else {
            row(place, status, done, segmentAt ?: event.at, event.at, activeUntil(event.elapsed))
        }
        lastEnded = id
        newSegment(event)
    }

    private fun endRest(event: SessionLogEvent) {
        val id = rest ?: return
        val place = restsById[id]
        rests[id] = RestDone(
            rest = id,
            position = position[id] ?: -1,
            part = place?.part,
            follows = place?.follows ?: lastEnded.takeIf { place == null },
            planned = place?.duration,
            adjustedBy = restAdjusted,
            startedAt = segmentAt ?: event.at,
            endedAt = event.at,
            active = activeUntil(event.elapsed),
        )
        rest = null
    }

    private fun row(place: PlannedSetAt, status: SetStatus, done: SetValues?, startedAt: Instant, endedAt: Instant, active: Duration) = SetDone(
        set = place.id,
        step = place.step.id,
        position = position.getValue(place.id),
        part = place.part,
        round = place.round,
        index = place.index,
        exercise = place.step.exercise,
        planned = place.set,
        status = status,
        done = done,
        startedAt = startedAt,
        endedAt = endedAt,
        active = active,
    )

    fun done(): SessionDone {
        val setRows = sets.values.sortedBy { it.position }
        val stepRows = setRows.groupBy { it.step }.map { (stepId, rows) ->
            val stepSets = places.filterIsInstance<PlannedSetAt>().filter { it.step.id == stepId }
            val doneCount = rows.count { it.status != SetStatus.SKIPPED }
            val first = stepSets.first()
            StepDone(
                step = stepId,
                position = position.getValue(first.id),
                part = first.part,
                round = first.round,
                exercise = first.step.exercise,
                added = stepId !in plannedSteps,
                status = when {
                    doneCount == stepSets.size -> StepStatus.DONE
                    rows.size == stepSets.size && doneCount == 0 -> StepStatus.SKIPPED
                    else -> StepStatus.PARTLY_DONE
                },
                setsPlanned = stepSets.size,
                setsDone = doneCount,
                startedAt = rows.minOf { it.startedAt },
                endedAt = rows.maxOf { it.endedAt },
                active = rows.fold(Duration.ZERO) { sum, it -> sum + it.active },
            )
        }
        return SessionDone(stepRows, setRows, rests.values.sortedWith(compareBy({ it.endedAt }, { it.position })))
    }

    fun progress(now: Duration): SessionProgress {
        // While stopped, the time spent stays where it was when the session stopped, whatever [now] is.
        val elapsedNow = if (status == SessionProgress.Status.NOT_STARTED) Duration.ZERO else activeUntil(maxOf(now, events.lastOrNull()?.elapsed ?: now))
        val runningRest = rest
        if (status == SessionProgress.Status.FINISHED) return SessionProgress(status, null, Duration.ZERO, null)
        if (runningRest != null) {
            val length = restsById[runningRest]?.duration?.let { (it + restAdjusted).coerceAtLeast(Duration.ZERO) }
            return SessionProgress(status, runningRest, elapsedNow, length?.let { (it - elapsedNow).coerceAtLeast(Duration.ZERO) })
        }
        val next = places.filterIsInstance<PlannedSetAt>().firstOrNull { it.id !in sets }
            ?: return SessionProgress(status, null, Duration.ZERO, null)
        val timed = when (val target = next.set.target) {
            is Target.Time -> target.duration
            is Target.Hold -> target.duration
            else -> null
        }
        return SessionProgress(status, next.id, elapsedNow, timed?.let { (it - elapsedNow).coerceAtLeast(Duration.ZERO) })
    }
}
