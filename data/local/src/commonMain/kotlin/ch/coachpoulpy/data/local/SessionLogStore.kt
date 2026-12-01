package ch.coachpoulpy.data.local

import ch.coachpoulpy.core.engine.RestDone
import ch.coachpoulpy.core.engine.SessionDone
import ch.coachpoulpy.core.engine.SetDone
import ch.coachpoulpy.core.engine.StepDone
import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.Load
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.PlannedSet
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionCheckpoint
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionLogChange
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionLogFormat
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SessionPlanFormat
import ch.coachpoulpy.core.model.SessionReadingsChange
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.SyncChange
import ch.coachpoulpy.core.model.SyncedLogEvent
import ch.coachpoulpy.core.model.SyncedPlan
import ch.coachpoulpy.core.model.SyncedReading
import ch.coachpoulpy.core.model.StoredLogEvent
import ch.coachpoulpy.core.model.Target
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

// A session's plan, log, checkpoint, readings and the tables derived from its log (ADR 0035). While the phone is
// signed in, the plan goes to the outbox with the session's header, and each log entry and batch of readings as its
// own change; the checkpoint stays on the phone.

/** Keeps the plan a session follows, made when it starts. */
fun LocalStore.saveSessionPlan(sessionId: String, plan: SessionPlan) = db.transaction {
    val (version, content) = SessionPlanFormat.encode(plan)
    db.sessionLogQueries.insertPlan(sessionId, version.toLong(), content)
    recordHeader(sessionId)
}

/** The plan a session keeps, or null for a session recorded before ADR 0035 that is not migrated yet. */
fun LocalStore.sessionPlan(sessionId: String): SessionPlan? =
    db.sessionLogQueries.plan(sessionId).executeAsOneOrNull()?.let { SessionPlanFormat.decode(it.format_version.toInt(), it.content) }

/**
 * Appends [event] to the session's log at once, so a killed app can replay it. In the same transaction it moves the
 * checkpoint up to the event and writes the derived tables again from the log.
 */
fun LocalStore.appendLogEvent(sessionId: String, event: SessionLogEvent) = db.transaction {
    val stored = SessionLogFormat.encode(event)
    db.sessionLogQueries.appendLog(sessionId, stored.kind, stored.version.toLong(), event.at.toEpochMilliseconds(), event.elapsed.inWholeMilliseconds, stored.payload)
    saveCheckpoint(sessionId, SessionCheckpoint(event.at, event.elapsed))
    rebuildSessionDone(sessionId)
    record {
        val seq = db.sessionLogQueries.lastLogSeq(sessionId).executeAsOne()
        SessionLogChange(SessionId(sessionId), listOf(SyncedLogEvent(seq, stored.kind, stored.version, event.at, event.elapsed.inWholeMilliseconds, json.parseToJsonElement(stored.payload).jsonObject)))
    }
}

/** The session's log, in the order it was written. */
fun LocalStore.logEvents(sessionId: String): List<SessionLogEvent> =
    db.sessionLogQueries.log(sessionId).executeAsList().map { SessionLogFormat.decode(StoredLogEvent(it.kind, it.version.toInt(), it.payload)) }

/** Written by the app every few seconds while a session runs; never moves back. */
fun LocalStore.saveCheckpoint(sessionId: String, checkpoint: SessionCheckpoint) =
    db.sessionLogQueries.saveCheckpoint(sessionId, checkpoint.at.toEpochMilliseconds(), checkpoint.elapsed.inWholeMilliseconds)

fun LocalStore.checkpoint(sessionId: String): SessionCheckpoint? =
    db.sessionLogQueries.checkpoint(sessionId).executeAsOneOrNull()?.let {
        SessionCheckpoint(Instant.fromEpochMilliseconds(it.at), it.elapsed_ms.milliseconds)
    }

/** Appends a batch of readings at once; the batch goes to the outbox as one change. */
fun LocalStore.appendReadings(sessionId: String, readings: List<Reading>) = db.transaction {
    if (readings.isEmpty()) return@transaction
    readings.forEach { reading ->
        val m = reading.metrics
        db.sessionLogQueries.appendReading(
            sessionId = sessionId,
            at = reading.at.toEpochMilliseconds(),
            elapsedMs = reading.elapsed.inWholeMilliseconds,
            occurrenceId = reading.occurrence?.value,
            speedKmh = m.speedKmh,
            inclinePercent = m.inclinePercent,
            distanceM = m.distanceMeters,
            heartRateBpm = m.heartRateBpm?.toLong(),
            energyKcal = m.energyKcal?.toLong(),
            powerWatts = m.powerWatts?.toLong(),
            elevationGainM = m.elevationGainMeters,
            machineElapsedMs = m.machineElapsed?.inWholeMilliseconds,
            cadenceSpm = m.cadenceSpm?.toLong(),
        )
    }
    record {
        val last = db.sessionLogQueries.lastReadingSeq(sessionId).executeAsOne()
        SessionReadingsChange(SessionId(sessionId), readings.mapIndexed { i, reading -> reading.synced(last - readings.size + 1 + i) })
    }
}

