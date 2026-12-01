package ch.coachpoulpy.shared

import ch.coachpoulpy.core.engine.RestDone
import ch.coachpoulpy.core.engine.SetDone
import ch.coachpoulpy.core.engine.SetStatus
import ch.coachpoulpy.core.model.Load
import ch.coachpoulpy.core.model.MovementPattern
import ch.coachpoulpy.core.model.MuscleGroup
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.PlannedItem
import ch.coachpoulpy.core.model.PlannedPart
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.local.StoredSession
import ch.coachpoulpy.types.treadmill.ReadingsSummary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** One figure of the recap, for example "Duration" and "31:40". */
data class RecapTile(val label: String, val value: String)

/**
 * One exercise, or one walk or run step, as done: "3 × 10 · 14 kg · 1 set skipped", or "5:00 · 0.5 km · 6.0 km/h · 102 bpm".
 * [detail] is empty only when nothing could be said about it.
 */
data class RecapRow(
    val key: String,
    val slug: String,
    val name: String,
    val pattern: MovementPattern?,
    val detail: String,
    /** Time spent on it, rests included ("3:20"), or empty when the events do not say. */
    val time: String,
)

/** A part of the workout with the exercises done in it, and the time spent in it ("8:00", empty when the events do not say). */
data class RecapPart(val key: String, val kind: PartKind, val name: String, val summary: String, val time: String, val rows: List<RecapRow>)

/**
 * What opening a finished session shows (`session-recap-*` mockups): the figures, then the exercises it went through
 * grouped by part. [parts] is empty when there is nothing to list (a free run, a session with no plan), so
 * the screen keeps the figures alone. Decided here, from the session's plan and log (ADR 0035), so Android and iOS draw the same recap.
 */
data class SessionRecap(
    val id: String,
    val title: String,
    /** "Sets", "Circuit", or null for a free run and sessions from before formats. */
    val formatLabel: String?,
    val startedAtMillis: Long,
    val kind: SessionKind,
    val tiles: List<RecapTile>,
    /** "Exercises", or "Steps" for a walk or a run. */
    val listTitle: String,
    val parts: List<RecapPart>,
    /**
     * The muscles worked by the sets done, for the body map over the details (`session-recap-sets`); [WorkoutMuscles.NONE]
     * when there is no map to draw: a walk or a run, or a workout that is gone.
     */
    val muscles: WorkoutMuscles = WorkoutMuscles.NONE,
    /** True when the session can give a workout of what was done (`Create a workout` in the session's menu). */
    val canCreateWorkout: Boolean = false,
)

/**
 * Builds the recap of a finished session from what the phone kept: its plan, its log and its readings (ADR 0035).
 * It never reads the workout or the catalog, so deleting a workout leaves its sessions' recaps as they were.
 */
