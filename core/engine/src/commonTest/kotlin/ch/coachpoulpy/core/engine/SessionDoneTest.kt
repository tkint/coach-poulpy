package ch.coachpoulpy.core.engine

import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Load
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.PlannedExercise
import ch.coachpoulpy.core.model.PlannedRestAt
import ch.coachpoulpy.core.model.PlannedSet
import ch.coachpoulpy.core.model.PlannedSetAt
import ch.coachpoulpy.core.model.SessionCheckpoint
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.core.model.SessionLogFormat
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.Side
import ch.coachpoulpy.core.model.Target
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource

class SessionDoneTest {
    private val t0 = Instant.fromEpochSeconds(1_700_000_000)
    private val arms = SessionPlan.of(SessionExamples.armWorkout, SessionExamples.catalog)
    private val armSets = arms.items().filterIsInstance<PlannedSetAt>()
    private val armRests = arms.items().filterIsInstance<PlannedRestAt>()
    private val run = SessionPlan.of(SessionExamples.intervalRun, SessionExamples.catalog)
    private val runSets = run.items().filterIsInstance<PlannedSetAt>()

    /** Wall clock and elapsed time together, as when the phone's clock never changes. */
    private fun at(elapsed: Duration) = t0 + elapsed

    @Test
    fun aSetKeepsWhatWasDoneBesideItsTarget() {
        val curl = armSets[0].id
        val events = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.SetDone(at(40.seconds), 40.seconds, curl, SetValues(reps = 7, load = Load.Kilograms(8.0))),
        )

        val set = SessionDone.of(arms, events).sets.single()

