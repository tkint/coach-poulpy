package ch.coachpoulpy.core.engine

import ch.coachpoulpy.core.model.Exercise
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.GroupKind
import ch.coachpoulpy.core.model.Load
import ch.coachpoulpy.core.model.LocalizedText
import ch.coachpoulpy.core.model.MeasurementMode
import ch.coachpoulpy.core.model.MovementPattern
import ch.coachpoulpy.core.model.MuscleGroup
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The two workouts the session plan is tried on: an interval run, and an arm workout in sets with a superset. */
object SessionExamples {
    private fun step(id: String, slug: String, vararg sets: SetPrescription) =
        Step.ExerciseStep(StepId(id), ExerciseSlug(slug), Prescription(sets.toList()))

    private fun timed(duration: Duration) = SetPrescription(Target.Time(duration))

    /** A walk to warm up, 4 rounds of a 1-minute run and a 2-minute walk, and a walk to cool down. */
    val intervalRun = Workout(
        id = WorkoutId("interval-run"),
        version = 3,
        name = "Interval run",
        format = WorkoutFormat.CIRCUIT,
        parts = listOf(
            Part(PartId("warm"), PartKind.WARM_UP, listOf(step("warm-walk", "brisk-walk", timed(5.minutes)))),
            Part(
                PartId("work"),
                PartKind.WORK,
                listOf(
                    Step.Group(
                        id = StepId("intervals"),
                        kind = GroupKind.INTERVALS,
                        rounds = 4,
                        children = listOf(step("run", "easy-run", timed(1.minutes)), step("walk", "brisk-walk", timed(2.minutes))),
                    ),
                ),
            ),
            Part(PartId("cool"), PartKind.COOL_DOWN, listOf(step("cool-walk", "gentle-walk", timed(5.minutes)))),
        ),
    )

    private fun reps(count: Int, kg: Double? = null, rest: Duration = Duration.ZERO) =
        SetPrescription(Target.Reps(count), load = kg?.let(Load::Kilograms), restAfter = rest)

    /** Biceps curls 3 × 10 at 8 kg, then 2 rounds of bench dips and diamond push-ups as a superset. */
    val armWorkout = Workout(
        id = WorkoutId("arms"),
        version = 1,
        name = "Arms",
        format = WorkoutFormat.SETS,
        parts = listOf(
            Part(
                PartId("work"),
                PartKind.WORK,
                listOf(
                    step("curl", "biceps-curl", reps(10, 8.0, 60.seconds), reps(10, 8.0, 60.seconds), reps(10, 8.0, 60.seconds)),
                    Step.Group(
                        id = StepId("superset"),
                        kind = GroupKind.SUPERSET,
                        rounds = 2,
                        children = listOf(step("dip", "bench-dip", reps(12)), step("push-up", "diamond-push-up", reps(8))),
                        restBetweenRounds = 90.seconds,
                    ),
                ),
            ),
        ),
    )

    val catalog: Map<ExerciseSlug, Exercise> = listOf(
        Exercise(ExerciseSlug("biceps-curl"), LocalizedText(mapOf("en" to "Biceps curl", "fr" to "Curl biceps")), movementPattern = MovementPattern.PULL, muscleGroups = listOf(MuscleGroup.BICEPS), measurement = MeasurementMode.REPS),
        Exercise(ExerciseSlug("easy-run"), LocalizedText(mapOf("en" to "Easy run")), movementPattern = MovementPattern.LOCOMOTION, muscleGroups = listOf(MuscleGroup.FULL_BODY), measurement = MeasurementMode.TIME),
    ).associateBy { it.slug }

    /** Ids o1, o2, … in the order they are given, so a test can name them. */
    fun counter(): () -> OccurrenceId {
        var next = 0
        return { OccurrenceId("o${++next}") }
    }
}
