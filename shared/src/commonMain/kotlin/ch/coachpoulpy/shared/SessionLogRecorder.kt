package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.Catalog
import ch.coachpoulpy.core.engine.Session
import ch.coachpoulpy.core.engine.SessionClock
import ch.coachpoulpy.core.engine.SessionDone
import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.engine.SessionLogTranslator
import ch.coachpoulpy.core.engine.SessionState
import ch.coachpoulpy.core.engine.Timeline
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.PlannedExercise
import ch.coachpoulpy.core.model.Reading
import ch.coachpoulpy.core.model.SessionCheckpoint
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.local.appendLogEvent
import ch.coachpoulpy.data.local.appendReadings
import ch.coachpoulpy.data.local.checkpoint
import ch.coachpoulpy.data.local.logEvents
import ch.coachpoulpy.data.local.saveCheckpoint
import ch.coachpoulpy.data.local.saveSessionPlan
import ch.coachpoulpy.data.local.sessionPlan
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource

/**
 * Writes a session's plan, log, checkpoint and readings (ADR 0035) as the player or Live runs it: each engine event
 * becomes session events on the plan's occurrences, written at once with the time elapsed on [time], the phone's
 * monotonic clock. [keepAlive] moves the checkpoint up every few seconds, so a killed session resumes at that second.
 *
 * CLEANUP: #571 the player and Live still write the engine's phase events too: they replay them to resume a session the
 * app was closed in, and sync sends them for phones not yet updated (#568). Stop writing them once resuming reads the
 * log. The server's account export no longer reads them.
 */
internal class SessionLogRecorder private constructor(
    private val store: LocalStore,
    private val sessionId: String,
    private val translator: SessionLogTranslator,
    private val clock: Clock,
    private val time: TimeSource,
    private var sessionClock: SessionClock?,
) {
    private var lastElapsed = sessionClock?.elapsed() ?: Duration.ZERO
    private var lastCheckpoint = lastElapsed
    private var finished = false
    private val readings = mutableListOf<Reading>()

    /**
     * Writes the session events of [events], the engine events just logged, in order. A machine reading is kept for
     * the next batch. [measured] gives what the phone measured of the set an event ends.
     */
    fun write(events: List<SessionEvent>, measured: (SessionEvent) -> SetValues? = { null }) {
        events.forEach { event ->
            if (event is SessionEvent.Started) sessionClock = SessionClock.start(time)
            val elapsed = elapsedAt(event.at)
            if (event is SessionEvent.Sample) {
                val (added, reading) = translator.reading(event.at, elapsed, event.metrics)
                added.forEach { store.appendLogEvent(sessionId, it) }
                readings += reading
                if (readings.size >= READINGS_BATCH) flushReadings()
                return@forEach
            }
            translator.translate(event, elapsed, measured(event)).forEach { store.appendLogEvent(sessionId, it) }
            lastCheckpoint = elapsed
            if (event is SessionEvent.Paused) flushReadings()
            if (event is SessionEvent.Finished) {
                flushReadings()
                finished = true
            }
        }
    }

    /** Follows an engine event that has no session event, such as the pause put in when the app reopens. */
    fun follow(event: SessionEvent) = translator.follow(event)

    /** Called by the app's ticker: moves the checkpoint up and writes the readings waiting, every few seconds. */
    fun keepAlive() {
        val clock = sessionClock ?: return
        if (finished) return
        val elapsed = clock.elapsed()
        if (elapsed - lastCheckpoint < CHECKPOINT_EVERY) return
        flushReadings()
        store.saveCheckpoint(sessionId, SessionCheckpoint(this.clock.now(), elapsed))
        lastCheckpoint = elapsed
    }

    /** The elapsed time of an event stamped [at], which may be a little in the past, as when a timer ran out between ticks. */
    private fun elapsedAt(at: Instant): Duration {
        val running = sessionClock ?: return lastElapsed
        val elapsed = running.elapsed() - (clock.now() - at)
        return maxOf(elapsed, lastElapsed).also { lastElapsed = it }
    }

    private fun flushReadings() {
        if (readings.isEmpty()) return
        store.appendReadings(sessionId, readings.toList())
        readings.clear()
    }

    companion object {
        /** A checkpoint at least this often while a session runs: a killed session loses no more. */
        val CHECKPOINT_EVERY = 5.seconds

        /** Readings arrive about once a second; they are written this many at a time, or at the checkpoint. */
        private const val READINGS_BATCH = 10

        /** For a session that starts now: keeps [plan] and writes its log from the first event. */
        fun start(store: LocalStore, sessionId: String, plan: SessionPlan, timeline: Timeline, catalog: Catalog, clock: Clock, time: TimeSource): SessionLogRecorder {
            store.saveSessionPlan(sessionId, plan)
            return SessionLogRecorder(store, sessionId, SessionLogTranslator(timeline, plan, exercise = catalog::planned), clock, time, null)
        }

        /**
         * For a session the app reopens after it was closed or killed: if it was under way, an interruption at its last
         * checkpoint is written, and its clock goes on from there. Null for a session recorded before ADR 0035, which
         * has no plan (#572 migrates it).
         */
        fun reopen(store: LocalStore, sessionId: String, timeline: Timeline, phaseEvents: List<SessionEvent>, catalog: Catalog, clock: Clock, time: TimeSource): SessionLogRecorder? {
            val plan = store.sessionPlan(sessionId) ?: return null
            val log = store.logEvents(sessionId)
            // Opened again before it was resumed: the interruption is written already.
            val interrupted = log.lastOrNull() as? SessionLogEvent.Interrupted
                ?: store.checkpoint(sessionId)?.let { SessionDone.interruption(log, it) }?.also { store.appendLogEvent(sessionId, it) }
            val sessionClock = interrupted?.let { SessionClock.resume(SessionCheckpoint(it.at, it.elapsed), time) }
            val translator = SessionLogTranslator(timeline, plan, log, phaseEvents, exercise = catalog::planned)
            return SessionLogRecorder(store, sessionId, translator, clock, time, sessionClock).also {
                if (log.any { e -> e is SessionLogEvent.Finished }) it.finished = true
            }
        }
    }
}

