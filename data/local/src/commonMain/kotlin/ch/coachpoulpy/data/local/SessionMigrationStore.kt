package ch.coachpoulpy.data.local

import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionCheckpoint
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionLogChange
import ch.coachpoulpy.core.model.SyncedLogEvent
import kotlinx.serialization.json.jsonObject
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionLogFormat
import ch.coachpoulpy.core.model.SessionPlan

// Moving sessions recorded before ADR 0035 onto the plan, log and readings (#572). The old phase events stay where
// they are: the engine still writes them, and the old-format reader (CLEANUP: #568) reads them until it is removed.

/** Sessions with no plan yet: every one recorded before ADR 0035, oldest first, finished or left open. */
fun LocalStore.unmigratedSessions(): List<StoredSession> =
    db.sessionMigrationQueries.unmigrated().executeAsList().map {
        storedSession(it.id, it.source, it.started_at, it.ended_at, it.workout_id, it.workout_version, it.title, it.workout_type, it.summary)
    }

/**
 * Gives an old session its [plan], [log] and [readings] at once, with its checkpoint at the last event, and writes its
 * derived tables once. All or nothing, and nothing when the session has a plan already. Returns whether it wrote.
 *
 * The plan, log and readings go to the sync outbox like a live session's. Every phone gives the same occurrence ids
 * to the same old session, so a session migrated on two phones is the same data twice.
 */
fun LocalStore.importSessionLog(sessionId: String, plan: SessionPlan, log: List<SessionLogEvent>, readings: List<Reading>): Boolean = db.transactionWithResult {
    if (sessionPlan(sessionId) != null) return@transactionWithResult false
    saveSessionPlan(sessionId, plan)
    val synced = log.mapIndexed { seq, event ->
        val stored = SessionLogFormat.encode(event)
        db.sessionLogQueries.appendLog(sessionId, stored.kind, stored.version.toLong(), event.at.toEpochMilliseconds(), event.elapsed.inWholeMilliseconds, stored.payload)
        SyncedLogEvent(seq.toLong(), stored.kind, stored.version, event.at, event.elapsed.inWholeMilliseconds, json.parseToJsonElement(stored.payload).jsonObject)
    }
    if (synced.isNotEmpty()) record { SessionLogChange(SessionId(sessionId), synced) }
    log.lastOrNull()?.let { saveCheckpoint(sessionId, SessionCheckpoint(it.at, it.elapsed)) }
    appendReadings(sessionId, readings)
    rebuildSessionDone(sessionId)
    true
}
