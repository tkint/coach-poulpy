package ch.coachpoulpy.core.engine

import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Load
import ch.coachpoulpy.core.model.PlannedExercise
import ch.coachpoulpy.core.model.PlannedRestAt
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.Side
import ch.coachpoulpy.core.model.Target
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SessionLogTranslatorTest {
    private val t0 = Instant.fromEpochSeconds(1_700_000_000)
    private val compiler = TimelineCompiler()

    /** Runs the engine and its translator side by side, as the player does, the phone's clock never changing. */
    private inner class Run(val timeline: Timeline, val plan: SessionPlan, exercise: (ExerciseSlug) -> PlannedExercise = ::PlannedExercise) {
        val session = Session(timeline)
        val translator = SessionLogTranslator(timeline, plan, exercise = exercise, newId = SessionExamples.counter())
        val log = mutableListOf<SessionLogEvent>()
        var now = t0

        fun act(action: Session.(Instant) -> List<SessionEvent>, measured: SetValues? = null) {
            session.action(now).forEach { log += translator.translate(it, now - t0 + (it.at - now), measured) }
        }

        fun wait(by: Duration) {
            now += by
            act({ tick(it) })
        }

        fun done() = SessionDone.of(plan, log)
    }

    @Test
    fun theTimelineLinesUpWithThePlanOfBothExamples() {
        listOf(SessionExamples.armWorkout, SessionExamples.intervalRun).forEach { workout ->
            val timeline = compiler.compile(workout)
            val plan = SessionPlan.of(workout, SessionExamples.catalog, SessionExamples.counter())
            val run = Run(timeline, plan)
            run.act({ start(it) })
            // Every phase ends on its own occurrence: a set for work, a rest for a rest. A timed set tapped at once ends early.
            repeat(timeline.phases.size) { run.act({ completeCurrent(it) }) }
            val ended = run.log.filter {
                it is SessionLogEvent.SetDone || it is SessionLogEvent.SetEndedEarly || it is SessionLogEvent.RestEnded
            }
            assertEquals(timeline.phases.size, ended.size, workout.name)
            timeline.phases.zip(ended).forEach { (phase, event) ->
                assertEquals(phase is Phase.Rest, event is SessionLogEvent.RestEnded, workout.name)
            }
            assertIs<SessionLogEvent.Finished>(run.log.last())
        }
    }

    @Test
    fun aSetsWorkoutKeepsItsSetsRestsSkipsAndPauses() {
        val plan = SessionPlan.of(SessionExamples.armWorkout, SessionExamples.catalog, SessionExamples.counter())
        val sets = plan.items().filterIsInstance<PlannedSetAt>()
        val rests = plan.items().filterIsInstance<PlannedRestAt>()
        val run = Run(compiler.compile(SessionExamples.armWorkout), plan)

        run.act({ start(it) })
        run.now += 40.seconds
        run.act({ completeCurrent(it) }) // curl 1, then its rest starts
        run.wait(20.seconds)
        run.act({ adjustRest(it, 30) })
        run.wait(70.seconds) // the rest of 60 + 30 s runs out on its own
        run.now += 10.seconds
        run.act({ pause(it) })
        run.now += 2.minutes
        run.act({ resume(it) })
        run.now += 25.seconds
        run.act({ completeCurrent(it) }) // curl 2
        run.act({ skipCurrent(it) }) // its rest
        run.act({ skipCurrent(it) }) // curl 3
        run.act({ finish(it) })

        val done = run.done()
        assertEquals(listOf(SetStatus.DONE, SetStatus.DONE, SetStatus.SKIPPED), done.sets.map { it.status })
        assertEquals(sets.take(3).map { it.id }, done.sets.map { it.set })
        assertEquals(SetValues(reps = 10, load = Load.Kilograms(8.0), side = Side.BOTH), done.sets[0].done)
        assertEquals(40.seconds, done.sets[0].active)
        assertEquals(35.seconds, done.sets[1].active, "the pause is not time spent on the set")
        val rest = done.rests.first()
        assertEquals(rests[0].id, rest.rest)
        assertEquals(30.seconds, rest.adjustedBy)
        assertEquals(90.seconds, rest.active)
        assertEquals(2, done.rests.size, "the skipped rest ended when it was skipped")
        assertEquals(StepStatus.PARTLY_DONE, done.steps.single().status)
    }

    @Test
    fun aTimedSetEndedBeforeItsTimeIsEndedEarlyWithTheTimeDone() {
        val plan = SessionPlan.of(SessionExamples.intervalRun, SessionExamples.catalog, SessionExamples.counter())
        val run = Run(compiler.compile(SessionExamples.intervalRun), plan)

        run.act({ start(it) })
        run.wait(5.minutes) // the warm-up walk runs out
        run.now += 45.seconds
        run.act({ completeCurrent(it) }) // the first run, 15 s short

        val (warmUp, firstRun) = run.done().sets
        assertEquals(SetStatus.DONE, warmUp.status)
        assertEquals(5.minutes, warmUp.done?.duration)
        assertEquals(SetStatus.ENDED_EARLY, firstRun.status)
        assertEquals(45.seconds, firstRun.done?.duration)
        assertEquals(1, firstRun.round)
    }

    @Test
    fun aTreadmillDistanceIsWhatWasDone() {
        val (early, done) = SessionLogTranslator.done(
            ch.coachpoulpy.core.model.PlannedSet(ch.coachpoulpy.core.model.OccurrenceId("s"), Target.Distance(200.0)),
            active = 50.seconds,
            measured = SetValues(distanceMeters = 180.0),
        )
        assertTrue(early)
        assertEquals(180.0, done.distanceMeters)
        assertEquals(50.seconds, done.duration)
    }

    @Test
    fun aFreeRecordingAddsAStepWithItsExerciseForEachStepEnded() {
        val walk = ExerciseSlug("brisk-walk")
        val timeline = Timeline(
            listOf(Phase.Work(ch.coachpoulpy.core.model.StepId("free"), walk, 0, 1, Target.Time(Duration.INFINITE), Side.BOTH, CompletionRule.Manual, null)),
            openEnded = true,
        )
        val run = Run(timeline, SessionPlan(), exercise = { PlannedExercise(it, perSide = false) })

        run.act({ start(it) })
        run.now += 10.minutes
        val (events, reading) = run.translator.reading(run.now, 10.minutes, DeviceMetrics(distanceMeters = 900.0))
        run.log += events
        run.now += 2.minutes
        run.act({ completeCurrent(it) }, measured = SetValues(distanceMeters = 1_000.0))
        run.now += 5.minutes
        run.act({ completeCurrent(it) })
        run.act({ finish(it) })

        val added = run.log.filterIsInstance<SessionLogEvent.StepAdded>()
        assertEquals(2, added.size)
        assertEquals(walk, added[0].exercise.slug)
        assertEquals(added[0].sets.single().id, reading.occurrence, "the reading belongs to the step it was taken in")
        val done = run.done()
        assertEquals(listOf(true, true), done.steps.map { it.added })
        assertEquals(listOf(12.minutes, 5.minutes), done.sets.map { it.done?.duration })
        assertEquals(1_000.0, done.sets[0].done?.distanceMeters)
    }
}
