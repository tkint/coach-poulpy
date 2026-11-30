package ch.coachpoulpy.core.model

import kotlin.jvm.JvmInline
import kotlin.time.Duration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One planned step, set or rest at one place in a session plan (ADR 0035). Unique within its session. */
@Serializable @JvmInline value class OccurrenceId(val value: String)

/**
 * The session plan: the copy of what was planned that a session keeps from its start, so it never needs its
 * workout or the catalog to be read (ADR 0035). Repeats are expanded, so every round of a repeat and every set
 * has its own [OccurrenceId], while the repeat itself stays visible as a [PlannedItem.Repeat].
 *
 * A free recording starts with an empty plan; each step the person starts is added by a
 * [SessionLogEvent.StepAdded], and [run] gives the plan as it was actually run.
 *
 * Stored with its format version, [FORMAT_VERSION]; [SessionPlanFormat] reads every version a phone ever wrote.
 */
@Serializable
data class SessionPlan(
    /** Where the plan came from, kept for reference only: the plan never needs it. */
    val workout: WorkoutRef? = null,
    val name: String? = null,
    val workoutFormat: WorkoutFormat? = null,
    /** Each exercise the plan uses, once, as it was in the catalog when the session started. */
    val exercises: List<PlannedExercise> = emptyList(),
    val parts: List<PlannedPart> = emptyList(),
) {
    fun exercise(slug: ExerciseSlug): PlannedExercise? = exercises.firstOrNull { it.slug == slug }

    /**
     * Every set and rest of the plan in run order: each set with the step, part and round it belongs to, and each
     * rest with what it follows (a set, a round, or nothing for a rest step).
     */
    fun items(): List<PlanPlace> = buildList {
        parts.forEach { part ->
            part.items.forEach { item -> addItem(item, part.kind, round = null) }
        }
    }

    private fun MutableList<PlanPlace>.addItem(item: PlannedItem, part: PartKind, round: Int?) {
        when (item) {
            is PlannedItem.Rest -> add(PlannedRestAt(item.id, item.duration, part, follows = null))
            is PlannedItem.Exercise -> item.sets.forEachIndexed { index, set ->
                add(PlannedSetAt(set, index, item, part, round))
                set.restAfter?.let { add(PlannedRestAt(it.id, it.duration, part, follows = set.id)) }
            }
            is PlannedItem.Repeat -> item.rounds.forEach { r ->
                r.items.forEach { addItem(it, part, r.number) }
                r.restAfter?.let { add(PlannedRestAt(it.id, it.duration, part, follows = null)) }
            }
        }
    }

    /**
     * The plan as it was run: with the steps and sets [events] added. The plan itself never changes; this is
     * worked out again from the log whenever it is needed.
     */
    fun run(events: List<SessionLogEvent>): SessionPlan = events.fold(this) { plan, event ->
        when (event) {
            is SessionLogEvent.StepAdded -> plan.withStep(event)
            is SessionLogEvent.SetAdded -> plan.copy(parts = plan.parts.map { part -> part.copy(items = part.items.map { it.withSet(event.step, event.set) }) })
            else -> plan
        }
    }

    private fun withStep(added: SessionLogEvent.StepAdded): SessionPlan {
        val step = PlannedItem.Exercise(added.step, added.exercise.slug, added.sets, added.role)
        val exercises = if (exercise(added.exercise.slug) == null) exercises + added.exercise else exercises
        val after = added.after
        val parts = when {
            after != null && parts.any { it.holds(after) } -> parts.map { it.copy(items = it.items.insertedAfter(after, step)) }
            parts.any { it.kind == added.part } -> parts.map { if (it.kind == added.part) it.copy(items = it.items + step) else it }
            else -> (parts + PlannedPart(added.part, listOf(step))).sortedBy { it.kind.ordinal }
        }
        return copy(exercises = exercises, parts = parts)
    }

    companion object {
        /** The format this build writes. A new version keeps a reader for every older one in [SessionPlanFormat]. */
        const val FORMAT_VERSION = 1

        /**
         * The plan of a session that follows [workout]: its parts and steps with every repeat's rounds written out and
         * an id for each step, set and rest at its place, and each exercise as [catalog] has it now.
         */
        fun of(
            workout: Workout,
            catalog: Map<ExerciseSlug, Exercise>,
            newId: () -> OccurrenceId = { OccurrenceId(Ids.newUuidV7()) },
        ): SessionPlan {
            fun rest(duration: Duration) = if (duration > Duration.ZERO) PlannedItem.Rest(newId(), duration) else null

            fun item(step: Step): PlannedItem = when (step) {
                is Step.Rest -> PlannedItem.Rest(newId(), step.duration)
                is Step.ExerciseStep -> PlannedItem.Exercise(
                    id = newId(),
                    exercise = step.exercise,
                    sets = step.prescription.sets.mapIndexed { index, set ->
                        PlannedSet(
                            id = newId(),
                            target = set.target,
                            load = set.load,
                            intensity = set.intensity,
                            tempo = set.tempo,
                            side = set.side,
                            restAfter = if (index < step.prescription.sets.lastIndex) rest(set.restAfter) else null,
                        )
                    },
                    role = step.role,
                    step = step.id,
                )
                is Step.Group -> PlannedItem.Repeat(
                    step = step.id,
                    kind = step.kind,
                    rounds = (1..step.rounds).map { number ->
                        PlannedRound(
                            number = number,
                            items = step.children.map(::item),
                            restAfter = if (number < step.rounds) rest(step.restBetweenRounds) else null,
                        )
                    },
                )
            }

            val slugs = workout.steps.flatMap { it.exerciseSlugs() }.distinct()
            return SessionPlan(
                workout = WorkoutRef(workout.id, workout.version),
                name = workout.name,
                workoutFormat = workout.format,
                exercises = slugs.map { slug -> catalog[slug]?.let(PlannedExercise::of) ?: PlannedExercise(slug) },
                parts = workout.parts.map { part -> PlannedPart(part.kind, part.steps.map(::item)) },
            )
        }

        private fun Step.exerciseSlugs(): List<ExerciseSlug> = when (this) {
            is Step.ExerciseStep -> listOf(exercise)
            is Step.Group -> children.flatMap { it.exerciseSlugs() }
            is Step.Rest -> emptyList()
        }
    }
}