        assertEquals(SetStatus.DONE, set.status)
        assertEquals(7, set.done?.reps)
        assertEquals(Target.Reps(10), set.planned.target)
        assertEquals(40.seconds, set.active)
        assertEquals(ExerciseSlug("biceps-curl"), set.exercise)
    }

    @Test
    fun pausesAndRestsAreNotTimeSpentOnASet() {
        val (first, second) = armSets
        val rest = armRests[0].id
        val events = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.Paused(at(10.seconds), 10.seconds),
            SessionLogEvent.Resumed(at(30.seconds), 30.seconds),
            SessionLogEvent.SetDone(at(50.seconds), 50.seconds, first.id, SetValues(reps = 10)),
            SessionLogEvent.RestStarted(at(50.seconds), 50.seconds, rest),
            SessionLogEvent.RestAdjusted(at(60.seconds), 60.seconds, rest, 30.seconds),
            SessionLogEvent.RestEnded(at(140.seconds), 140.seconds, rest),
            SessionLogEvent.SetEndedEarly(at(160.seconds), 160.seconds, second.id, SetValues(reps = 6)),
        )

        val done = SessionDone.of(arms, events)

        assertEquals(listOf(30.seconds, 20.seconds), done.sets.map { it.active })
        assertEquals(listOf(SetStatus.DONE, SetStatus.ENDED_EARLY), done.sets.map { it.status })
        val restDone = done.rests.single()
        assertEquals(90.seconds, restDone.active)
        assertEquals(60.seconds, restDone.planned)
        assertEquals(30.seconds, restDone.adjustedBy)
        assertEquals(first.id, restDone.follows)
        val step = done.steps.single()
        assertEquals(StepStatus.PARTLY_DONE, step.status)
        assertEquals(3, step.setsPlanned)
        assertEquals(2, step.setsDone)
        assertEquals(50.seconds, step.active)
    }

    @Test
    fun skippingAStepSkipsTheSetsNotEndedYet() {
        val (first, _, _) = armSets
        val events = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.SetDone(at(30.seconds), 30.seconds, first.id, SetValues(reps = 10)),
            SessionLogEvent.StepSkipped(at(40.seconds), 40.seconds, first.step.id),
            SessionLogEvent.SetSkipped(at(45.seconds), 45.seconds, armSets[3].id),
        )

        val done = SessionDone.of(arms, events)

        assertEquals(listOf(SetStatus.DONE, SetStatus.SKIPPED, SetStatus.SKIPPED, SetStatus.SKIPPED), done.sets.map { it.status })
        assertEquals(listOf(StepStatus.PARTLY_DONE, StepStatus.SKIPPED), done.steps.map { it.status })
    }

    @Test
    fun eachRoundOfTheIntervalRunIsItsOwnRow() {
        val events = listOf(SessionLogEvent.Started(t0)) + runSets.take(5).mapIndexed { i, set ->
            val elapsed = (i + 1).minutes
            SessionLogEvent.SetDone(at(elapsed), elapsed, set.id, SetValues(duration = 1.minutes))
        }

        val steps = SessionDone.of(run, events).steps

        assertEquals(listOf(null, 1, 1, 2, 2), steps.map { it.round })
        assertEquals(5, steps.map { it.step }.toSet().size)
    }

    @Test
    fun aFreeRecordingIsDoneLikeAnyOtherSession() {
        val events = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.StepAdded(t0, Duration.ZERO, OccurrenceId("s1"), PlannedExercise(ExerciseSlug("brisk-walk")), listOf(PlannedSet(OccurrenceId("s1.1"), Target.Open))),
            SessionLogEvent.SetDone(at(10.minutes), 10.minutes, OccurrenceId("s1.1"), SetValues(duration = 10.minutes, distanceMeters = 1000.0)),
            SessionLogEvent.Finished(at(10.minutes), 10.minutes),
        )

        val done = SessionDone.of(SessionPlan(), events)

        val step = done.steps.single()
        assertEquals(true, step.added)
        assertEquals(StepStatus.DONE, step.status)
        assertEquals(1000.0, done.sets.single().done?.distanceMeters)
    }

    @Test
    fun aLaterEventAboutTheSameSetShowsItsValue() {
        val curl = armSets[0].id
        val events = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.SetDone(at(40.seconds), 40.seconds, curl, SetValues(reps = 7)),
            SessionLogEvent.SetDone(at(50.seconds), 50.seconds, curl, SetValues(reps = 8, side = Side.LEFT)),
        )

        assertEquals(SetValues(reps = 8, side = Side.LEFT), SessionDone.of(arms, events).sets.single().done)
    }

    @Test
    fun aKilledSessionResumesAtTheSameSecond() {
        // The first run of the interval run: 1 minute, started 5 minutes in, after the warm-up walk.
        val warmUp = runSets[0].id
        val log = mutableListOf<SessionLogEvent>(
            SessionLogEvent.Started(t0),
            SessionLogEvent.SetDone(at(5.minutes), 5.minutes, warmUp, SetValues(duration = 5.minutes)),
        )
        // The app saved its checkpoint 23 s into the run, then was killed. It opens again 10 minutes later,
        // on a fresh monotonic clock and with the phone's clock moved on.
        val checkpoint = SessionCheckpoint(at(5.minutes + 23.seconds), 5.minutes + 23.seconds)
        val interrupted = SessionDone.interruption(log, checkpoint)!!
        log += interrupted
        val time = TestTimeSource()
        val clock = SessionClock.resume(checkpoint, time)

        val reopened = SessionDone.progress(run, log, clock.elapsed())
        assertEquals(SessionProgress.Status.INTERRUPTED, reopened.status)
        assertEquals(runSets[1].id, reopened.current)
        assertEquals(23.seconds, reopened.currentElapsed)
        assertEquals(37.seconds, reopened.currentRemaining)

        // The person looks for 4 s, then resumes; 2 s later the run is at 25 s.
        time += 4.seconds
        log += SessionLogEvent.Resumed(at(15.minutes), clock.elapsed())
        time += 2.seconds
        val resumed = SessionDone.progress(run, log, clock.elapsed())
        assertEquals(SessionProgress.Status.RUNNING, resumed.status)
        assertEquals(25.seconds, resumed.currentElapsed)
    }

    @Test
    fun aPauseBeforeTheAppWasKilledLastsFromWhenThePersonChoseIt() {
        val log = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.Paused(at(10.seconds), 10.seconds),
            SessionLogEvent.Interrupted(at(30.seconds), 30.seconds),
        )

        val progress = SessionDone.progress(arms, log, 31.seconds)

        assertEquals(SessionProgress.Status.INTERRUPTED, progress.status)
        assertEquals(10.seconds, progress.currentElapsed)
        assertNull(SessionDone.interruption(log + SessionLogEvent.Finished(at(40.seconds), 40.seconds), SessionCheckpoint(at(40.seconds), 40.seconds)))
    }

    @Test
    fun aRunningRestResumesWithItsTimeLeft() {
        val rest = armRests[0].id
        val log = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.SetDone(at(30.seconds), 30.seconds, armSets[0].id, SetValues(reps = 10)),
            SessionLogEvent.RestStarted(at(30.seconds), 30.seconds, rest),
            SessionLogEvent.RestAdjusted(at(35.seconds), 35.seconds, rest, (-15).seconds),
        )

        val progress = SessionDone.progress(arms, log, 50.seconds)

        assertEquals(rest, progress.current)
        assertEquals(20.seconds, progress.currentElapsed)
        assertEquals(25.seconds, progress.currentRemaining)
    }

    @Test
    fun everyKindOfEventReadsBackFromItsStoredForm() {
        val set = PlannedSet(OccurrenceId("x.1"), Target.Reps(5), Load.Bodyweight)
        val events = listOf(
            SessionLogEvent.Started(t0),
            SessionLogEvent.SetDone(t0, 1.seconds, OccurrenceId("a"), SetValues(reps = 7, duration = 30.seconds, distanceMeters = 12.5, load = Load.Kilograms(8.0), side = Side.RIGHT)),
            SessionLogEvent.SetEndedEarly(t0, 2.seconds, OccurrenceId("a"), SetValues(reps = 3)),
            SessionLogEvent.SetSkipped(t0, 3.seconds, OccurrenceId("a")),
            SessionLogEvent.StepSkipped(t0, 4.seconds, OccurrenceId("s")),
            SessionLogEvent.StepAdded(t0, 5.seconds, OccurrenceId("x"), PlannedExercise(ExerciseSlug("plank")), listOf(set), after = OccurrenceId("s")),
            SessionLogEvent.SetAdded(t0, 6.seconds, OccurrenceId("x"), set.copy(id = OccurrenceId("x.2"))),
            SessionLogEvent.RestStarted(t0, 7.seconds, OccurrenceId("r")),
            SessionLogEvent.RestAdjusted(t0, 8.seconds, OccurrenceId("r"), (-10).seconds),
            SessionLogEvent.RestEnded(t0, 9.seconds, OccurrenceId("r")),
            SessionLogEvent.Paused(t0, 10.seconds),
            SessionLogEvent.Interrupted(t0, 11.seconds),
            SessionLogEvent.Resumed(t0, 12.seconds),
            SessionLogEvent.Finished(t0, 13.seconds),
        )

        val stored = events.map(SessionLogFormat::encode)

        assertEquals(events, stored.map(SessionLogFormat::decode))
        assertEquals(events.size, stored.map { it.kind }.toSet().size)
        assertEquals(setOf(1), stored.map { it.version }.toSet())
    }
}
