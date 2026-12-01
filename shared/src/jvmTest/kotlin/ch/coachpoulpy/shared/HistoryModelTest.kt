package ch.coachpoulpy.shared

import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.core.model.WorkoutRef
import ch.coachpoulpy.data.local.DriverFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone

class HistoryModelTest {
    private val graph = AppGraph(DriverFactory()).withSampleCatalog()

    // Wednesday 2023-11-15 in UTC.
    private val now = Instant.parse("2023-11-15T12:00:00Z")
    private val clock = object : Clock {
        override fun now() = now
    }

    private fun history() = HistoryModel(
        graph.store, "en", clock, TimeZone.UTC,
        scope = CoroutineScope(kotlinx.coroutines.Dispatchers.Default),
    )

    /** The state once it shows [count] sessions, each summed up. */
    private fun HistoryModel.awaitSessions(count: Int): HistoryState = runBlocking {
        withTimeout(5.seconds) { state.first { it.loaded && it.sessions.size == count } }
    }

    private fun strengthWorkout(): WorkoutId {
        val builder = graph.createWorkout(WorkoutFormat.SETS, "en")
        builder.rename("Quick")
        builder.add("push-up", builder.work)
        return WorkoutId(builder.save()!!)
    }

    @Test
    fun guidedSessionShowsItsSetsAndCountsThisWeek() {
        val id = strengthWorkout()
        val workout = graph.store.latestWorkout(id)!!
        val player = PlayerModel(
            workout, graph.compiler.compile(workout), graph.catalog, graph.store, "en",
            sessionId = "run-1", events = emptyList(),
            clock = object : Clock {
                var calls = 0
                // Each action happens a minute after the last one.
                override fun now() = now - 1.days + (calls++).minutes
            },
            scope = CoroutineScope(StandardTestDispatcher()),
        )
        player.start()
        player.done()
        player.stop()

        val state = history().awaitSessions(1)
        with(state.sessions.single()) {
            assertEquals("Quick", title)
            assertEquals(SessionKind.WORKOUT, kind)
            assertEquals("Sets", formatLabel)
            assertEquals(1, setsDone)
            assertNull(distanceMeters)
        }
        assertEquals(1, state.thisWeek.sessions)
        assertEquals(1, state.thisMonth.sessions)
        assertEquals(8, state.weeks.size)
        assertEquals(true, state.weeks.last().isCurrent)
    }

    @Test
    fun sessionsFromBeforeTheHistoryAreSummedUpOnce() {
        val start = now - 2.days
        graph.store.startSession(SessionRecord(SessionId("old-run"), SessionSource.DEVICE_ONLY, startedAt = start))
        val events = listOf(
            SessionEvent.Started(start),
            SessionEvent.Sample(start + 1.seconds, DeviceMetrics(speedKmh = 6.0, distanceMeters = 100.0, heartRateBpm = 110)),
            SessionEvent.Sample(start + 10.minutes, DeviceMetrics(speedKmh = 6.0, distanceMeters = 1100.0, heartRateBpm = 130)),
            SessionEvent.PhaseCompleted(start + 10.minutes, 0),
            SessionEvent.Finished(start + 10.minutes),
        )
        events.forEach { graph.store.appendEvent("old-run", it) }
        graph.writeLog("old-run", start, events, freeRun = true)
        graph.store.finishSession("old-run", start + 10.minutes)

        val row = history().awaitSessions(1).sessions.single()
        assertEquals("Free run", row.title)
        assertEquals(SessionKind.TREADMILL, row.kind)
        assertEquals(1000.0, row.distanceMeters)
        assertEquals(130, row.maxHeartRateBpm)
        assertEquals(600, row.activeSeconds)
        assertNotNull(row.estimatedSteps)
        // Saved, so the next opening reads it without replaying the events.
        val saved = runBlocking { graph.store.finishedSessions().first() }.single()
        assertEquals(1000.0, saved.totals?.distanceMeters)
        assertNull(saved.format)
    }

    @Test
    fun keepsTheNameOfAWorkoutDeletedAfterwards() {
        val id = strengthWorkout()
        val start = now - 1.days
        graph.store.startSession(SessionRecord(SessionId("e1"), SessionSource.GUIDED, startedAt = start, workout = WorkoutRef(id, 1)), "Quick", WorkoutFormat.SETS)
        graph.store.appendEvent("e1", SessionEvent.Started(start))
        graph.store.appendEvent("e1", SessionEvent.Finished(start + 5.minutes))
        graph.writeLog("e1", start, listOf(SessionEvent.Started(start), SessionEvent.Finished(start + 5.minutes)), graph.store.latestWorkout(id))
        graph.store.finishSession("e1", start + 5.minutes)
        graph.deleteWorkout(id.value)

        assertEquals("Quick", history().awaitSessions(1).sessions.single().title)
    }

    /** A session of five minutes started [daysAgo] days ago, without events in between. */
    private fun session(id: String, daysAgo: Int, source: SessionSource, workout: WorkoutRef?, title: String?, format: WorkoutFormat?) {
        val start = now - daysAgo.days
        graph.store.startSession(SessionRecord(SessionId(id), source, startedAt = start, workout = workout), title, format)
        graph.store.appendEvent(id, SessionEvent.Started(start))
        graph.store.appendEvent(id, SessionEvent.Finished(start + 5.minutes))
        graph.writeLog(id, start, listOf(SessionEvent.Started(start), SessionEvent.Finished(start + 5.minutes)))
        graph.store.finishSession(id, start + 5.minutes)
    }

