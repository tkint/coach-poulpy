package ch.coachpoulpy.shared

import ch.coachpoulpy.core.engine.SessionDone
import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.engine.SetStatus
import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.core.model.WorkoutRef
import ch.coachpoulpy.core.stats.SessionTotals
import ch.coachpoulpy.data.local.DriverFactory
import ch.coachpoulpy.data.local.logEvents
import ch.coachpoulpy.data.local.readings
import ch.coachpoulpy.data.local.sessionPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Sessions recorded before ADR 0035, written as that build wrote them (phase events and nothing else), then migrated.
 * [SessionMigration] runs when the app opens, so each test writes its sessions after the graph is made and runs it.
 */
class SessionMigrationTest {
    private val graph = AppGraph(DriverFactory()).withSampleCatalog()
    private val store = graph.store
    private val start = Instant.parse("2023-11-13T08:00:00Z")
    private val migration = SessionMigration(store, graph.compiler) { graph.catalog }

    private val legs = Workout(
        id = WorkoutId("legs"),
        version = 2,
        name = "Legs",
        format = WorkoutFormat.SETS,
        parts = listOf(
            Part(
                PartId("work"),
                PartKind.WORK,
                listOf(
                    Step.ExerciseStep(StepId("squat"), ExerciseSlug("bodyweight-squat"), Prescription(List(2) { SetPrescription(Target.Reps(10), restAfter = 30.seconds) })),
                    Step.ExerciseStep(StepId("plank"), ExerciseSlug("plank"), Prescription(listOf(SetPrescription(Target.Hold(60.seconds))))),
                ),
            ),
        ),
    )

    /** A session as the old build left it: [events] after the start, ended at the last one unless [open]. */
    private fun old(id: String, source: SessionSource, workout: Workout?, title: String?, events: List<SessionEvent>, open: Boolean = false) {
        store.startSession(SessionRecord(SessionId(id), source, startedAt = start, workout = workout?.let { WorkoutRef(it.id, it.version) }), title, workout?.format)
        events.forEach { store.appendEvent(id, it) }
        if (!open) store.finishSession(id, events.last().at)
    }

    private fun completed(second: Int, index: Int) = SessionEvent.PhaseCompleted(start + second.seconds, index)

    @Test
    fun aSessionWhoseWorkoutIsStillHereGetsItsPlanAndItsEventsMoveOntoOccurrences() {
        store.saveWorkout(legs)
        old(
            "guided", SessionSource.GUIDED, legs, "Legs",
            listOf(
                SessionEvent.Started(start),
                completed(20, 0),
                completed(50, 1),
                SessionEvent.PhaseSkipped(start + 55.seconds, 2),
                // The plank is held for 40 of its 60 seconds, then ended.
                completed(95, 3),
                SessionEvent.Finished(start + 95.seconds),
            ),
        )

        assertEquals(1, migration.run(includeOpen = false))

        val plan = assertNotNull(store.sessionPlan("guided"))
        assertEquals(WorkoutRef(WorkoutId("legs"), 2), plan.workout)
        assertEquals("Legs", plan.name)
        val done = SessionDone.of(plan, store.logEvents("guided"))
        assertEquals(listOf(SetStatus.DONE, SetStatus.SKIPPED, SetStatus.ENDED_EARLY), done.sets.map { it.status })
        // The values done are the planned ones: nothing else was kept.
        assertEquals(10, done.sets.first().done?.reps)
        assertEquals(40.seconds, done.sets.last().done?.duration)
        assertEquals(1, done.rests.size)
        assertTrue(store.logEvents("guided").last() is SessionLogEvent.Finished)
        // The old events stay for the old-format reader.
        assertEquals(6, store.events("guided").size)
    }

    @Test
    fun aFreeRecordingIsRebuiltFromItsStepsWithItsExerciseFoundFromTheTitle() {
        val run = graph.catalog.exercises.first { it.slug == ExerciseSlug("run") }
        old(
            "free", SessionSource.DEVICE_ONLY, null, Labels("en").text(run.name),
            listOf(SessionEvent.Started(start), completed(300, 0), completed(480, 1), SessionEvent.Finished(start + 600.seconds)),
        )
        old(
            "unknown", SessionSource.DEVICE_ONLY, null, "Something that left the catalog",
            listOf(SessionEvent.Started(start), completed(60, 0), SessionEvent.Finished(start + 90.seconds)),
        )

        assertEquals(2, migration.run(includeOpen = false))

        val plan = assertNotNull(store.sessionPlan("free"))
        assertNull(plan.workout)
        assertTrue(plan.parts.isEmpty())
        val added = store.logEvents("free").filterIsInstance<SessionLogEvent.StepAdded>()
        assertEquals(listOf(ExerciseSlug("run"), ExerciseSlug("run")), added.map { it.exercise.slug })
        val done = SessionDone.of(plan, store.logEvents("free"))
        assertEquals(2, done.sets.size)
        assertEquals(300.seconds, done.sets.first().done?.duration)
        assertEquals(listOf(ExerciseSlug("walk")), store.logEvents("unknown").filterIsInstance<SessionLogEvent.StepAdded>().map { it.exercise.slug }.distinct())
    }

