package ch.coachpoulpy.data.local

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import ch.coachpoulpy.core.engine.SessionDone
import ch.coachpoulpy.core.engine.SessionProgress
import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.GroupKind
import ch.coachpoulpy.core.model.Load
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.PlannedExercise
import ch.coachpoulpy.core.model.PlannedRestAt
import ch.coachpoulpy.core.model.PlannedSet
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionCheckpoint
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.data.local.db.CoachPoulpyDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SessionLogStoreTest {
    private val t0 = Instant.fromEpochSeconds(1_700_000_000)

    private val arms = Workout(
        id = WorkoutId("arms"),
        version = 1,
        name = "Arms",
        format = WorkoutFormat.SETS,
        parts = listOf(
            Part(
                PartId("work"),
                PartKind.WORK,
                listOf(
                    Step.ExerciseStep(
                        StepId("curl"),
                        ExerciseSlug("biceps-curl"),
                        Prescription(List(3) { SetPrescription(Target.Reps(10), Load.Kilograms(8.0), restAfter = 60.seconds) }),
                    ),
                    Step.Group(
                        StepId("superset"),
                        GroupKind.SUPERSET,
                        rounds = 2,
                        children = listOf(Step.ExerciseStep(StepId("dip"), ExerciseSlug("bench-dip"), Prescription(listOf(SetPrescription(Target.Time(30.seconds)))))),
                        restBetweenRounds = 90.seconds,
                    ),
                ),
            ),
        ),
    )

    private fun started(store: LocalStore, plan: SessionPlan, id: String = "s1") {
        store.startSession(SessionRecord(SessionId(id), SessionSource.GUIDED, startedAt = t0))
        store.saveSessionPlan(id, plan)
    }

    private fun at(elapsed: Duration) = t0 + elapsed

    @Test
    fun replayingTheLogRebuildsTheDerivedTablesExactly() {
        val store = LocalStore(DriverFactory())
        val plan = SessionPlan.of(arms, emptyMap())
        started(store, plan)
        val sets = plan.items().filterIsInstance<PlannedSetAt>()
        val rest = plan.items().filterIsInstance<PlannedRestAt>().first()
        listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.SetDone(at(40.seconds), 40.seconds, sets[0].id, SetValues(reps = 7, load = Load.Kilograms(8.0))),
            SessionLogEvent.RestStarted(at(40.seconds), 40.seconds, rest.id),
            SessionLogEvent.RestAdjusted(at(50.seconds), 50.seconds, rest.id, 15.seconds),
            SessionLogEvent.Paused(at(60.seconds), 60.seconds),
            SessionLogEvent.Resumed(at(80.seconds), 80.seconds),
            SessionLogEvent.RestEnded(at(2.minutes), 2.minutes, rest.id),
            SessionLogEvent.SetEndedEarly(at(150.seconds), 150.seconds, sets[1].id, SetValues(reps = 5)),
            SessionLogEvent.StepSkipped(at(160.seconds), 160.seconds, sets[0].step.id),
            SessionLogEvent.StepAdded(
                at(170.seconds), 170.seconds, OccurrenceId("extra"), PlannedExercise(ExerciseSlug("plank")),
                listOf(PlannedSet(OccurrenceId("extra.1"), Target.Time(30.seconds))), after = sets[0].step.id,
            ),
            SessionLogEvent.SetDone(at(200.seconds), 200.seconds, OccurrenceId("extra.1"), SetValues(duration = 30.seconds)),
            SessionLogEvent.SetDone(at(230.seconds), 230.seconds, sets[3].id, SetValues(duration = 30.seconds)),
            SessionLogEvent.Finished(at(4.minutes), 4.minutes),
        ).forEach { store.appendLogEvent("s1", it) }
        val queries = store.db.sessionLogQueries
        val written = Triple(queries.setsDone("s1").executeAsList(), queries.stepsDone("s1").executeAsList(), queries.restsDone("s1").executeAsList())

        store.rebuildSessionDone("s1")

        val rebuilt = Triple(queries.setsDone("s1").executeAsList(), queries.stepsDone("s1").executeAsList(), queries.restsDone("s1").executeAsList())
        assertEquals(written, rebuilt)
        assertEquals(listOf("DONE", "ENDED_EARLY", "SKIPPED", "DONE", "DONE"), written.first.map { it.status })
        assertEquals(7L, written.first[0].done_reps)
        assertEquals(10L, written.first[0].target_reps)
        assertEquals(8.0, written.first[0].done_load_kg)
        assertEquals(listOf("PARTLY_DONE", "DONE", "DONE"), written.second.map { it.status })
        assertEquals(listOf(0L, 1L, 0L), written.second.map { it.added })
        assertEquals(60_000L, written.third.single().active_ms)
        assertEquals(SessionDone.of(plan, store.logEvents("s1")).sets.map { it.set.value }, written.first.map { it.occurrence_id })
    }

    @Test
    fun aKilledSessionResumesFromItsLogAndCheckpointAtTheSameSecond() {
        val store = LocalStore(DriverFactory())
        val plan = SessionPlan.of(arms, emptyMap())
        started(store, plan)
        val sets = plan.items().filterIsInstance<PlannedSetAt>()
        store.appendLogEvent("s1", SessionLogEvent.Started(t0))
        store.appendLogEvent("s1", SessionLogEvent.SetDone(at(30.seconds), 30.seconds, sets[0].id, SetValues(reps = 10)))
        store.appendLogEvent("s1", SessionLogEvent.SetDone(at(60.seconds), 60.seconds, sets[1].id, SetValues(reps = 10)))
        store.appendLogEvent("s1", SessionLogEvent.SetDone(at(90.seconds), 90.seconds, sets[2].id, SetValues(reps = 10)))
        // The app's own checkpoints while the 30-second dip runs, then it is killed 17 s in; a late write is ignored.
        store.saveCheckpoint("s1", SessionCheckpoint(at(100.seconds), 100.seconds))
        store.saveCheckpoint("s1", SessionCheckpoint(at(107.seconds), 107.seconds))
        store.saveCheckpoint("s1", SessionCheckpoint(at(103.seconds), 103.seconds))

        // The app opens again: everything comes from the database.
        val checkpoint = store.checkpoint("s1")!!
        val interrupted = SessionDone.interruption(store.logEvents("s1"), checkpoint)!!
        store.appendLogEvent("s1", interrupted)
        val progress = SessionDone.progress(store.sessionPlan("s1")!!, store.logEvents("s1"), checkpoint.elapsed)

        assertEquals(SessionCheckpoint(at(107.seconds), 107.seconds), checkpoint)
        assertEquals(SessionProgress.Status.INTERRUPTED, progress.status)
        assertEquals(sets[3].id, progress.current)
        assertEquals(17.seconds, progress.currentElapsed)
        assertEquals(13.seconds, progress.currentRemaining)
    }

    @Test
    fun readingsComeBackWithAllTheirValues() {
        val store = LocalStore(DriverFactory())
        started(store, SessionPlan())
        val readings = listOf(
            Reading(t0, 1.seconds, DeviceMetrics(speedKmh = 6.2, inclinePercent = 1.0, distanceMeters = 12.0, heartRateBpm = 120, machineElapsed = 61.seconds)),
            Reading(t0 + 1.seconds, 2.seconds, DeviceMetrics(heartRateBpm = 121, cadenceSpm = 150, energyKcal = 3, powerWatts = 80, elevationGainMeters = 0.5), OccurrenceId("o1")),
        )

        store.appendReadings("s1", readings.take(1))
        store.appendReadings("s1", readings.drop(1))

        assertEquals(readings, store.readings("s1"))
    }

    @Test
    fun deletingASessionDeletesItsPlanLogAndReadings() {
        val store = LocalStore(DriverFactory())
        val plan = SessionPlan.of(arms, emptyMap())
        started(store, plan)
        store.appendLogEvent("s1", SessionLogEvent.Started(t0))
        store.appendLogEvent("s1", SessionLogEvent.SetDone(at(30.seconds), 30.seconds, plan.items().first().id, SetValues(reps = 10)))
        store.appendReadings("s1", listOf(Reading(t0, 1.seconds, DeviceMetrics(heartRateBpm = 100))))

        store.deleteSession("s1")

        assertNull(store.sessionPlan("s1"))
        assertNull(store.checkpoint("s1"))
        assertEquals(emptyList(), store.logEvents("s1"))
        assertEquals(emptyList(), store.readings("s1"))
        assertEquals(emptyList(), store.db.sessionLogQueries.setsDone("s1").executeAsList())
    }

    @Test
    fun aPhoneOnThePreviousSchemaKeepsItsSessionsAndGainsTheNewTables() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        driver.execute(null, "CREATE TABLE execution (id TEXT NOT NULL PRIMARY KEY, source TEXT NOT NULL, workout_id TEXT, workout_version INTEGER, started_at INTEGER NOT NULL, ended_at INTEGER)", 0)
        driver.execute(null, "CREATE TABLE execution_event (execution_id TEXT NOT NULL REFERENCES execution(id) ON DELETE CASCADE, seq INTEGER NOT NULL, at INTEGER NOT NULL, payload TEXT NOT NULL, PRIMARY KEY (execution_id, seq))", 0)
        driver.execute(null, "CREATE TABLE workout_version (id TEXT NOT NULL, version INTEGER NOT NULL, type TEXT NOT NULL, name TEXT NOT NULL, content TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY (id, version))", 0)
        CoachPoulpyDatabase.Schema.migrate(driver, oldVersion = 1, newVersion = 11)
        driver.execute(null, "INSERT INTO session(id, source, started_at, ended_at) VALUES ('old', 'GUIDED', 1700000000000, 1700000600000)", 0)
        driver.execute(null, "INSERT INTO session_event VALUES ('old', 0, 1700000000000, '{\"type\":\"started\",\"at\":\"2023-11-14T22:13:20Z\"}')", 0)

        CoachPoulpyDatabase.Schema.migrate(driver, oldVersion = 11, newVersion = CoachPoulpyDatabase.Schema.version)

        val db = CoachPoulpyDatabase(driver)
        assertEquals("old", db.sessionQueries.finished().executeAsOne().id)
        assertEquals(1, db.sessionQueries.events("old").executeAsList().size)
        assertNull(db.sessionLogQueries.plan("old").executeAsOneOrNull())
        db.sessionLogQueries.insertPlan("old", 1, "{}")
        assertEquals(1L, db.sessionLogQueries.plan("old").executeAsOne().format_version)
    }
}
