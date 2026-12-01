package ch.coachpoulpy.shared

import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.core.engine.SessionDone
import ch.coachpoulpy.core.engine.SetStatus
import ch.coachpoulpy.core.model.SessionLogEvent
import ch.coachpoulpy.data.local.DriverFactory
import ch.coachpoulpy.data.local.logEvents
import ch.coachpoulpy.data.local.sessionPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class PlayerModelTest {
    private val graph = AppGraph(DriverFactory()).withSampleCatalog()
    private val clock = object : Clock {
        var now = Instant.fromEpochSeconds(1_700_000_000)
        override fun now() = now
        fun advance(by: Duration) { now += by }
    }

    /** Twice 10 push-ups and a 45 s rest, then a 30 s plank. */
    private fun workout(): WorkoutId {
        val builder = graph.createWorkout(WorkoutFormat.SETS, "en")
        builder.rename("Quick")
        builder.addRepeat(builder.work)
        val repeat = builder.state.value.parts[1].steps.single().key
        builder.add("push-up", builder.work, repeat)
        builder.addRest(builder.work, repeat)
        builder.changeRest(builder.state.value.addedKey!!, -1)
        builder.add("plank", builder.work)
        builder.setSets(builder.state.value.addedKey!!, 1)
        return WorkoutId(builder.save()!!)
    }

    private fun player(id: WorkoutId, painActive: Boolean = false): PlayerModel {
        val workout = graph.store.latestWorkout(id)!!
        return PlayerModel(
            workout, graph.compiler.compile(workout), graph.catalog, graph.store, "en",
            sessionId = "run-1", events = graph.store.events("run-1"),
            clock = clock, time = ClockTime(clock), scope = CoroutineScope(StandardTestDispatcher()), painActive = { painActive },
        )
    }

    @Test
    fun anOpenSessionHoldsBackWhatWouldCoverIt() = runTest {
        val id = workout()
        assertEquals(false, graph.training.first())
        val player = graph.player(id.value, "en")!!
        assertEquals(true, graph.training.first())
        player.close()
        player.close()
        assertEquals(false, graph.training.first())
    }

    @Test
    fun guidesThroughSetsRestsAndTimers() {
        val player = player(workout())
        assertEquals(PlayerStatus.READY, player.state.value.status)

        player.start()
        with(player.state.value) {
            assertEquals("Push-up", title)
            assertEquals("Work · round 1 of 2", partLabel)
            assertEquals(0, setCount, "a repeat counts rounds, not sets")
            assertEquals("10 reps", targetLabel)
            assertEquals(false, isTimed)
        }

        player.done()
        with(player.state.value) {
            assertEquals(true, isRest)
            assertEquals(45, remainingSeconds)
            assertEquals("Push-up", nextTitle)
            assertEquals("round 2 of 2", nextRound)
            assertEquals("Recover", roleLabel)
        }

        clock.advance(45.seconds)
        player.tick()
        assertEquals("Work · round 2 of 2", player.state.value.partLabel)

        player.done()
        clock.advance(45.seconds)
        player.tick()
        with(player.state.value) {
            assertEquals("Plank", title)
            assertEquals(30, remainingSeconds)
        }

        clock.advance(30.seconds)
        player.tick()
        with(player.state.value) {
            assertEquals(PlayerStatus.FINISHED, status)
        }
        assertNull(graph.store.unfinishedRecord())
        val finished = player.finished(UnitSystem.METRIC)!!
        assertEquals("Well done!", finished.heading)
        assertEquals("3 of 3 sets done in 2 min", finished.summary)
        assertEquals("Quick", finished.workoutName)
        assertEquals(clock.now().toEpochMilliseconds() - 2.minutes.inWholeMilliseconds, finished.startedAtMillis)
        assertEquals(listOf("Time" to "2:00", "Sets" to "3"), finished.stats.map { it.label to it.value })
        assertEquals(1, finished.poulpy.tentaclesLit)
    }

    @Test
    fun finishesGentlyWhilePainOrRehabIsActive() {
        val player = player(workout(), painActive = true)
        player.start()
        player.stop()
        val finished = player.finished(UnitSystem.METRIC)!!
        assertEquals(PoulpyDrawing.PATCHED_UP, finished.drawing)
        assertEquals("\u201cListening to your body is training too.\u201d", finished.quote)
        assertEquals("A gentle session counts, and so does rest.", finished.poulpy.line)
    }

    @Test
    fun saysWhatComesNextOnEachScreen() {
        val player = player(workout())
        assertEquals("2 exercises", player.state.value.exerciseCountLabel)

        player.start()
        with(player.state.value) {
            assertEquals("10", targetValue)
            assertEquals("reps", targetUnit)
            assertEquals("Rest 45 s, then Push-up", nextLine)
            assertEquals("00:00", sessionClock)
        }

        clock.advance(75.seconds)
        player.done()
        with(player.state.value) {
            assertEquals("Push-up", nextHeadline)
            assertEquals("10 reps", nextDetail)
            assertEquals("01:15", sessionClock)
            assertEquals("Push-up · 10 reps", nextLine)
        }
    }

    @Test
    fun aRestCanBeMadeLongerOrShorter() {
        val player = player(workout())
        player.start()
        player.adjustRest(15)
        assertEquals(null, player.state.value.remainingSeconds, "a set is not a rest")

        player.done()
        player.adjustRest(15)
        assertEquals(60, player.state.value.remainingSeconds)
        assertEquals(60, player.state.value.totalSeconds)
        player.adjustRest(-15)
        player.adjustRest(-15)
        assertEquals(30, player.state.value.remainingSeconds)
    }

    @Test
    fun noFinishedScreenBeforeTheSessionEnds() {
        val player = player(workout())
        player.start()
        assertNull(player.finished(UnitSystem.METRIC))
    }

    @Test
    fun sessionComesBackPausedAtItsLastEventAfterTheAppIsKilled() {
        val id = workout()
        val first = player(id)
        first.start()
        first.done()
        clock.advance(10.seconds)

        // The app is killed 10 s into the rest and reopened an hour later.
        clock.advance(1.hours)
        val resumed = player(id)
        with(resumed.state.value) {
            assertEquals(PlayerStatus.PAUSED, status)
            assertEquals(true, isRest)
            assertEquals(45, remainingSeconds) // nothing was written after the set: the rest picks up from its start
        }
        assertNotNull(graph.store.unfinishedRecord())

        resumed.resume()
        clock.advance(5.seconds)
        resumed.tick()
        assertEquals(40, resumed.state.value.remainingSeconds)
    }

    @Test
    fun aKilledSessionResumesAtTheSecondItWasLastAlive() {
        val id = workout()
        val first = player(id)
        first.start()
        first.done()
        // The ticker runs through the rest and writes the checkpoint every few seconds.
        repeat(12) {
            clock.advance(1.seconds)
            first.tick()
        }

        // Killed 12 s into the rest, after a checkpoint at 10 s, and reopened an hour later.
        clock.advance(1.hours)
        val resumed = player(id)
        with(resumed.state.value) {
            assertEquals(PlayerStatus.PAUSED, status)
            assertEquals(35, remainingSeconds)
        }
        val log = graph.store.logEvents("run-1")
        val interrupted = assertIs<SessionLogEvent.Interrupted>(log.last())
        assertEquals(10.seconds, interrupted.elapsed)

        resumed.resume()
        clock.advance(35.seconds)
        resumed.tick()
        assertEquals("Push-up", resumed.state.value.title)
        val rest = SessionDone.of(graph.store.sessionPlan("run-1")!!, graph.store.logEvents("run-1")).rests.single()
        assertEquals(45.seconds, rest.active, "the hour the app was gone is not rest")
    }

    @Test
    fun aGuidedSessionKeepsItsPlanAndWhatWasDone() {
        val player = player(workout())
        player.start()
        clock.advance(20.seconds)
        player.done() // 10 push-ups, then the rest
        player.skip() // the rest
        player.skip() // the second round's push-ups
        player.skip() // its rest
        player.stop()

        val plan = assertNotNull(graph.store.sessionPlan("run-1"))
        assertEquals("Quick", plan.name)
        val done = SessionDone.of(plan, graph.store.logEvents("run-1"))
        val first = done.sets.first()
        assertEquals(SetStatus.DONE, first.status)
        assertEquals(10, first.done?.reps)
        assertEquals(20.seconds, first.active)
        assertEquals(1, first.round)
        assertEquals(SetStatus.SKIPPED, done.sets[1].status)
        assertEquals(2, done.sets[1].round)
        assertIs<SessionLogEvent.Finished>(graph.store.logEvents("run-1").last())
    }

    @Test
    fun stoppingEarlyKeepsWhatWasDone() {
        val player = player(workout())
        player.start()
        player.done()
        player.stop()
        assertEquals(true, player.finished(UnitSystem.METRIC)?.summary?.startsWith("1 of 3 sets done"))
        assertNull(graph.store.unfinishedRecord())
    }

    @Test
    fun theSharedImageIsTheSameStraightAfterTheSessionAndFromTheHistory() {
        val player = player(workout())
        player.start()
        player.done()
        clock.advance(45.seconds)
        player.tick()
        player.done()
        clock.advance(45.seconds)
        player.tick()
        clock.advance(30.seconds)
        player.tick()
        val fresh = assertNotNull(player.shareCard(UnitSystem.METRIC))
        assertEquals(PoulpyDrawing.EXHAUSTED, fresh.drawing)
        assertEquals(fresh, graph.sessionShareCard("run-1", UnitSystem.METRIC, "en"))
    }

    @Test
    fun aTimedWalkReachedFromAnotherExerciseWaitsForStart() {
        fun step(id: String, slug: String, target: Target) =
            Step.ExerciseStep(StepId(id), ExerciseSlug(slug), Prescription(listOf(SetPrescription(target))))
        val workout = workoutOf(
            "squat-walk", "Squat, walk",
            listOf(step("squat", "bodyweight-squat", Target.Reps(10)), step("walk", "walk", Target.Time(20.minutes))),
            WorkoutFormat.CIRCUIT,
        )
        graph.store.saveWorkout(workout)
        val player = PlayerModel(
            workout, graph.compiler.compile(workout), graph.catalog, graph.store, "en",
            sessionId = "run-2", events = emptyList(),
            clock = clock, scope = CoroutineScope(StandardTestDispatcher()),
        )
        player.start()
        player.done()
        assertEquals(true, player.state.value.waitingToStart)
        assertEquals(PlayerStatus.PAUSED, player.state.value.status)

        clock.advance(5.minutes)
        player.tick()
        assertEquals(1200, player.state.value.remainingSeconds, "the wait is not part of the walk")

        player.startStep()
        assertEquals(false, player.state.value.waitingToStart)
        assertEquals(PlayerStatus.RUNNING, player.state.value.status)
        clock.advance(1.minutes)
        player.tick()
        assertEquals(1140, player.state.value.remainingSeconds)
    }
}