fun LocalStore.readings(sessionId: String): List<Reading> =
    db.sessionLogQueries.readings(sessionId).executeAsList().map {
        Reading(
            at = Instant.fromEpochMilliseconds(it.at),
            elapsed = it.elapsed_ms.milliseconds,
            occurrence = it.occurrence_id?.let(::OccurrenceId),
            metrics = DeviceMetrics(
                speedKmh = it.speed_kmh,
                inclinePercent = it.incline_percent,
                distanceMeters = it.distance_m,
                heartRateBpm = it.heart_rate_bpm?.toInt(),
                energyKcal = it.energy_kcal?.toInt(),
                powerWatts = it.power_watts?.toInt(),
                elevationGainMeters = it.elevation_gain_m,
                machineElapsed = it.machine_elapsed_ms?.milliseconds,
                cadenceSpm = it.cadence_spm?.toInt(),
            ),
        )
    }

/**
 * Writes the session's derived tables again from its plan and log, for example when a new statistic needs a value they
 * did not hold. A session with no plan has none.
 */
fun LocalStore.rebuildSessionDone(sessionId: String) = db.transaction {
    db.sessionLogQueries.deleteDone(sessionId)
    val plan = sessionPlan(sessionId) ?: return@transaction
    val done = SessionDone.of(plan, logEvents(sessionId))
    done.sets.forEach { db.sessionLogQueries.insertSetDone(setRow(sessionId, it)) }
    done.steps.forEach { db.sessionLogQueries.insertStepDone(stepRow(sessionId, it)) }
    done.rests.forEach { db.sessionLogQueries.insertRestDone(restRow(sessionId, it)) }
}

private fun LocalStore.setRow(sessionId: String, set: SetDone): Session_set_done {
    val target = set.planned.target
    return Session_set_done(
        session_id = sessionId,
        occurrence_id = set.set.value,
        step_occurrence_id = set.step.value,
        position = set.position.toLong(),
        part = set.part.name,
        round = set.round?.toLong(),
        set_index = set.index.toLong(),
        exercise_slug = set.exercise.value,
        status = set.status.name,
        target_kind = target.kind(),
        target_reps = (target as? Target.Reps)?.count?.toLong(),
        target_ms = when (target) {
            is Target.Time -> target.duration.inWholeMilliseconds
            is Target.Hold -> target.duration.inWholeMilliseconds
            else -> null
        },
        target_distance_m = (target as? Target.Distance)?.meters,
        target_load_kg = (set.planned.load as? Load.Kilograms)?.kg,
        planned = json.encodeToString(PlannedSet.serializer(), set.planned),
        done_reps = set.done?.reps?.toLong(),
        done_ms = set.done?.duration?.inWholeMilliseconds,
        done_distance_m = set.done?.distanceMeters,
        done_load_kg = (set.done?.load as? Load.Kilograms)?.kg,
        done_side = set.done?.side?.name,
        done = set.done?.let { json.encodeToString(SetValues.serializer(), it) },
        started_at = set.startedAt.toEpochMilliseconds(),
        ended_at = set.endedAt.toEpochMilliseconds(),
        active_ms = set.active.inWholeMilliseconds,
    )
}

private fun stepRow(sessionId: String, step: StepDone) = Session_step_done(
    session_id = sessionId,
    occurrence_id = step.step.value,
    position = step.position.toLong(),
    part = step.part.name,
    round = step.round?.toLong(),
    exercise_slug = step.exercise.value,
    added = if (step.added) 1 else 0,
    status = step.status.name,
    sets_planned = step.setsPlanned.toLong(),
    sets_done = step.setsDone.toLong(),
    started_at = step.startedAt.toEpochMilliseconds(),
    ended_at = step.endedAt.toEpochMilliseconds(),
    active_ms = step.active.inWholeMilliseconds,
)

private fun restRow(sessionId: String, rest: RestDone) = Session_rest_done(
    session_id = sessionId,
    occurrence_id = rest.rest.value,
    position = rest.position.toLong(),
    part = rest.part?.name,
    follows_occurrence_id = rest.follows?.value,
    planned_ms = rest.planned?.inWholeMilliseconds,
    adjusted_by_ms = rest.adjustedBy.inWholeMilliseconds,
    started_at = rest.startedAt.toEpochMilliseconds(),
    ended_at = rest.endedAt.toEpochMilliseconds(),
    active_ms = rest.active.inWholeMilliseconds,
)

