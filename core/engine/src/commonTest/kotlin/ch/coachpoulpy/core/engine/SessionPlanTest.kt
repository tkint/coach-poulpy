package ch.coachpoulpy.core.engine

import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.LocalizedText
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.PlannedExercise
import ch.coachpoulpy.core.model.PlannedItem
import ch.coachpoulpy.core.model.PlannedRestAt
import ch.coachpoulpy.core.model.PlannedSet
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SessionPlanFormat
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.core.model.WorkoutRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SessionPlanTest {
    private val t0 = Instant.fromEpochSeconds(1_700_000_000)

    @Test
    fun theIntervalRunHasAnOccurrencePerRoundAndKeepsItsRepeat() {
        val plan = SessionPlan.of(SessionExamples.intervalRun, SessionExamples.catalog)

        val sets = plan.items().filterIsInstance<PlannedSetAt>()
        // Warm-up walk, 4 × (run, walk), cool-down walk.
        assertEquals(10, sets.size)
        assertEquals(10, sets.map { it.id }.toSet().size)
        assertEquals(10, sets.map { it.step.id }.toSet().size)
        assertEquals(listOf(null, 1, 1, 2, 2, 3, 3, 4, 4, null), sets.map { it.round })
        assertEquals(
            listOf("brisk-walk", "easy-run", "brisk-walk", "easy-run", "brisk-walk", "easy-run", "brisk-walk", "easy-run", "brisk-walk", "gentle-walk"),
            sets.map { it.step.exercise.value },
        )
        assertEquals(listOf(PartKind.WARM_UP) + List(8) { PartKind.WORK } + PartKind.COOL_DOWN, sets.map { it.part })

        val repeat = assertIs<PlannedItem.Repeat>(plan.parts[1].items.single())
        assertEquals(4, repeat.rounds.size)
        assertEquals(WorkoutRef(WorkoutId("interval-run"), 3), plan.workout)
    }

    @Test
    fun theArmWorkoutHasAnOccurrencePerSetAndRest() {
        val plan = SessionPlan.of(SessionExamples.armWorkout, SessionExamples.catalog)

        val places = plan.items()
        val sets = places.filterIsInstance<PlannedSetAt>()
        // 3 curls, then 2 rounds of a dip and a push-up.
        assertEquals(7, sets.size)
        assertEquals(listOf(0, 1, 2, 0, 0, 0, 0), sets.map { it.index })
        assertEquals(listOf("curl", "curl", "curl", "dip", "push-up", "dip", "push-up"), sets.map { it.step.step?.value })
        // Two rests between the curls and one between the rounds; none after the last of anything.
        val rests = places.filterIsInstance<PlannedRestAt>()
        assertEquals(listOf(60.seconds, 60.seconds, 90.seconds), rests.map { it.duration })
        assertEquals(listOf(sets[0].id, sets[1].id, null), rests.map { it.follows })
        assertEquals((sets.map { it.id } + rests.map { it.id }).size, (sets.map { it.id } + rests.map { it.id }).toSet().size)
        assertEquals(listOf("biceps-curl", "bench-dip", "diamond-push-up"), plan.exercises.map { it.slug.value })
    }

    @Test
    fun anExerciseKeepsItsNameAtTheTimeAndOneMissingFromTheCatalogKeepsItsSlug() {
        val plan = SessionPlan.of(SessionExamples.armWorkout, SessionExamples.catalog)

        assertEquals(LocalizedText(mapOf("en" to "Biceps curl", "fr" to "Curl biceps")), plan.exercise(ExerciseSlug("biceps-curl"))?.name)
        assertNull(plan.exercise(ExerciseSlug("bench-dip"))?.name)
    }

    @Test
    fun aPlanReadsBackFromItsFormat() {
        val plan = SessionPlan.of(SessionExamples.intervalRun, SessionExamples.catalog)

        val (version, content) = SessionPlanFormat.encode(plan)

        assertEquals(SessionPlan.FORMAT_VERSION, version)
        assertEquals(plan, SessionPlanFormat.decode(version, content))
    }

    @Test
    fun aFreeRecordingGrowsFromAnEmptyPlan() {
        val walk = PlannedExercise(ExerciseSlug("brisk-walk"))
        val first = SessionLogEvent.StepAdded(t0, Duration.ZERO, OccurrenceId("s1"), walk, listOf(PlannedSet(OccurrenceId("s1.1"), Target.Open)))
        val second = SessionLogEvent.StepAdded(t0, 5.minutes, OccurrenceId("s2"), PlannedExercise(ExerciseSlug("easy-run")), listOf(PlannedSet(OccurrenceId("s2.1"), Target.Open)))
        val extra = SessionLogEvent.SetAdded(t0, 6.minutes, OccurrenceId("s2"), PlannedSet(OccurrenceId("s2.2"), Target.Open))

        val run = SessionPlan().run(listOf(first, second, extra))

        assertEquals(listOf("s1.1", "s2.1", "s2.2"), run.items().map { it.id.value })
        assertEquals(listOf("brisk-walk", "easy-run"), run.exercises.map { it.slug.value })
        assertEquals(PartKind.WORK, run.parts.single().kind)
    }

    @Test
    fun aStepAddedAfterAnotherGoesRightAfterItEvenInARound() {
        val plan = SessionPlan.of(SessionExamples.intervalRun, SessionExamples.catalog, SessionExamples.counter())
        val firstRun = plan.items().filterIsInstance<PlannedSetAt>()[1]
        val added = SessionLogEvent.StepAdded(
            t0, 3.minutes, OccurrenceId("extra"), PlannedExercise(ExerciseSlug("plank")), listOf(PlannedSet(OccurrenceId("extra.1"), Target.Time(30.seconds))),
            after = firstRun.step.id,
        )

        val sets = plan.run(listOf(added)).items().filterIsInstance<PlannedSetAt>()

        assertEquals("extra.1", sets[2].id.value)
        assertEquals(1, sets[2].round)
        assertEquals(11, sets.size)
    }
}
