package ch.coachpoulpy.shared

import ch.coachpoulpy.core.engine.SessionDone
import ch.coachpoulpy.core.engine.SetStatus
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.PlannedItem
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.stats.SessionTotals
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.local.logEvents
import ch.coachpoulpy.data.local.readings
import ch.coachpoulpy.data.local.sessionPlan
import ch.coachpoulpy.types.treadmill.ReadingsSummary
import ch.coachpoulpy.types.treadmill.TreadmillModule

/**
 * A session as the phone keeps it (ADR 0035): the plan it started with, its log, what was done and the machine
 * readings. Everything that reads a finished session reads this, never its workout or the catalog.
 */
internal class RecordedSession(val plan: SessionPlan, val log: List<SessionLogEvent>, val readings: List<Reading>) {
    /** The plan as it was run: with the steps and sets added while the session went. */
    val run: SessionPlan = plan.run(log)

    val done: SessionDone = SessionDone.of(plan, log)

    /** Every set of the run plan, in run order. */
    val plannedSets: List<PlannedSetAt> = run.items().filterIsInstance<PlannedSetAt>()

    /** The exercise step each set belongs to, by the set's occurrence. */
    val stepOf: Map<OccurrenceId, PlannedItem.Exercise> = plannedSets.associate { it.id to it.step }

    val startedAt get() = log.firstOrNull { it is SessionLogEvent.Started }?.at
    val finishedAt get() = log.lastOrNull { it is SessionLogEvent.Finished }?.at

    fun isWalkOrRun(slug: ExerciseSlug): Boolean = run.isWalkOrRun(slug)

    /** True when every set is of a walk or a run, which the treadmill can follow and a FIT export calls running. */
    val walksAndRunsOnly: Boolean get() = run.walksAndRunsOnly()

    /** Whether a machine sent readings. */
    val hasReadings: Boolean get() = readings.isNotEmpty()
}

/** The session's plan, log and readings; null for a session recorded before ADR 0035, which has no plan until #572 migrates it. */
internal fun LocalStore.recordedSession(sessionId: String): RecordedSession? {
    val plan = sessionPlan(sessionId) ?: return null
    return RecordedSession(plan, logEvents(sessionId), readings(sessionId))
}

/** What the session amounts to: time, sets, and what a connected machine reported. */
internal fun sessionTotals(session: RecordedSession): SessionTotals {
    val sets = session.done.sets
    val totals = SessionTotals(
        active = SessionTotals.activeTimeOf(session.log),
        setsDone = sets.count { it.status != SetStatus.SKIPPED },
        setsSkipped = sets.count { it.status == SetStatus.SKIPPED },
        setsPlanned = session.plannedSets.size,
    )
    if (!session.hasReadings) return totals
    val machine = ReadingsSummary.of(session.readings)
    return totals.copy(
        distanceMeters = machine.distanceMeters,
        averageSpeedKmh = machine.averageSpeedKmh,
        averageHeartRateBpm = machine.averageHeartRateBpm,
        maxHeartRateBpm = machine.maxHeartRateBpm,
        energyKcal = machine.energyKcal,
        estimatedSteps = machine.estimatedSteps,
    )
}

/** Sums up the session from its plan and log and keeps it beside the session; nothing is kept for one with no plan. */
internal fun LocalStore.saveSessionTotals(sessionId: String) {
    recordedSession(sessionId)?.let { saveTotals(sessionId, sessionTotals(it)) }
}

/** A walk or a run, which the treadmill can follow, as the plan kept the exercise. */
internal fun SessionPlan.isWalkOrRun(slug: ExerciseSlug): Boolean = slug == TreadmillModule.treadmillRun || exercise(slug)?.walkOrRun == true

/** True when the plan has sets and all of them are of walks and runs; [SessionPlan.run] gives the plan as it was run. */
internal fun SessionPlan.walksAndRunsOnly(): Boolean {
    val sets = items().filterIsInstance<PlannedSetAt>()
    return sets.isNotEmpty() && sets.all { isWalkOrRun(it.step.exercise) }
}