/** The plan of a session that follows [workout], each exercise as the catalog has it now. */
internal fun Catalog.planOf(workout: Workout): SessionPlan = SessionPlan.of(workout, exercises.associateBy { it.slug })

internal fun Catalog.planned(slug: ExerciseSlug): PlannedExercise = this[slug]?.let(PlannedExercise::of) ?: PlannedExercise(slug)

/**
 * Pauses [session], reopened after the app was closed, if it was running: at the last second it is known to have been
 * alive, its checkpoint, so it comes back where it was. The time the app was gone does not count. Returns that moment,
 * or null when the session was not running.
 */
internal fun LocalStore.pauseReopened(sessionId: String, session: Session, log: SessionLogRecorder?): Instant? {
    val last = session.events.lastOrNull() ?: return null
    if (session.state(last.at).status != SessionState.Status.RUNNING) return null
    val at = maxOf(last.at, checkpoint(sessionId)?.at ?: last.at)
    // The log holds this as the interruption written when the session reopened, not as a pause the person chose.
    session.pause(at).forEach {
        appendEvent(sessionId, it)
        log?.follow(it)
    }
    return at
}

/**
 * Closes the log of a session left open, as [closeLeftOpen] closes its phase events: an interruption at its last
 * checkpoint, if not written yet, and the end there.
 */
internal fun LocalStore.closeLogLeftOpen(sessionId: String) {
    sessionPlan(sessionId) ?: return
    val log = logEvents(sessionId)
    val checkpoint = checkpoint(sessionId) ?: return
    val interrupted = SessionDone.interruption(log, checkpoint) ?: return
    if (log.last() !is SessionLogEvent.Interrupted) appendLogEvent(sessionId, interrupted)
    appendLogEvent(sessionId, SessionLogEvent.Finished(interrupted.at, interrupted.elapsed))
}