/** The target's kind as its JSON names it. */
private fun Target.kind(): String = when (this) {
    is Target.Reps -> "reps"
    is Target.Time -> "duration"
    is Target.Distance -> "distance"
    is Target.Hold -> "hold"
    Target.Open -> "open"
}

// Sync (docs/accounts.md, Sync): what the outbox gets when the phone signs in, and what a pull brings.

/** The session's log and readings as changes of at most [perChange] entries each, for the outbox filled at sign-in. */
internal fun LocalStore.sessionLogChanges(sessionId: String, perChange: Int): List<SyncChange> {
    val id = SessionId(sessionId)
    val log = db.sessionLogQueries.storedLog(sessionId).executeAsList().map {
        SyncedLogEvent(it.seq, it.kind, it.version.toInt(), Instant.fromEpochMilliseconds(it.at), it.elapsed_ms, json.parseToJsonElement(it.payload).jsonObject)
    }
    val readings = db.sessionLogQueries.readings(sessionId).executeAsList().map { it.synced() }
    return log.chunked(perChange).map { SessionLogChange(id, it) } + readings.chunked(perChange).map { SessionReadingsChange(id, it) }
}

/**
 * Keeps the plan another phone sent with a session's header. A header without one leaves the plan as it is; a plan
 * that differs from the one kept here replaces it, and the derived tables follow.
 */
internal fun LocalStore.applyPulledPlan(sessionId: String, plan: SyncedPlan?) {
    plan ?: return
    val content = json.encodeToString(JsonObject.serializer(), plan.content)
    val stored = db.sessionLogQueries.plan(sessionId).executeAsOneOrNull()
    if (stored != null && stored.format_version.toInt() == plan.version && json.parseToJsonElement(stored.content) == plan.content) return
    db.sessionLogQueries.insertPlan(sessionId, plan.version.toLong(), content)
    rebuildSessionDone(sessionId)
}

/** Adds the log entries another phone recorded; an entry already kept at the same place is left as it is. */
internal fun LocalStore.applyPulledLog(change: SessionLogChange) {
    val sessionId = change.sessionId.value
    change.events.forEach {
        val payload = json.encodeToString(JsonObject.serializer(), it.payload)
        db.sessionLogQueries.insertLogIfMissing(Session_log(sessionId, it.seq, it.kind, it.version.toLong(), it.at.toEpochMilliseconds(), it.elapsedMs, payload))
    }
    rebuildSessionDone(sessionId)
}

/** Adds the readings another phone recorded; a reading already kept at the same place is left as it is. */
internal fun LocalStore.applyPulledReadings(change: SessionReadingsChange) {
    val sessionId = change.sessionId.value
    change.readings.forEach {
        db.sessionLogQueries.insertReadingIfMissing(
            Session_reading(
                session_id = sessionId,
                seq = it.seq,
                at = it.at.toEpochMilliseconds(),
                elapsed_ms = it.elapsedMs,
                occurrence_id = it.occurrence,
                speed_kmh = it.speedKmh,
                incline_percent = it.inclinePercent,
                distance_m = it.distanceMeters,
                heart_rate_bpm = it.heartRateBpm?.toLong(),
                energy_kcal = it.energyKcal?.toLong(),
                power_watts = it.powerWatts?.toLong(),
                elevation_gain_m = it.elevationGainMeters,
                machine_elapsed_ms = it.machineElapsedMs,
                cadence_spm = it.cadenceSpm?.toLong(),
            ),
        )
    }
}

private fun Reading.synced(seq: Long) = SyncedReading(
    seq = seq,
    at = at,
    elapsedMs = elapsed.inWholeMilliseconds,
    occurrence = occurrence?.value,
    speedKmh = metrics.speedKmh,
    inclinePercent = metrics.inclinePercent,
    distanceMeters = metrics.distanceMeters,
    heartRateBpm = metrics.heartRateBpm,
    energyKcal = metrics.energyKcal,
    powerWatts = metrics.powerWatts,
    elevationGainMeters = metrics.elevationGainMeters,
    machineElapsedMs = metrics.machineElapsed?.inWholeMilliseconds,
    cadenceSpm = metrics.cadenceSpm,
)

private fun Session_reading.synced() = SyncedReading(
    seq = seq,
    at = Instant.fromEpochMilliseconds(at),
    elapsedMs = elapsed_ms,
    occurrence = occurrence_id,
    speedKmh = speed_kmh,
    inclinePercent = incline_percent,
    distanceMeters = distance_m,
    heartRateBpm = heart_rate_bpm?.toInt(),
    energyKcal = energy_kcal?.toInt(),
    powerWatts = power_watts?.toInt(),
    elevationGainMeters = elevation_gain_m,
    machineElapsedMs = machine_elapsed_ms,
    cadenceSpm = cadence_spm?.toInt(),
)
