package ch.coachpoulpy.shared

import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.GroupKind
import ch.coachpoulpy.core.model.Load
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.PlannedSet
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.Reading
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
import ch.coachpoulpy.data.local.DriverFactory
import ch.coachpoulpy.data.local.appendLogEvent
import ch.coachpoulpy.data.local.appendReadings
import ch.coachpoulpy.data.local.saveSessionPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** "Create a workout" on a finished session (#224): what was actually done becomes a workout to check in the builder. */
class SessionWorkoutTest {
    private val graph = AppGraph(DriverFactory()).withSampleCatalog()
    private val start = Instant.parse("2026-10-24T18:05:00Z")

    private fun at(elapsed: Duration) = start + elapsed

    /** Keeps [plan] and [log] as session [id], with [readings], finished at the last event. */
    private fun record(id: String, plan: SessionPlan, log: List<SessionLogEvent>, readings: List<Reading> = emptyList(), source: SessionSource = SessionSource.GUIDED) {
        graph.store.startSession(SessionRecord(SessionId(id), source, start), title = plan.name ?: "Walk", format = plan.workoutFormat)
        graph.store.saveSessionPlan(id, plan)
        log.forEach { graph.store.appendLogEvent(id, it) }
        if (readings.isNotEmpty()) graph.store.appendReadings(id, readings)
        graph.store.finishSession(id, log.last().at)
    }

    private fun exercise(id: String, slug: String, vararg sets: SetPrescription) = Step.ExerciseStep(StepId(id), ExerciseSlug(slug), Prescription(sets.toList()))

    private fun reps(count: Int, kg: Double? = null) = SetPrescription(Target.Reps(count), load = kg?.let { Load.Kilograms(it) }, restAfter = 60.seconds)

    private fun planOf(vararg steps: Step, format: WorkoutFormat = WorkoutFormat.SETS) =
        graph.catalog.planOf(Workout(WorkoutId("w"), 1, "Upper body", format, listOf(Part(PartId("a"), PartKind.WORK, steps.toList()))))

    private fun SessionPlan.sets() = items().filterIsInstance<PlannedSetAt>()

    private fun rows(id: String) = assertNotNull(graph.workoutFromSession(id, "en")).current.rows

    private fun done(elapsed: Duration, set: OccurrenceId, values: SetValues) = SessionLogEvent.SetDone(at(elapsed), elapsed, set, values)

    @Test
    fun theSetsDoneBecomeTheTargetsAndSkippedSetsAreLeftOut() {
        val plan = planOf(exercise("press", "dumbbell-overhead-press", reps(8, 10.0), reps(8, 10.0), reps(8, 10.0)))
        val (s1, s2, s3) = plan.sets().map { it.id }
        record(
            "press", plan,
            listOf(
                SessionLogEvent.Started(start),
                done(1.minutes, s1, SetValues(reps = 7, load = Load.Kilograms(12.0))),
                done(3.minutes, s2, SetValues(reps = 7, load = Load.Kilograms(12.0))),
                SessionLogEvent.SetSkipped(at(4.minutes), 4.minutes, s3),
                SessionLogEvent.Finished(at(4.minutes), 4.minutes),
            ),
        )

        val row = rows("press").single()
        assertEquals(2, row.sets)
        assertEquals(7, row.amount)
        assertEquals("12", row.weight)
    }

    @Test
    fun aFreeWalkGivesItsStepsWithTheMachineDistanceAndThePauseBetweenAsRest() {
        val walk = graph.catalog.planned(ExerciseSlug("walk"))
        val (a, b) = OccurrenceId("a") to OccurrenceId("b")
        val (setA, setB) = OccurrenceId("a1") to OccurrenceId("b1")
        fun added(elapsed: Duration, step: OccurrenceId, set: OccurrenceId) =
            SessionLogEvent.StepAdded(at(elapsed), elapsed, step, walk, listOf(PlannedSet(set, Target.Open)))
        record(
            "walk", SessionPlan(),
            listOf(
                SessionLogEvent.Started(start),
                added(Duration.ZERO, a, setA),
                SessionLogEvent.Paused(at(10.minutes), 10.minutes),
                done(10.minutes, setA, SetValues(duration = 10.minutes)),
                SessionLogEvent.Resumed(at(11.minutes), 11.minutes),
                added(11.minutes, b, setB),
                done(20.minutes, setB, SetValues(duration = 9.minutes)),
                SessionLogEvent.Finished(at(20.minutes), 20.minutes),
            ),
            readings = listOf(
                Reading(at(1.seconds), 1.seconds, DeviceMetrics(speedKmh = 6.0, distanceMeters = 0.0), setA),
                Reading(at(10.minutes), 10.minutes, DeviceMetrics(speedKmh = 6.0, distanceMeters = 1000.0), setA),
            ),
            source = SessionSource.DEVICE_ONLY,
        )

        val rows = rows("walk")
        assertEquals(3, rows.size)
        assertEquals(AmountUnit.METERS, rows[0].amountUnit)
        assertEquals(1000, rows[0].amount)
        assertTrue(rows[1].isRest)
        assertEquals(60, rows[1].restSeconds)
        assertEquals(AmountUnit.SECONDS, rows[2].amountUnit)
        assertEquals(9 * 60, rows[2].amount)
    }

    @Test
    fun aRepeatKeepsTheRoundsStarted() {
        val repeat = Step.Group(StepId("g"), GroupKind.CIRCUIT, rounds = 3, children = listOf(exercise("push", "push-up", SetPrescription(Target.Reps(10)))))
        val plan = planOf(repeat, format = WorkoutFormat.CIRCUIT)
        val (r1, r2) = plan.sets().map { it.id }
        record(
            "circuit", plan,
            listOf(
                SessionLogEvent.Started(start),
                done(1.minutes, r1, SetValues(reps = 10)),
                done(2.minutes, r2, SetValues(reps = 10)),
                SessionLogEvent.Finished(at(2.minutes), 2.minutes),
            ),
        )

        val builder = assertNotNull(graph.workoutFromSession("circuit", "en")).current
        val group = builder.parts.first { it.kind == PartKind.WORK }.steps.single()
        assertEquals(2, assertNotNull(group.repeatGroup).times)
    }

    @Test
    fun itNeedsNoWorkoutAndHasNoNameSoTheBuilderNamesIt() {
        val plan = planOf(exercise("push", "push-up", reps(12)))
        record("gone", plan, listOf(SessionLogEvent.Started(start), done(1.minutes, plan.sets().single().id, SetValues(reps = 12)), SessionLogEvent.Finished(at(1.minutes), 1.minutes)))

        val builder = assertNotNull(graph.workoutFromSession("gone", "en"))
        assertEquals("", builder.current.name)
        assertFalse(builder.isEditing)
        assertTrue(assertNotNull(graph.sessionRecap("gone", "en")).canCreateWorkout)
    }

    @Test
    fun aSessionWhereNothingWasDoneOffersNothing() {
        val plan = planOf(exercise("push", "push-up", reps(12)))
        record("nothing", plan, listOf(SessionLogEvent.Started(start), SessionLogEvent.SetSkipped(at(1.minutes), 1.minutes, plan.sets().single().id), SessionLogEvent.Finished(at(1.minutes), 1.minutes)))

        assertNull(graph.workoutFromSession("nothing", "en"))
        assertFalse(assertNotNull(graph.sessionRecap("nothing", "en")).canCreateWorkout)
    }

    @Test
    fun aSessionThatIsGoneGivesNothing() {
        assertNull(graph.workoutFromSession("missing", "en"))
    }
}
