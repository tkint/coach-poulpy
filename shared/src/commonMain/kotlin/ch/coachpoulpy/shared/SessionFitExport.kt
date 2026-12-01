package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.Catalog
import ch.coachpoulpy.core.engine.Phase
import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.engine.Timeline
import ch.coachpoulpy.core.engine.TimelineCompiler
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.local.StoredSession
import ch.coachpoulpy.export.fit.FitActivity
import ch.coachpoulpy.export.fit.FitSport
import ch.coachpoulpy.types.treadmill.TreadmillModule
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime

/** A session written as a .FIT file to send to Garmin Connect or Strava: [fileName] ends in `.fit`. */
class SessionFitFile(val fileName: String, val bytes: ByteArray)

/**
 * The .FIT file of a session of the history (ADR 0011), rebuilt from the plan, log and readings the phone kept (ADR 0035).
 * Its FIT sport follows what the session holds, not a workout type.
 */
internal class SessionFitExport(private val compiler: TimelineCompiler, private val catalog: Catalog) {
    /** The .FIT file of a session the phone kept; null when it never started or has no plan. */
    fun file(store: LocalStore, sessionId: String, zone: TimeZone): SessionFitFile? {
        val recorded = store.recordedSession(sessionId) ?: return null
        val stored = (store.finishedSession(sessionId) ?: return null).named(recorded)
        val start = stored.record.startedAt
        val bytes = FitActivity.encode(
            log = recorded.log,
            done = recorded.done,
            run = recorded.run,
            readings = recorded.readings,
            sport = sport(stored, recorded),
            serialNumber = sessionId.hashCode().toLong() and 0xFFFFFFFFL,
            utcOffsetSeconds = zone.offsetAt(start).totalSeconds,
        ) ?: return null
        return SessionFitFile(fileName(start, zone), bytes)
    }

    /**
     * Only walks and runs are running, on a treadmill when a machine sent its speed or distance; any other
     * session follows its workout's format. A session with no sets is running when a treadmill sent readings.
     */
    internal fun sport(stored: StoredSession, recorded: RecordedSession): FitSport {
        val treadmill = recorded.readings.any { it.metrics.speedKmh != null || it.metrics.distanceMeters != null }
        val walksAndRuns = if (recorded.plannedSets.isEmpty()) treadmill else recorded.walksAndRunsOnly
        return FitSport.of(stored.format ?: WorkoutFormat.CIRCUIT, walksAndRuns, treadmill)
    }

    /**
     * The .FIT file of [stored], from its [events] and the [workout] version it followed; what the server's export uses.
     *
     * CLEANUP: #573 #568 the account export reads the engine's phase-index events of a synced session, which is all
     * sync carries until it sends the plan, the log and the readings; then it reads those like the phone.
     */
    fun file(stored: StoredSession, events: List<SessionEvent>, workout: Workout?, zone: TimeZone): SessionFitFile? {
        val sessionId = stored.record.id.value
        val timeline = sessionTimeline(stored, workout, compiler)
        val start = stored.record.startedAt
        val bytes = FitActivity.encode(
            events = events,
            timeline = timeline,
            workout = workout,
            sport = sport(stored, events, timeline, workout),
            serialNumber = sessionId.hashCode().toLong() and 0xFFFFFFFFL,
            utcOffsetSeconds = zone.offsetAt(start).totalSeconds,
        ) ?: return null
        return SessionFitFile(fileName(start, zone), bytes)
    }

    private fun fileName(start: Instant, zone: TimeZone): String {
        val local = start.toLocalDateTime(zone)
        val time = "${local.hour.toString().padStart(2, '0')}${local.minute.toString().padStart(2, '0')}"
        return "coach-poulpy-${local.date}-$time.fit"
    }

    private fun sport(stored: StoredSession, events: List<SessionEvent>, timeline: Timeline?, workout: Workout?): FitSport {
        val treadmill = events.any { it is SessionEvent.Sample && (it.metrics.speedKmh != null || it.metrics.distanceMeters != null) }
        val work = timeline?.phases.orEmpty().filterIsInstance<Phase.Work>()
        val walksAndRuns = if (timeline == null) treadmill else work.isNotEmpty() && work.all { it.exercise.isWalkOrRun(catalog) }
        return FitSport.of(stored.format ?: workout?.format ?: WorkoutFormat.CIRCUIT, walksAndRuns, treadmill)
    }
}

/** The plan a stored session followed, or null when its workout is no longer on the phone. CLEANUP: #573 #568 with the engine-event export above. */
internal fun sessionTimeline(session: StoredSession, workout: Workout?, compiler: TimelineCompiler): Timeline? = when {
    workout != null -> runCatching { compiler.compile(workout) }.getOrNull()
    session.record.source == SessionSource.DEVICE_ONLY -> TreadmillModule.freeRun
    session.record.workout == null -> compiler.compile(LiveModel.demoIntervals)
    else -> null
}

/**
 * The .FIT file of a finished session outside the phone, as the account's export builds it on the server: the session,
 * its events and the workout version it followed, with the exercises of [catalog]. Null when it never started.
 */
fun sessionFitFile(stored: StoredSession, events: List<SessionEvent>, workout: Workout?, catalog: Catalog, zone: TimeZone): SessionFitFile? =
    SessionFitExport(TimelineCompiler(), catalog).file(stored, events, workout, zone)
