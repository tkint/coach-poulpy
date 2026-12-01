package ch.coachpoulpy.shared

import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.local.StoredSession
import ch.coachpoulpy.export.fit.FitActivity
import ch.coachpoulpy.export.fit.FitSport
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
internal object SessionFitExport {
    /** The .FIT file of a session the phone kept; null when it never started or has no plan. */
    fun file(store: LocalStore, sessionId: String, zone: TimeZone): SessionFitFile? {
        val recorded = store.recordedSession(sessionId) ?: return null
        val stored = (store.finishedSession(sessionId) ?: return null).named(recorded)
        return file(stored, recorded, zone)
    }

    /** The .FIT file of [stored], whose plan, log and readings are [recorded]; null when it never started. */
    fun file(stored: StoredSession, recorded: RecordedSession, zone: TimeZone): SessionFitFile? {
        val sessionId = stored.record.id.value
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

    private fun fileName(start: Instant, zone: TimeZone): String {
        val local = start.toLocalDateTime(zone)
        val time = "${local.hour.toString().padStart(2, '0')}${local.minute.toString().padStart(2, '0')}"
        return "coach-poulpy-${local.date}-$time.fit"
    }
}

/**
 * The .FIT file of a finished session outside the phone, as the account's export builds it on the server: the session
 * with the plan, log and readings the account kept (ADR 0035). Null when it never started.
 */
fun sessionFitFile(stored: StoredSession, plan: SessionPlan, log: List<SessionLogEvent>, readings: List<Reading>, zone: TimeZone): SessionFitFile? =
    SessionFitExport.file(stored, RecordedSession(plan, log, readings), zone)