internal class SessionRecaps(
    private val store: LocalStore,
    private val languageCode: String,
    private val units: () -> UnitSystem,
) {
    private val labels = Labels(languageCode, units)

    /** Null when the session is gone or has not finished. */
    fun recap(sessionId: String): SessionRecap? {
        val recorded = store.recordedSession(sessionId)
        val stored = (store.finishedSession(sessionId) ?: return null).named(recorded)
        val totals = recorded?.let(::sessionTotals) ?: stored.totals ?: return null
        val row = sessionRow(stored, totals, labels)
        // A free recording keeps the figures alone until the "Free recording" mockup (#223) is agreed.
        val listed = recorded?.takeIf { it.plan.workout != null }
        val steps = listed?.let(::stepsOf).orEmpty()
        // A walk or a run is made of steps, not exercises.
        val walksOnly = recorded?.walksAndRunsOnly == true
        return SessionRecap(
            id = row.id,
            title = row.title,
            formatLabel = row.formatLabel,
            startedAtMillis = row.startedAtMillis,
            kind = row.kind,
            tiles = tiles(row, stored.format, recorded),
            listTitle = if (walksOnly) DomainText.recapListSteps(languageCode) else DomainText.recapListExercises(languageCode),
            parts = listed?.let { listing(it, steps, walksOnly) }.orEmpty(),
            muscles = listed?.let(::musclesWorked) ?: WorkoutMuscles.NONE,
        )
    }

    /** The sets done in the work part, by muscle group; walks and runs add nothing. */
    private fun musclesWorked(recorded: RecordedSession): WorkoutMuscles {
        val sets = linkedMapOf<MuscleGroup, Int>()
        recorded.done.sets
            .filter { it.part == PartKind.WORK && it.status != SetStatus.SKIPPED && !recorded.isWalkOrRun(it.exercise) }
            .forEach { set -> recorded.run.exercise(set.exercise)?.muscleGroups.orEmpty().forEach { sets[it] = (sets[it] ?: 0) + 1 } }
        return WorkoutMuscles.of(sets, labels)
    }

    private fun tiles(row: SessionRow, format: WorkoutFormat?, recorded: RecordedSession?) = buildList {
        val treadmill = row.kind == SessionKind.TREADMILL
        add(RecapTile(if (treadmill) DomainText.recapTileTime(languageCode) else DomainText.recapTileDuration(languageCode), ShareCard.clock(row.activeSeconds)))
        if (!treadmill && row.setsDone != null) {
            val rounds = if (format == WorkoutFormat.CIRCUIT) recorded?.let(::rounds) else null
            if (rounds != null) {
                add(RecapTile(DomainText.recapTileRounds(languageCode), "${rounds.first} / ${rounds.second}"))
            } else {
                add(RecapTile(DomainText.recapTileSets(languageCode), row.setsPlanned?.let { "${row.setsDone} / $it" } ?: "${row.setsDone}"))
            }
            row.setsSkipped?.takeIf { it > 0 }?.let { add(RecapTile(DomainText.recapTileSkipped(languageCode), "$it")) }
        }
        row.distanceMeters?.let { add(RecapTile(DomainText.recapTileDistance(languageCode), ShareCard.measure(Units.distance(it, units(), 1), languageCode))) }
        row.averageSpeedKmh?.let { add(RecapTile(DomainText.recapTileSpeed(languageCode), ShareCard.measure(Units.speed(it, units()), languageCode))) }
        row.averageHeartRateBpm?.let { add(RecapTile(DomainText.recapTileHeartRate(languageCode), DomainText.recapBpm(languageCode, it))) }
        row.maxHeartRateBpm?.let { add(RecapTile(DomainText.recapTileMaxHeartRate(languageCode), DomainText.recapBpm(languageCode, it))) }
        row.energyKcal?.let { add(RecapTile(DomainText.recapTileEnergy(languageCode), DomainText.recapKcal(languageCode, it))) }
        row.estimatedSteps?.let { add(RecapTile(DomainText.recapTileSteps(languageCode), "≈ $it")) }
    }

    /** Rounds all of whose sets ended, out of the rounds the repeat runs; null when the plan repeats nothing. */
    private fun rounds(recorded: RecordedSession): Pair<Int, Int>? {
        val repeated = recorded.plannedSets.filter { it.round != null }
        val planned = repeated.maxOfOrNull { it.round!! } ?: return null
        if (planned < 2) return null
        val ended = recorded.done.sets.map { it.set }.toSet()
        val finished = (1..planned).count { round -> repeated.filter { it.round == round }.let { set -> set.isNotEmpty() && set.all { it.id in ended } } }
        return finished to planned
    }

    /** One exercise step of the run plan with every place it has: one for each round of a repeat it is in. */
    private class RecapStep(val key: String, val part: PartKind, val exercise: PlannedItem.Exercise, val occurrences: List<PlannedItem.Exercise>)

    /** The exercise steps of the plan as it was run, in order; the rounds of one step of a repeat are one entry. */
    private fun stepsOf(recorded: RecordedSession): List<RecapStep> = recorded.run.parts.flatMap { part ->
        part.exerciseItems().groupBy { it.step?.value ?: it.id.value }.map { (key, items) -> RecapStep(key, part.kind, items.first(), items) }
    }

    private fun PlannedPart.exerciseItems(): List<PlannedItem.Exercise> = items.flatMap { it.exerciseItems() }

    private fun PlannedItem.exerciseItems(): List<PlannedItem.Exercise> = when (this) {
        is PlannedItem.Exercise -> listOf(this)
        is PlannedItem.Rest -> emptyList()
        is PlannedItem.Repeat -> rounds.flatMap { round -> round.items.flatMap { it.exerciseItems() } }
    }

    private fun listing(recorded: RecordedSession, steps: List<RecapStep>, walksOnly: Boolean): List<RecapPart> {
        val setsByStep = recorded.done.sets.groupBy { it.step }
        val shown = steps.map { step -> step to step.occurrences.flatMap { setsByStep[it.id].orEmpty() } }.filter { (_, ended) -> ended.isNotEmpty() }
        return PartKind.entries.mapNotNull { kind ->
            val inPart = shown.filter { (step, _) -> step.part == kind }
            if (inPart.isEmpty()) return@mapNotNull null
            val rows = inPart.flatMap { (step, ended) ->
                if (recorded.isWalkOrRun(step.exercise.exercise)) walkRows(recorded, step, ended) else listOf(row(recorded, step, ended))
            }
            val strength = inPart.filterNot { (step, _) -> recorded.isWalkOrRun(step.exercise.exercise) }
            val summary = if (kind == PartKind.WORK && strength.isNotEmpty()) {
                DomainText.recapSetsDone(
                    languageCode,
                    strength.sumOf { (_, ended) -> ended.count { it.status != SetStatus.SKIPPED } },
                    strength.sumOf { (step, _) -> step.occurrences.sumOf { it.sets.size } },
                )
            } else {
                null
            }
            RecapPart(
                key = kind.name,
                kind = kind,
                name = labels.part(kind),
                summary = listOfNotNull(if (walksOnly) DomainText.countSteps(languageCode, inPart.size) else labels.exercises(inPart.size), summary).joinToString(" · "),
                time = clock(inPart.sumOf { (_, ended) -> spent(recorded, ended) }),
                rows = rows,
            )
        }
    }

    /** "1:30" for [millis] rounded to the second, so a set tapped through shows "0:00". */
    private fun clock(millis: Long) = ShareCard.clock((millis + 500) / 1000)

    /**
     * Milliseconds spent on [sets], without pauses. A rest counts for the set it follows, so an exercise's time
     * includes the rests between its sets and the one before the next round.
     */
    private fun spent(recorded: RecordedSession, sets: List<SetDone>): Long {
        val own = sets.map { it.set }.toSet()
        val rests = recorded.done.rests.filter { rest -> owner(recorded, rest)?.let { it in own } == true }
        return sets.sumOf { it.active.inWholeMilliseconds } + rests.sumOf { it.active.inWholeMilliseconds }
    }

    /** The set a rest belongs to: the one it follows, or else the last set that ended before it. */
    private fun owner(recorded: RecordedSession, rest: RestDone) =
        rest.follows ?: recorded.done.sets.lastOrNull { it.position < rest.position }?.set

    private fun name(recorded: RecordedSession, step: RecapStep) =
        recorded.run.exercise(step.exercise.exercise)?.name?.let(labels::text) ?: step.exercise.exercise.value

    private fun pattern(recorded: RecordedSession, step: RecapStep): MovementPattern? = recorded.run.exercise(step.exercise.exercise)?.movementPattern

    /** An exercise: the sets done as "3 × 10", its load, and what was skipped. */
    private fun row(recorded: RecordedSession, step: RecapStep, ended: List<SetDone>): RecapRow {
        val done = ended.filter { it.status != SetStatus.SKIPPED }
        val skips = ended.count { it.status == SetStatus.SKIPPED }
        val loads = done.mapNotNull { ((it.done?.load ?: it.planned.load) as? Load.Kilograms)?.kg }.distinct()
        val inRepeat = step.occurrences.size > 1
        return RecapRow(
            key = step.key,
            slug = step.exercise.exercise.value,
            name = name(recorded, step),
            pattern = pattern(recorded, step),
            detail = listOfNotNull(
                amount(done.map(::shownTarget)),
                loads.singleOrNull()?.let(labels::weight),
                skips.takeIf { it > 0 }?.let { if (inRepeat) DomainText.recapSkippedRounds(languageCode, it) else DomainText.recapSkippedSets(languageCode, it) },
            ).joinToString(" · "),
            time = clock(spent(recorded, ended)),
        )
    }

    /**
     * What a set shows: the reps done, and for a timed or distance set its target, or what was done when it ended
     * early. A set with no target says nothing here: the time on its row tells.
     */
    private fun shownTarget(set: SetDone): Target {
        val target = set.planned.target
        val values = set.done
        return when {
            target is Target.Reps -> Target.Reps(values?.reps ?: target.count)
            set.status != SetStatus.ENDED_EARLY || values == null -> target
            target is Target.Time -> values.duration?.let { Target.Time(it.inWholeSeconds.seconds) } ?: target
            target is Target.Hold -> values.duration?.let { Target.Hold(it.inWholeSeconds.seconds) } ?: target
            target is Target.Distance -> values.distanceMeters?.let { Target.Distance(it) } ?: target
            else -> target
        }
    }

    /** "12 reps", "3 × 12", "2 × 40 s"; sets with different amounts are listed one after the other. */
    private fun amount(targets: List<Target>): String? {
        val shown = targets.filter { it !is Target.Open }
        if (shown.isEmpty()) return null
        fun one(target: Target) = if (target is Target.Reps) "${target.count}" else labels.target(target)
        if (shown.size == 1) return labels.target(shown.single())
        return if (shown.distinct().size == 1) "${shown.size} × ${one(shown.first())}" else shown.joinToString(" · ", transform = ::one)
    }

    /** A walk or a run is listed block by block, with what the machine reported for each. */
    private fun walkRows(recorded: RecordedSession, step: RecapStep, ended: List<SetDone>): List<RecapRow> =
        ended.mapIndexed { turn, set ->
            val detail = if (set.status == SetStatus.SKIPPED) {
                DomainText.recapSkippedStep(languageCode)
            } else {
                val result = ReadingsSummary.during(recorded.readings, set.set)
                listOfNotNull(
                    (result.distanceMeters ?: set.done?.distanceMeters)?.let { ShareCard.measure(Units.distance(it, units(), 1), languageCode) },
                    result.averageSpeedKmh?.let { ShareCard.measure(Units.speed(it, units()), languageCode) },
                    result.averageHeartRateBpm?.let { DomainText.recapBpm(languageCode, it) },
                ).joinToString(" · ")
            }
            RecapRow("${step.key}-$turn", step.exercise.exercise.value, name(recorded, step), pattern(recorded, step), detail, clock(spent(recorded, listOf(set))))
        }
}

/** The session with the name and format its plan kept, for one whose header never got them. */
internal fun StoredSession.named(recorded: RecordedSession?): StoredSession =
    if (recorded == null) this else copy(title = title ?: recorded.plan.name, format = format ?: recorded.plan.workoutFormat)
