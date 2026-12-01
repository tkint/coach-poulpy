package ch.coachpoulpy.data.local

import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Load
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionChange
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionLogChange
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SessionPlanFormat
import ch.coachpoulpy.core.model.SessionReadingsChange
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.SyncChange
import ch.coachpoulpy.core.model.SyncPage
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A session's plan, log and readings going from the phone that recorded it to the account's other phones (ADR 0035). */
class SessionLogSyncTest {
    private val t0 = Instant.fromEpochSeconds(1_700_000_000)
    private val curls = Workout(
        WorkoutId("w1"), 1, "Curls", WorkoutFormat.SETS,
        listOf(
            Part(
                PartId("work"), PartKind.WORK,
                listOf(Step.ExerciseStep(StepId("curl"), ExerciseSlug("biceps-curl"), Prescription(List(2) { SetPrescription(Target.Reps(8), Load.Kilograms(10.0), restAfter = 60.seconds) }))),
            ),
        ),
    )
    private val plan = SessionPlan.of(curls, emptyMap())
    private val sets = plan.items().filterIsInstance<PlannedSetAt>()

    private fun signedIn() = LocalStore(DriverFactory()).apply { startRecordingChanges(emptyMap()) }

    /** Records a session of two sets, the first with 7 reps against 8, and a batch of two readings. */
    private fun LocalStore.recordCurls() {
        startSession(SessionRecord(SessionId("s1"), SessionSource.GUIDED, startedAt = t0), title = "Curls")
        saveSessionPlan("s1", plan)
        appendLogEvent("s1", SessionLogEvent.Started(t0))
        appendLogEvent("s1", SessionLogEvent.SetDone(t0 + 40.seconds, 40.seconds, sets[0].id, SetValues(reps = 7, load = Load.Kilograms(10.0))))
        appendReadings("s1", listOf(Reading(t0 + 1.seconds, 1.seconds, DeviceMetrics(heartRateBpm = 110)), Reading(t0 + 2.seconds, 2.seconds, DeviceMetrics(heartRateBpm = 112, machineElapsed = 2.seconds), OccurrenceId("x"))))
        appendLogEvent("s1", SessionLogEvent.SetDone(t0 + 2.minutes, 2.minutes, sets[1].id, SetValues(reps = 8, load = Load.Kilograms(10.0))))
        appendLogEvent("s1", SessionLogEvent.Finished(t0 + 3.minutes, 3.minutes))
        finishSession("s1", t0 + 3.minutes)
    }

    /** What a push sends, as the server reads it from JSON. */
    private fun LocalStore.pushed(): List<SyncChange> {
        val wire = Json.encodeToString(ListSerializer(SyncChange.serializer()), outbox(1000).map { it.change })
        return Json.decodeFromString(ListSerializer(SyncChange.serializer()), wire)
    }

    private fun LocalStore.pull(changes: List<SyncChange>) = applyPulled(SyncPage(changes, "1", more = false), forkName = { it.name }, setting = {})

    private fun LocalStore.kept(id: String) = Triple(sessionPlan(id), logEvents(id), readings(id))

    @Test
    fun theLogAndReadingsGoToTheOutboxAsTheyAreWritten() {
        val phone = signedIn()
        phone.recordCurls()

        val changes = phone.pushed()
        // The header comes first, again with the plan once it is kept, and again when the session ends.
        assertEquals(listOf(null, plan), changes.filterIsInstance<SessionChange>().take(2).map { header -> header.plan?.let { SessionPlanFormat.decode(it.version, it.content.toString()) } })
        assertEquals(listOf(0L, 1L, 2L, 3L), changes.filterIsInstance<SessionLogChange>().flatMap { it.events }.map { it.seq })
        assertEquals(listOf(listOf(0L, 1L)), changes.filterIsInstance<SessionReadingsChange>().map { batch -> batch.readings.map { it.seq } })
        assertEquals("setDone", changes.filterIsInstance<SessionLogChange>()[1].events.single().kind)
    }

    @Test
    fun aSessionRecordedOnOnePhoneShowsInFullOnAnother() {
        val phone = signedIn()
        phone.recordCurls()
        val other = signedIn()

        other.pull(phone.pushed())

        assertEquals(phone.kept("s1"), other.kept("s1"))
        val done = other.db.sessionLogQueries.setsDone("s1").executeAsList()
        assertEquals(listOf(7L, 8L), done.map { it.done_reps })
        assertEquals(listOf(8L, 8L), done.map { it.target_reps })
        assertEquals("Curls", other.finishedSession("s1")?.title)
        // Nothing pulled goes back to the outbox.
        assertEquals(emptyList(), other.outbox(1000))
    }

    @Test
    fun applyingTheSameChangesTwiceChangesNothing() {
        val phone = signedIn()
        phone.recordCurls()
        val other = LocalStore(DriverFactory())
        other.pull(phone.pushed())
        val once = other.kept("s1") to other.db.sessionLogQueries.setsDone("s1").executeAsList()

        other.pull(phone.pushed())

        assertEquals(once, other.kept("s1") to other.db.sessionLogQueries.setsDone("s1").executeAsList())
    }

    @Test
    fun theLogCanArriveBeforeThePlanAndStillShowsInFull() {
        val phone = signedIn()
        phone.recordCurls()
        val changes = phone.pushed()
        val other = LocalStore(DriverFactory())

        // A header without its plan first, then the log, then the header with the plan.
        other.pull(changes.filter { it !is SessionChange || it.plan == null })
        assertEquals(emptyList(), other.db.sessionLogQueries.setsDone("s1").executeAsList())
        other.pull(changes.filter { it is SessionChange && it.plan != null })

        assertEquals(listOf(7L, 8L), other.db.sessionLogQueries.setsDone("s1").executeAsList().map { it.done_reps })
    }

    @Test
    fun aHeaderWithoutAPlanLeavesThePlanKept() {
        val phone = signedIn()
        phone.recordCurls()
        val other = LocalStore(DriverFactory())
        val changes = phone.pushed()
        other.pull(changes)

        other.pull(listOf(changes.filterIsInstance<SessionChange>().last().copy(plan = null, title = "Renamed")))

        assertEquals(plan, other.sessionPlan("s1"))
        assertEquals("Renamed", other.finishedSession("s1")?.title)
    }

    @Test
    fun signingInSendsEverySessionsPlanLogAndReadings() {
        val guest = LocalStore(DriverFactory())
        guest.recordCurls()

        guest.startRecordingChanges(emptyMap())
        val other = LocalStore(DriverFactory())
        other.pull(guest.pushed())

        assertNotNull(guest.pushed().filterIsInstance<SessionChange>().single().plan)
        assertEquals(guest.kept("s1"), other.kept("s1"))
    }
}