    @Test
    fun aSessionWhoseWorkoutIsGoneKeepsItsFiguresAndGetsAnEmptyPlan() {
        // Never saved: the workout is gone.
        old("gone", SessionSource.GUIDED, legs, "Legs", listOf(SessionEvent.Started(start), completed(20, 0), SessionEvent.Finished(start + 300.seconds)))
        store.saveDetails("gone", "Legs", WorkoutFormat.SETS, SessionTotals(active = 5.minutes, setsDone = 1, setsSkipped = 0, setsPlanned = 3))

        assertEquals(1, migration.run(includeOpen = false))

        val plan = assertNotNull(store.sessionPlan("gone"))
        assertTrue(plan.parts.isEmpty())
        assertEquals("Legs", plan.name)
        assertEquals(WorkoutRef(WorkoutId("legs"), 2), plan.workout)
        assertTrue(SessionDone.of(plan, store.logEvents("gone")).sets.isEmpty())
        assertEquals(5.minutes, store.finishedSession("gone")?.totals?.active)
        assertEquals(300.seconds, store.logEvents("gone").last().elapsed)
    }

    @Test
    fun readingsMoveToTheReadingsTableLinkedToTheirPhase() {
        val treadmill = Workout(
            WorkoutId("walk"), 1, "Walk", WorkoutFormat.SETS,
            listOf(Part(PartId("work"), PartKind.WORK, listOf(Step.ExerciseStep(StepId("walk"), ExerciseSlug("walk"), Prescription(listOf(SetPrescription(Target.Time(2.minutes)))))))),
        )
        store.saveWorkout(treadmill)
        old(
            "machine", SessionSource.LIVE_WORKOUT, treadmill, "Walk",
            listOf(
                SessionEvent.Started(start),
                SessionEvent.Sample(start + 10.seconds, DeviceMetrics(speedKmh = 5.0, heartRateBpm = 100)),
                SessionEvent.Sample(start + 20.seconds, DeviceMetrics(speedKmh = 5.5, distanceMeters = 25.0)),
                completed(120, 0),
                SessionEvent.Finished(start + 120.seconds),
            ),
        )

        migration.run(includeOpen = false)

        val readings = store.readings("machine")
        assertEquals(listOf(5.0, 5.5), readings.map { it.metrics.speedKmh })
        assertEquals(100, readings.first().metrics.heartRateBpm)
        assertEquals(20.seconds, readings.last().elapsed)
        val set = SessionDone.of(assertNotNull(store.sessionPlan("machine")), store.logEvents("machine")).sets.single()
        assertEquals(set.set, readings.first().occurrence)
        assertEquals(set.set, readings.last().occurrence)
    }

    @Test
    fun migratingAgainChangesNothingAndEveryPhoneGivesTheSameIds() {
        store.saveWorkout(legs)
        val events = listOf(SessionEvent.Started(start), completed(20, 0), SessionEvent.Finished(start + 20.seconds))
        old("a", SessionSource.GUIDED, legs, "Legs", events)
        migration.run(includeOpen = false)
        val first = store.sessionPlan("a")
        val log = store.logEvents("a")

        assertEquals(0, migration.run(includeOpen = false))
        assertEquals(first, store.sessionPlan("a"))
        assertEquals(log, store.logEvents("a"))

        // Another phone holding the same session migrates it to the same plan.
        val other = AppGraph(DriverFactory()).withSampleCatalog()
        other.store.saveWorkout(legs)
        other.store.startSession(SessionRecord(SessionId("a"), SessionSource.GUIDED, startedAt = start, workout = WorkoutRef(legs.id, 2)), "Legs", WorkoutFormat.SETS)
        events.forEach { other.store.appendEvent("a", it) }
        other.store.finishSession("a", start + 20.seconds)
        SessionMigration(other.store, other.compiler) { other.catalog }.run(includeOpen = false)
        assertEquals(first, other.store.sessionPlan("a"))
    }

    @Test
    fun aSessionLeftOpenIsMigratedWhenTheAppOpensButNotAfterASync() {
        store.saveWorkout(legs)
        old("open", SessionSource.GUIDED, legs, "Legs", listOf(SessionEvent.Started(start), completed(20, 0)), open = true)

        assertEquals(0, migration.run(includeOpen = false))
        assertNull(store.sessionPlan("open"))

        assertEquals(1, migration.run(includeOpen = true))
        assertNotNull(store.sessionPlan("open"))
        // It goes on where it was left: no end was invented.
        assertTrue(store.logEvents("open").none { it is SessionLogEvent.Finished })
    }
}
