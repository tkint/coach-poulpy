package ch.coachpoulpy.server.accounts

import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionChange
import ch.coachpoulpy.core.model.SessionDeletedChange
import ch.coachpoulpy.core.model.SessionLogChange
import ch.coachpoulpy.core.model.SessionLogFormat
import ch.coachpoulpy.core.model.SessionPlanFormat
import ch.coachpoulpy.core.model.SessionReadingsChange
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.StoredLogEvent
import ch.coachpoulpy.core.model.SyncChange
import ch.coachpoulpy.core.model.SyncedLogEvent
import ch.coachpoulpy.core.model.SyncedPlan
import ch.coachpoulpy.core.model.SyncedReading
import ch.coachpoulpy.data.local.StoredSession
import ch.coachpoulpy.server.sync.Sync
import ch.coachpoulpy.shared.sessionFitFile
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.datetime.TimeZone
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Export my data (docs/accounts.md): one .zip of everything that follows the account. `coach-poulpy.json` holds every change
 * the account stores, as sync pulls them; `sessions/` holds each finished session as a .FIT file for Garmin Connect or Strava.
 */
class AccountExport(private val sync: Sync) {
    fun zip(account: UUID): ByteArray {
        val changes = allChanges(account)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_NAME))
            zip.write(pretty.encodeToString(JsonObject.serializer(), document(changes)).toByteArray())
            zip.closeEntry()
            val used = mutableSetOf<String>()
            fitFiles(changes).forEach { (name, bytes) ->
                val unique = generateSequence(name) { it.removeSuffix(".fit") + "-2.fit" }.first { used.add(it) }
                zip.putNextEntry(ZipEntry("sessions/$unique"))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun allChanges(account: UUID): List<SyncChange> = buildList {
        var after = 0L
        do {
            val page = sync.pull(account, after, PAGE)
            addAll(page.changes)
            after = page.cursor.toLong()
        } while (page.more)
    }

    private fun document(changes: List<SyncChange>) = JsonObject(
        mapOf(
            "format" to JsonPrimitive("coach-poulpy-export"),
            "version" to JsonPrimitive(1),
            "changes" to pretty.encodeToJsonElement(ListSerializer(SyncChange.serializer()), changes),
        ),
    )

    /**
     * Each finished session still in the account, as its .FIT file name and bytes, oldest first. A session with no
     * plan, such as one an old app sent only phase events of, has no .FIT file; it is still in the JSON.
     */
    private fun fitFiles(changes: List<SyncChange>): List<Pair<String, ByteArray>> {
        val sessions = linkedMapOf<String, SessionChange>()
        val plans = mutableMapOf<String, SyncedPlan>()
        val logs = mutableMapOf<String, MutableMap<Long, SyncedLogEvent>>()
        val readings = mutableMapOf<String, MutableMap<Long, SyncedReading>>()
        val deleted = mutableSetOf<String>()
        changes.forEach { change ->
            when (change) {
                is SessionChange -> {
                    sessions[change.id.value] = change
                    // A header without a plan leaves the plan already stored as it is.
                    change.plan?.let { plans[change.id.value] = it }
                }
                is SessionLogChange -> change.events.associateByTo(logs.getOrPut(change.sessionId.value) { mutableMapOf() }) { it.seq }
                is SessionReadingsChange -> change.readings.associateByTo(readings.getOrPut(change.sessionId.value) { mutableMapOf() }) { it.seq }
                is SessionDeletedChange -> deleted += change.sessionId.value
                else -> Unit
            }
        }
        return sessions.values.filter { it.endedAt != null && it.id.value !in deleted }.sortedBy { it.startedAt }.mapNotNull { session ->
            val id = session.id.value
            val plan = plans[id]?.let { runCatching { SessionPlanFormat.decode(it.version, it.content.toString()) }.getOrNull() } ?: return@mapNotNull null
            val log = logs[id].orEmpty().values.sortedBy { it.seq }.mapNotNull {
                runCatching { SessionLogFormat.decode(StoredLogEvent(it.kind, it.version, it.payload.toString())) }.getOrNull()
            }
            val taken = readings[id].orEmpty().values.sortedBy { it.seq }.map { it.reading() }
            val stored = StoredSession(SessionRecord(session.id, session.source, session.startedAt, session.endedAt, session.workout), session.title, session.format, totals = null)
            sessionFitFile(stored, plan, log, taken, TimeZone.UTC)?.let { it.fileName to it.bytes }
        }
    }

    private fun SyncedReading.reading() = Reading(
        at = at,
        elapsed = elapsedMs.milliseconds,
        occurrence = occurrence?.let(::OccurrenceId),
        metrics = DeviceMetrics(
            speedKmh = speedKmh,
            inclinePercent = inclinePercent,
            distanceMeters = distanceMeters,
            heartRateBpm = heartRateBpm,
            energyKcal = energyKcal,
            powerWatts = powerWatts,
            elevationGainMeters = elevationGainMeters,
            machineElapsed = machineElapsedMs?.milliseconds,
            cadenceSpm = cadenceSpm,
        ),
    )

    companion object {
        const val JSON_NAME = "coach-poulpy.json"
        private const val PAGE = 500
        private val pretty = Json { prettyPrint = true }
    }
}