    @Test
    fun aSessionIsLabelledByItsWorkoutsFormat() {
        session("circuit", 1, SessionSource.GUIDED, WorkoutRef(WorkoutId("w-circuit"), 1), "Legs circuit", WorkoutFormat.CIRCUIT)
        // Recorded before formats: its workout is gone and it never had one.
        session("before", 2, SessionSource.GUIDED, WorkoutRef(WorkoutId("w-gone"), 1), "Old legs", null)
        // The demo intervals followed in Live, with no saved workout.
        session("demo", 3, SessionSource.FREE, null, null, null)

        val rows = history().awaitSessions(3).sessions.associateBy { it.id }
        assertEquals("Circuit", rows.getValue("circuit").formatLabel)
        assertNull(rows.getValue("before").formatLabel)
        assertEquals("Old legs", rows.getValue("before").title)
        with(rows.getValue("demo")) {
            assertNull(formatLabel)
            assertEquals("Demo intervals", title)
        }
    }

    @Test
    fun hidesSessionsWhereNothingWasDoneAndDeletesOthers() {
        graph.store.startSession(SessionRecord(SessionId("nothing"), SessionSource.DEVICE_ONLY, startedAt = now))
        graph.store.finishSession("nothing", now)
        val start = now - 1.days
        graph.store.startSession(SessionRecord(SessionId("walk"), SessionSource.DEVICE_ONLY, startedAt = start))
        graph.store.appendEvent("walk", SessionEvent.Started(start))
        graph.store.appendEvent("walk", SessionEvent.Finished(start + 20.minutes))
        graph.writeLog("walk", start, listOf(SessionEvent.Started(start), SessionEvent.Finished(start + 20.minutes)), freeRun = true)
        graph.store.finishSession("walk", start + 20.minutes)

        val model = history()
        assertEquals(listOf("walk"), model.awaitSessions(1).sessions.map { it.id })
        assertEquals(20, model.current.thisWeek.activeMinutes)

        model.delete("walk")
        assertEquals(0, model.awaitSessions(0).thisWeek.sessions)
    }

    private fun walk(id: String, start: Instant, minutes: Int = 20, meters: Double? = null) {
        graph.store.startSession(SessionRecord(SessionId(id), SessionSource.DEVICE_ONLY, startedAt = start))
        val events = buildList {
            add(SessionEvent.Started(start))
            if (meters != null) {
                add(SessionEvent.Sample(start + 1.seconds, DeviceMetrics(speedKmh = 5.0, distanceMeters = 0.0)))
                add(SessionEvent.Sample(start + minutes.minutes, DeviceMetrics(speedKmh = 5.0, distanceMeters = meters)))
            }
            add(SessionEvent.Finished(start + minutes.minutes))
        }
        events.forEach { graph.store.appendEvent(id, it) }
        graph.writeLog(id, start, events, freeRun = true)
        graph.store.finishSession(id, start + minutes.minutes)
    }

    @Test
    fun calendarShowsTheMonthMondayFirstWithActiveDaysAndTheSelectedRestDay() {
        // November 2023 starts on a Wednesday; "now" is Wednesday the 15th.
        walk("a", Instant.parse("2023-11-13T08:00:00Z"))
        walk("b", Instant.parse("2023-11-13T18:00:00Z"))
        walk("c", Instant.parse("2023-11-02T08:00:00Z"))
        walk("old", Instant.parse("2023-09-20T08:00:00Z"))
        val model = history()
        val state = model.awaitSessions(4)
        assertEquals(-2, state.firstMonthOffset)
        assertEquals(Instant.parse("2023-09-20T00:00:00Z").toEpochMilliseconds(), state.firstDayMillis)

        val month = model.month(state, offset = 0, selectedDay = 15)
        assertEquals(2023 to 11, month.year to month.month)
        assertEquals(2, month.leadingBlanks)
        assertEquals(30, month.days.size)
        assertEquals(2, month.activeDays)
        assertEquals(2, month.days[12].sessionCount)
        assertEquals(true, month.days[14].isToday)
        assertEquals(true, month.days[15].isFuture)
        assertEquals(false, month.canGoForward)
        assertEquals(true, month.canGoBack)
        // Newest first, with today kept as a rest day.
        assertEquals(listOf(15, 13, 2), month.sections.map { it.day })
        assertEquals(0, month.sections[0].sessions.size)
        assertEquals(listOf("b", "a"), month.sections[1].sessions.map { it.id })

        val september = model.month(state, offset = -2, selectedDay = 0)
        assertEquals(listOf(20), september.sections.map { it.day })
        assertEquals(false, september.canGoBack)
        assertEquals(true, september.canGoForward)
        // A future day cannot be selected.
        assertEquals(listOf(13, 2), model.month(state, offset = 0, selectedDay = 20).sections.map { it.day })
    }

    @Test
    fun statsKeepTheLongestRunAndCountPoulpysTentacles() {
        (1..9).forEach { walk("w$it", now - it.days, meters = if (it == 4) 5200.0 else 1000.0 * it / 2) }
        val state = history().awaitSessions(9)
        assertEquals(9, state.totalSessions)
        assertEquals(5200.0, state.longestRunMeters)
        assertEquals((now - 4.days).toEpochMilliseconds(), state.longestRunMillis)
        assertEquals(1, state.fullOctopuses)
        assertEquals(1, state.tentaclesLit)
    }
}