private fun PlannedPart.holds(step: OccurrenceId): Boolean = items.any { it.holds(step) }

private fun PlannedItem.holds(step: OccurrenceId): Boolean = when (this) {
    is PlannedItem.Exercise -> id == step
    is PlannedItem.Rest -> id == step
    is PlannedItem.Repeat -> rounds.any { round -> round.items.any { it.holds(step) } }
}

private fun List<PlannedItem>.insertedAfter(step: OccurrenceId, added: PlannedItem): List<PlannedItem> = flatMap { item ->
    when {
        item is PlannedItem.Repeat && item.holds(step) ->
            listOf(item.copy(rounds = item.rounds.map { it.copy(items = it.items.insertedAfter(step, added)) }))
        item.holds(step) -> listOf(item, added)
        else -> listOf(item)
    }
}

private fun PlannedItem.withSet(step: OccurrenceId, set: PlannedSet): PlannedItem = when (this) {
    is PlannedItem.Exercise -> if (id == step) copy(sets = sets + set) else this
    is PlannedItem.Rest -> this
    is PlannedItem.Repeat -> copy(rounds = rounds.map { round -> round.copy(items = round.items.map { it.withSet(step, set) }) })
}

/** An exercise as a session plan keeps it: its slug, and its name and details at the time when the catalog had it. */
@Serializable
data class PlannedExercise(
    val slug: ExerciseSlug,
    val name: LocalizedText? = null,
    val measurement: MeasurementMode? = null,
    val movementPattern: MovementPattern? = null,
    val muscleGroups: List<MuscleGroup> = emptyList(),
    val perSide: Boolean = false,
    val focus: List<ExerciseFocus> = emptyList(),
    /** A walk or a run, which a treadmill can follow: listed step by step in the recap, and exported as running. */
    val walkOrRun: Boolean = false,
) {
    companion object {
        fun of(exercise: Exercise) = PlannedExercise(
            slug = exercise.slug,
            name = exercise.name,
            measurement = exercise.measurement,
            movementPattern = exercise.movementPattern,
            muscleGroups = exercise.muscleGroups,
            perSide = exercise.perSide,
            focus = exercise.focus,
            walkOrRun = Equipment.TREADMILL in exercise.optionalEquipment,
        )
    }
}

@Serializable
data class PlannedPart(val kind: PartKind, val items: List<PlannedItem>)

/** One item of a part, as planned. */
@Serializable
sealed interface PlannedItem {
    /** An exercise step at one place, with its sets. [step] is the workout step it came from, absent when added. */
    @Serializable @SerialName("exercise")
    data class Exercise(
        val id: OccurrenceId,
        val exercise: ExerciseSlug,
        val sets: List<PlannedSet>,
        val role: StepRole = StepRole.WORK,
        val step: StepId? = null,
    ) : PlannedItem

    @Serializable @SerialName("rest")
    data class Rest(val id: OccurrenceId, val duration: Duration) : PlannedItem

    /** A workout's repeat, kept as it was, with each round written out with its own occurrences. */
    @Serializable @SerialName("repeat")
    data class Repeat(
        val step: StepId,
        val kind: GroupKind,
        val rounds: List<PlannedRound>,
    ) : PlannedItem
}

/** One round of a repeat; [restAfter] is the rest before the next round, none after the last. */
@Serializable
data class PlannedRound(val number: Int, val items: List<PlannedItem>, val restAfter: PlannedItem.Rest? = null)

/** One set as planned; [restAfter] is the rest before the next set of the step, none after the last. */
@Serializable
data class PlannedSet(
    val id: OccurrenceId,
    val target: Target,
    val load: Load? = null,
    val intensity: Intensity? = null,
    val tempo: String? = null,
    val side: Side = Side.BOTH,
    val restAfter: PlannedItem.Rest? = null,
)

/** A place in a plan's run: a set or a rest. */
sealed interface PlanPlace {
    val id: OccurrenceId
    val part: PartKind
}

/** A set at its place: its index in its step, the step and the round of the repeat it is in (null outside one). */
data class PlannedSetAt(
    val set: PlannedSet,
    val index: Int,
    val step: PlannedItem.Exercise,
    override val part: PartKind,
    val round: Int?,
) : PlanPlace {
    override val id: OccurrenceId get() = set.id
}

/** A rest at its place; [follows] is the set it comes after, or null for a rest step or a rest between rounds. */
data class PlannedRestAt(
    override val id: OccurrenceId,
    val duration: Duration?,
    override val part: PartKind,
    val follows: OccurrenceId?,
) : PlanPlace
