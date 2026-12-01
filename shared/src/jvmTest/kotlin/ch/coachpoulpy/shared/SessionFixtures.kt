package ch.coachpoulpy.shared

import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.engine.SessionLogTranslator
import ch.coachpoulpy.core.engine.Timeline
import ch.coachpoulpy.core.model.PlannedExercise
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.data.local.appendLogEvent
import ch.coachpoulpy.data.local.appendReadings
import ch.coachpoulpy.data.local.saveSessionPlan
import ch.coachpoulpy.types.treadmill.TreadmillModule
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Writes the plan and log of session [sessionId] (ADR 0035) as the player would have, from the engine's phase [events]:
 * the plan of [workout], or an empty plan for a free recording ([freeRun]) or a session with no workout. Each event is
 * stamped with the time elapsed since [start], so a pause counts as time on the clock.
 */
internal fun AppGraph.writeLog(sessionId: String, start: Instant, events: List<SessionEvent>, workout: Workout? = null, freeRun: Boolean = false) {
    val plan = workout?.let(catalog::planOf) ?: SessionPlan()
    val timeline = when {
        workout != null -> compiler.compile(workout)
        freeRun -> TreadmillModule.freeRecording(TreadmillModule.treadmillRun)
        else -> Timeline(emptyList())
    }
    store.saveSessionPlan(sessionId, plan)
    val translator = SessionLogTranslator(timeline, plan, exercise = { slug -> catalog[slug]?.let(PlannedExercise::of) ?: PlannedExercise(slug) })
    val readings = mutableListOf<Reading>()
    var last = Duration.ZERO
    events.forEach { event ->
        val elapsed = maxOf(last, event.at - start).also { last = it }
        if (event is SessionEvent.Sample) {
            val (added, reading) = translator.reading(event.at, elapsed, event.metrics)
            added.forEach { store.appendLogEvent(sessionId, it) }
            readings += reading
        } else {
            translator.translate(event, elapsed).forEach { store.appendLogEvent(sessionId, it) }
        }
    }
    store.appendReadings(sessionId, readings)
}
