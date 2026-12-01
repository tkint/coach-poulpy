package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.Catalog
import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.engine.SessionLogTranslator
import ch.coachpoulpy.core.engine.Timeline
import ch.coachpoulpy.core.engine.TimelineCompiler
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutRef
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.local.StoredSession
import ch.coachpoulpy.data.local.importSessionLog
import ch.coachpoulpy.data.local.unmigratedSessions
import ch.coachpoulpy.types.treadmill.TreadmillModule
import kotlin.time.Duration
import kotlin.time.Instant

/** A session recorded before ADR 0035, as it reads in the new format. */
internal class MigratedSession(val plan: SessionPlan, val log: List<SessionLogEvent>, val readings: List<Reading>)

/**
 * Moves the sessions recorded before ADR 0035 onto a plan, a log and readings (see "Sessions recorded before this
 * change" in the ADR). Run when the app opens, and after a sync, which may bring old sessions from a phone not yet
 * updated. A session with a plan is never touched, so running it again changes nothing.
 *
 * CLEANUP: #568 the whole of this reads the old format and goes with it, once no phone can hold or send an old session.
 */
internal class SessionMigration(
    private val store: LocalStore,
    private val compiler: TimelineCompiler,
    private val catalog: () -> Catalog,
) {
    /**
     * Migrates every session without a plan and returns how many it migrated. A session left open is only migrated
     * when [includeOpen]: after a sync it may be one whose events have not all arrived yet.
     */
    fun run(includeOpen: Boolean): Int {
        val catalog = catalog()
        return store.unmigratedSessions()
            .filter { includeOpen || it.record.endedAt != null }
            .count { session ->
                val workout = session.record.workout?.let { store.workout(it.workoutId, it.version) }
                val migrated = migrate(session, workout, store.events(session.record.id.value), catalog, compiler)
                store.importSessionLog(session.record.id.value, migrated.plan, migrated.log, migrated.readings)
            }
    }

    companion object {
        /**
         * The plan, log and readings of [session], from its phase [events] and the [workout] it followed (null when that
         * is gone).
         *
         * - **A workout still here**: its plan is the snapshot, and the events land on its occurrences through the
         *   timeline it compiles to. The values done are the planned ones, as nothing else was kept, except the time a
         *   timed set took.
         * - **A free recording**: an empty plan with one step per step ended. Its exercise is found from the title in
         *   the catalog (CLEANUP: #568 the title match), and is a walk when none matches.
         * - **A workout that is gone**: an empty plan. The log keeps the times and the readings, but no set.
         *
         * Occurrence ids come from a counter, so every phone gives the same ones to the same session.
         */
        fun migrate(session: StoredSession, workout: Workout?, events: List<SessionEvent>, catalog: Catalog, compiler: TimelineCompiler): MigratedSession {
            val record = session.record
            var count = 0
            val newId = { OccurrenceId("old-${count++}") }
            // Live's demo intervals were run without a workout of their own.
            val followed = workout ?: LiveModel.demoIntervals.takeIf { record.workout == null && record.source != SessionSource.DEVICE_ONLY }
            val timeline = followed?.let { runCatching { compiler.compile(it) }.getOrNull() }
            val (plan, phases) = when {
                record.source == SessionSource.DEVICE_ONLY -> SessionPlan() to TreadmillModule.freeRecording(exerciseOfTitle(session.title, catalog))
                followed != null && timeline != null -> SessionPlan.of(followed, catalog.exercises.associateBy { it.slug }, newId) to timeline
                else -> SessionPlan(workout = record.workout?.let { WorkoutRef(it.workoutId, it.version) }, name = session.title, workoutFormat = session.format) to Timeline(emptyList())
            }
            val translator = SessionLogTranslator(phases, plan, exercise = catalog::planned, newId = newId)

            val all = closed(record.startedAt, record.endedAt, events)
            val clockStart = all.first { it is SessionEvent.Started }.at
            val log = mutableListOf<SessionLogEvent>()
            val readings = mutableListOf<Reading>()
            var last = Duration.ZERO
            all.forEach { event ->
                // Only the wall clock was kept: the time since the start, pauses included, as the monotonic clock counts it.
                last = maxOf(last, event.at - clockStart)
                if (event is SessionEvent.Sample) {
                    val (added, reading) = translator.reading(event.at, last, event.metrics)
                    log += added
                    readings += reading
                } else {
                    log += translator.translate(event, last)
                }
            }
            return MigratedSession(plan, log, readings)
        }

        /** [events] with the start before them and the end after them when the old log did not hold those. */
        private fun closed(startedAt: Instant, endedAt: Instant?, events: List<SessionEvent>): List<SessionEvent> = buildList {
            if (events.none { it is SessionEvent.Started }) add(SessionEvent.Started(startedAt))
            addAll(events)
            if (endedAt != null && events.none { it is SessionEvent.Finished }) add(SessionEvent.Finished(endedAt))
        }

        /** The exercise whose name, in any language, is [title]: a free recording was titled with it. A walk when none is. */
        private fun exerciseOfTitle(title: String?, catalog: Catalog): ExerciseSlug {
            val wanted = title?.trim().orEmpty()
            return catalog.exercises.firstOrNull { exercise -> exercise.name.all.any { it.trim().equals(wanted, ignoreCase = true) } }?.slug ?: LiveModel.WALK
        }
    }
}
