package ch.coachpoulpy.core.engine

import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Ids
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.PlanPlace
import ch.coachpoulpy.core.model.PlannedExercise
import ch.coachpoulpy.core.model.PlannedRestAt
import ch.coachpoulpy.core.model.PlannedSet
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.Target
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Turns what the [Session] engine logs on its compiled [Timeline] (phase indexes) into session events on the session
 * plan's occurrences, with the values done (ADR 0035). The player and Live still run on the engine; this follows them
 * phase by phase, so the log they write names the set or rest each fact is about.
 *
 * The values done are the plan's, except what the phone measures: the time spent on a timed or open set, and the
 * distance a treadmill reports ([translate]'s `measured`). A timed set ended before its time is ended early.
 *
 * A free recording (an open-ended timeline) has an empty plan: each phase it reaches is added as a step with one open
 * set, by a [SessionLogEvent.StepAdded] naming its exercise.
 *
 * [log] is the session's log so far and [phaseEvents] the engine's, so a session reopened after the app was closed
 * goes on with the same occurrences.
 */
class SessionLogTranslator(
    private val timeline: Timeline,
    plan: SessionPlan,
    log: List<SessionLogEvent> = emptyList(),
    phaseEvents: List<SessionEvent> = emptyList(),
    /** The exercise a free recording's step is added with, as the catalog has it now. */
    private val exercise: (ExerciseSlug) -> PlannedExercise = ::PlannedExercise,
    private val newId: () -> OccurrenceId = { OccurrenceId(Ids.newUuidV7()) },
) {
    private val phaseLog = phaseEvents.filterNot { it is SessionEvent.Sample }.toMutableList()
    private var run = plan.run(log)
    private var places = placesOf(run)

    /**
     * The session events for [event], an engine event just logged, stamped with [elapsed] on the session's clock.
     * [measured] holds what the phone measured of the set [event] ends, such as a treadmill's distance.
     */
    fun translate(event: SessionEvent, elapsed: Duration, measured: SetValues? = null): List<SessionLogEvent> {
        if (event is SessionEvent.Sample) return emptyList()
        val before = state(event.at)
        phaseLog += event
        val at = event.at
        val out = mutableListOf<SessionLogEvent>()
        when (event) {
            is SessionEvent.Started -> out += SessionLogEvent.Started(at, elapsed)
            is SessionEvent.PhaseCompleted -> out += ended(event.phaseIndex, before, at, elapsed, measured, skipped = false)
            is SessionEvent.PhaseSkipped -> out += ended(event.phaseIndex, before, at, elapsed, measured, skipped = true)
            is SessionEvent.RestAdjusted -> (places.getOrNull(event.phaseIndex) as? PlannedRestAt)?.let {
                out += SessionLogEvent.RestAdjusted(at, elapsed, it.id, event.seconds.seconds)
            }
            is SessionEvent.Paused -> out += SessionLogEvent.Paused(at, elapsed)
            is SessionEvent.Resumed -> out += SessionLogEvent.Resumed(at, elapsed)
            is SessionEvent.Finished -> out += SessionLogEvent.Finished(at, elapsed)
            is SessionEvent.Sample -> Unit
        }
        if (event is SessionEvent.Started || event is SessionEvent.PhaseCompleted || event is SessionEvent.PhaseSkipped) {
            out += entered(at, elapsed)
        }
        return out
    }

    /**
     * Follows an engine event the log has no counterpart of, such as the pause put in when the app reopens a session,
     * which the log holds as an [SessionLogEvent.Interrupted] instead.
     */
    fun follow(event: SessionEvent) {
        if (event !is SessionEvent.Sample) phaseLog += event
    }

    /**
     * A machine reading taken at [at], linked to the set or rest under way. In a free recording, the step under way is
     * added first when it is not yet, so the events to write come with it.
     */
    fun reading(at: Instant, elapsed: Duration, metrics: DeviceMetrics): Pair<List<SessionLogEvent>, Reading> {
        val state = state(at)
        val running = state.status == SessionState.Status.RUNNING
        val added = if (running) ensureStep(state.phaseIndex, at, elapsed) else emptyList()
        val occurrence = if (running) places.getOrNull(state.phaseIndex)?.id else null
        return added to Reading(at, elapsed, metrics, occurrence)
    }

    private fun state(at: Instant) = Session(timeline, phaseLog).state(at)

    private fun ended(index: Int, before: SessionState, at: Instant, elapsed: Duration, measured: SetValues?, skipped: Boolean): List<SessionLogEvent> =
        when (timeline.phaseAt(index)) {
            is Phase.Work -> {
                val added = ensureStep(index, at, elapsed)
                val place = places.getOrNull(index) as? PlannedSetAt
                added + listOfNotNull(
                    when {
                        place == null -> null
                        skipped -> SessionLogEvent.SetSkipped(at, elapsed, place.id)
                        else -> {
                            val (early, done) = done(place.set, before.phaseElapsed, measured)
                            if (early) SessionLogEvent.SetEndedEarly(at, elapsed, place.id, done) else SessionLogEvent.SetDone(at, elapsed, place.id, done)
                        }
                    },
                )
            }
            is Phase.Rest -> listOfNotNull((places.getOrNull(index) as? PlannedRestAt)?.let { SessionLogEvent.RestEnded(at, elapsed, it.id) })
            null -> emptyList()
        }

    /** A rest the session just reached starts. */
    private fun entered(at: Instant, elapsed: Duration): List<SessionLogEvent> {
        val state = state(at)
        if (state.status == SessionState.Status.FINISHED || state.phase !is Phase.Rest) return emptyList()
        return listOfNotNull((places.getOrNull(state.phaseIndex) as? PlannedRestAt)?.let { SessionLogEvent.RestStarted(at, elapsed, it.id) })
    }

    /** In a free recording, adds the steps up to the phase at [index]; a plan's phases are all there already. */
    private fun ensureStep(index: Int, at: Instant, elapsed: Duration): List<SessionLogEvent> {
        if (!timeline.openEnded) return emptyList()
        val added = mutableListOf<SessionLogEvent>()
        while (places.size <= index) {
            val phase = timeline.phaseAt(places.size) as? Phase.Work ?: break
            val step = SessionLogEvent.StepAdded(
                at = at,
                elapsed = elapsed,
                step = newId(),
                exercise = exercise(phase.exercise),
                sets = listOf(PlannedSet(newId(), Target.Open)),
                part = phase.part,
                role = phase.role,
            )
            run = run.run(listOf(step))
            places = placesOf(run)
            added += step
        }
        return added
    }

    /**
     * The plan's places in the order of the timeline's phases. The timeline leaves out rests of no length and the
     * rests after the last set; a free recording's timeline has one phase per step, each of one set.
     */
    private fun placesOf(plan: SessionPlan): List<PlanPlace> {
        val items = plan.items()
        if (timeline.openEnded) return items.filterIsInstance<PlannedSetAt>()
        return items.filter { it !is PlannedRestAt || (it.duration ?: Duration.ZERO) > Duration.ZERO }.take(timeline.phases.size)
    }

    companion object {
        /**
         * What was done in [set] after [active] time on it: the plan's values, with the time and distance measured.
         * True with it when the set ended before its time or distance.
         */
        internal fun done(set: PlannedSet, active: Duration, measured: SetValues?): Pair<Boolean, SetValues> {
            val values = SetValues(
                reps = measured?.reps,
                duration = measured?.duration,
                distanceMeters = measured?.distanceMeters,
                load = measured?.load ?: set.load,
                side = measured?.side ?: set.side,
            )
            return when (val target = set.target) {
                is Target.Reps -> false to values.copy(reps = values.reps ?: target.count)
                is Target.Time -> (active < target.duration) to values.copy(duration = active)
                is Target.Hold -> (active < target.duration) to values.copy(duration = active)
                is Target.Distance -> {
                    // Without a treadmill, the tap on Done says the distance was covered.
                    val meters = values.distanceMeters ?: target.meters
                    (meters < target.meters) to values.copy(distanceMeters = meters, duration = active)
                }
                Target.Open -> false to values.copy(duration = active)
            }
        }
    }
}
