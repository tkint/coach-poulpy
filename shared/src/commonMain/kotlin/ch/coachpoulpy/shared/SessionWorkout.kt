package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.Catalog
import ch.coachpoulpy.core.engine.SetDone
import ch.coachpoulpy.core.engine.SetStatus
import ch.coachpoulpy.core.model.Ids
import ch.coachpoulpy.core.model.Intensity
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PlannedItem
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * "Create a workout" on a finished session (#224): the session as it was actually done, made into a workout to check
 * and save in the builder. It reads only the session's own plan and log (ADR 0035), so it works for any session, even
 * once its workout is deleted.
 *
 * Each exercise keeps the sets done, skipped ones left out, with what was done as their targets: the reps, the time,
 * the distance (a machine's, for a walk or a run) and the load, and for a walk or a run the average speed a machine
 * reported as its pace. The rest after a set is the rest taken, or the pause a step was ended in. A repeat keeps the
 * rounds that were started, each like the first one done.
 */
internal object SessionWorkout {
    /** Rests and pauses shorter than this are the phone being picked up, not a rest. */
    private val MIN_REST = 5.seconds

    /** The workout of what [session] did, unsaved and unnamed; null when nothing was done, or the builder could not edit it. */
    fun draft(session: RecordedSession, catalog: Catalog): WorkoutDraft? {
        val workout = workout(session) ?: return null
        val draft = WorkoutDraft.from(workout, catalog) ?: return null
        return draft.copy(id = null, version = 1, name = "")
    }

    internal fun workout(session: RecordedSession): Workout? {
        val done = Done(session)
        val parts = session.run.parts.mapNotNull { part ->
            val steps = done.steps(part.items)
            if (steps.isEmpty()) null else Part(PartId(Ids.newUuidV7()), part.kind, steps)
        }
        if (parts.none { part -> part.steps.any { it !is Step.Rest } }) return null
        return Workout(WorkoutId(Ids.newUuidV7()), 1, "", session.run.workoutFormat ?: WorkoutFormat.SETS, parts)
    }

    private class Done(private val session: RecordedSession) {
        private val sets = session.done.sets.associateBy { it.set }
        private val restsAfterSet = session.done.rests.filter { it.follows != null }.associateBy { it.follows!! }
        private val rests = session.done.rests.associateBy { it.rest }
        private val pauses = pauses(session.log)

        fun steps(items: List<PlannedItem>): List<Step> = items.flatMap { item ->
            when (item) {
                is PlannedItem.Exercise -> exercise(item)
                is PlannedItem.Rest -> listOfNotNull(rests[item.id]?.active?.let(::rest))
                is PlannedItem.Repeat -> repeat(item)
            }
        }

        /** The rounds started, each like the first one done; a single round is just its steps. */
        private fun repeat(item: PlannedItem.Repeat): List<Step> {
            val started = item.rounds.filter { round -> round.items.any { started(it) } }
            val first = started.firstOrNull() ?: return emptyList()
            val children = steps(first.items) + listOfNotNull(first.restAfter?.let { rests[it.id] }?.active?.let(::rest))
            if (children.none { it !is Step.Rest }) return emptyList()
            if (started.size == 1) return children
            return listOf(Step.Group(StepId(Ids.newUuidV7()), item.kind, rounds = started.size, children = children))
        }

        private fun started(item: PlannedItem): Boolean = when (item) {
            is PlannedItem.Exercise -> item.sets.any { sets[it.id]?.status?.let { s -> s != SetStatus.SKIPPED } == true }
            is PlannedItem.Rest -> false
            is PlannedItem.Repeat -> item.rounds.any { round -> round.items.any(::started) }
        }

        /** The exercise with its sets done; the rest after its last set becomes a rest step after it. */
        private fun exercise(item: PlannedItem.Exercise): List<Step> {
            val done = item.sets.mapNotNull { sets[it.id] }.filter { it.status != SetStatus.SKIPPED }
            if (done.isEmpty()) return emptyList()
            val walkOrRun = session.isWalkOrRun(item.exercise)
            val prescriptions = done.mapIndexed { index, set ->
                SetPrescription(
                    target = target(set, walkOrRun),
                    load = set.done?.load ?: set.planned.load,
                    intensity = if (walkOrRun) speed(set) ?: set.planned.intensity else set.planned.intensity,
                    tempo = set.planned.tempo,
                    side = set.done?.side ?: set.planned.side,
                    restAfter = if (index < done.lastIndex) restAfter(set) ?: Duration.ZERO else Duration.ZERO,
                )
            }
            val step = Step.ExerciseStep(StepId(Ids.newUuidV7()), item.exercise, Prescription(prescriptions), item.role)
            return listOfNotNull(step, restAfter(done.last())?.let(::rest))
        }

        private fun rest(duration: Duration): Step.Rest? =
            whole(duration).takeIf { it >= MIN_REST }?.let { Step.Rest(StepId(Ids.newUuidV7()), it) }

        private fun restAfter(set: SetDone): Duration? =
            (restsAfterSet[set.set]?.active ?: pauseEndedIn(set.endedAt))?.let(::whole)?.takeIf { it >= MIN_REST }

        /** In a free recording a step is ended while paused, and that pause is the rest after it. */
        private fun pauseEndedIn(at: Instant): Duration? = pauses.firstOrNull { (from, to) -> at in from..to }?.let { (from, to) -> to - from }

        /** What was done, as a target; the planned target when the log says nothing more. */
        private fun target(set: SetDone, walkOrRun: Boolean): Target {
            val done = set.done
            val planned = set.planned.target
            val distance = done?.distanceMeters ?: if (walkOrRun) machineDistance(set) else null
            val time = done?.duration ?: set.active.takeIf { planned is Target.Open || planned is Target.Time || planned is Target.Hold }
            return when {
                done?.reps != null -> Target.Reps(done.reps!!)
                walkOrRun && distance != null && distance > 0 -> Target.Distance(((distance / 10).roundToInt() * 10).toDouble())
                time != null && planned is Target.Hold -> Target.Hold(whole(time).coerceAtLeast(1.seconds))
                time != null && (planned is Target.Time || planned is Target.Open || walkOrRun) -> Target.Time(whole(time).coerceAtLeast(1.seconds))
                else -> planned
            }
        }

        private fun readingsOf(set: SetDone) = session.readings.filter { it.occurrence == set.set }.map { it.metrics }

        /** The distance a machine counted during the set: its counter at the end less at the start. */
        private fun machineDistance(set: SetDone): Double? {
            val counts = readingsOf(set).mapNotNull { it.distanceMeters }
            return if (counts.size < 2) null else counts.max() - counts.min()
        }

        /** The average speed a machine reported during the set, to a tenth of a km/h. */
        private fun speed(set: SetDone): Intensity.Speed? {
            val speeds = readingsOf(set).mapNotNull { it.speedKmh }.filter { it > 0 }
            if (speeds.isEmpty()) return null
            return Intensity.Speed((speeds.average() * 10).roundToInt() / 10.0)
        }
    }

    private fun whole(duration: Duration) = duration.inWholeSeconds.seconds

    /** Each pause, from its start to its resume; one never resumed lasts to the end. */
    private fun pauses(log: List<SessionLogEvent>): List<Pair<Instant, Instant>> {
        val spans = mutableListOf<Pair<Instant, Instant>>()
        var pausedAt: Instant? = null
        for (event in log) when (event) {
            is SessionLogEvent.Paused -> if (pausedAt == null) pausedAt = event.at
            is SessionLogEvent.Resumed -> {
                pausedAt?.let { spans += it to event.at }
                pausedAt = null
            }
            else -> Unit
        }
        return spans
    }
}
