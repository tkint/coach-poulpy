package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.Catalog
import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Ids
import ch.coachpoulpy.core.model.MeasurementMode
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.data.local.StoredSession
import ch.coachpoulpy.types.treadmill.TreadmillModule
import ch.coachpoulpy.types.treadmill.TreadmillSummary
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * "Create a workout" from a recorded session (#224): a free recording or a free walk or run recorded in Live
 * becomes a [WorkoutDraft] of what was actually done. Each step ended is a walk or run block whose target is what
 * happened (the distance when a machine reported one, else the time, with the average speed as pace), and the pause
 * a step was ended in is the rest step after it. A guided session already has its workout, so it offers nothing.
 */
internal object SessionWorkout {
    /** Pauses shorter than this are the phone being picked up, not a rest. */
    private val MIN_REST = 5.seconds

    /** The walk Live offers first, for a recording whose exercise was not kept. */
    private val DEFAULT_EXERCISE = ExerciseSlug("walk")

    /** Null when the session cannot give a workout: a guided session, or no step was ended. */
    fun draft(session: StoredSession, events: List<SessionEvent>, catalog: Catalog): WorkoutDraft? {
        if (session.record.source != SessionSource.FREE && session.record.source != SessionSource.DEVICE_ONLY) return null
        val exercise = exerciseOf(session, catalog)
        val timeline = TreadmillModule.freeRecording(exercise)
        val summary = TreadmillSummary.of(timeline, events)
        val ends = events.filter { it is SessionEvent.PhaseCompleted || it is SessionEvent.PhaseSkipped }
        val pauses = TreadmillSummary.pauses(events, end = null)
        val done = events.filterIsInstance<SessionEvent.PhaseCompleted>().map { it.phaseIndex }.toSet()
        val results = summary.phases.filter { it.phaseIndex in done }
        val steps = results.flatMapIndexed { turn, result ->
            val distance = result.distanceMeters?.let { (it / 10).roundToInt() * 10 }?.takeIf { it > 0 }
            val entry = DraftEntry(
                key = Ids.newUuidV7(),
                exercise = exercise,
                measurement = if (distance != null) MeasurementMode.DISTANCE else MeasurementMode.TIME,
                perSide = false,
                sets = 1,
                amount = distance ?: result.duration.inWholeSeconds.toInt().coerceAtLeast(1),
                loadKg = null,
                walkOrRun = true,
                speedKmh = result.averageSpeedKmh?.let { (it * 10).roundToInt() / 10.0 }?.takeIf { it > 0 },
            )
            // The last step has nothing after it to rest for.
            val rest = if (turn == results.lastIndex) null else restAfter(ends.getOrNull(result.phaseIndex)?.at, pauses)
            listOfNotNull(entry, rest)
        }
        if (steps.isEmpty()) return null
        return WorkoutDraft(null, 1, "", WorkoutFormat.SETS, listOf(DraftPart(Ids.newUuidV7(), PartKind.WORK, steps)))
    }

    private fun restAfter(end: Instant?, pauses: List<Pair<Instant, Instant>>): DraftRest? {
        end ?: return null
        val (from, to) = pauses.firstOrNull { (from, to) -> end in from..to } ?: return null
        val rest = to - from
        return if (rest >= MIN_REST) DraftRest(Ids.newUuidV7(), rest.inWholeSeconds.toInt()) else null
    }

    /**
     * The exercise the recording was on. A session keeps the exercise's name as its title but not its slug, so the
     * catalog is searched for that name in any language.
     */
    // CLEANUP: a free recording does not store its exercise; keep it on the session record, then drop this title match.
    private fun exerciseOf(session: StoredSession, catalog: Catalog): ExerciseSlug {
        val title = session.title ?: return DEFAULT_EXERCISE
        return catalog.exercises.firstOrNull { it.isWalkOrRun && title in it.name.byLanguage.values }?.slug ?: DEFAULT_EXERCISE
    }
}
