package ch.coachpoulpy.shared

import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.core.model.WorkoutRef
import ch.coachpoulpy.data.local.DriverFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** What reads a finished session reads its plan, log and readings, so deleting its workout changes nothing (ADR 0035). */
class RecordedSessionTest {
    private val graph = AppGraph(DriverFactory()).withSampleCatalog()
    private val start = Instant.parse("2026-10-24T18:05:00Z")

    private fun workout(id: String, vararg slugs: String): Workout = Workout(
        WorkoutId(id), 1, "Workout $id", WorkoutFormat.SETS,
        listOf(
            Part(
                PartId("w"), PartKind.WORK,
                slugs.map { slug -> Step.ExerciseStep(StepId(slug), ExerciseSlug(slug), Prescription(listOf(SetPrescription(Target.Reps(10))))) },
            ),
        ),
    ).also(graph.store::saveWorkout)

    /** A finished session of [workout]: every phase done a minute after the one before, with [readings] along the way. */
    private fun record(id: String, workout: Workout, readings: List<SessionEvent.Sample> = emptyList()) {
        graph.store.startSession(SessionRecord(SessionId(id), SessionSource.GUIDED, start, workout = WorkoutRef(workout.id, workout.version)), workout.name, workout.format)
        val phases = graph.compiler.compile(workout).phases
        val events = buildList {
            add(SessionEvent.Started(start))
            phases.indices.forEach { index ->
                addAll(readings.filter { (it.at - start).inWholeMinutes.toInt() == index })
                add(SessionEvent.PhaseCompleted(start + (index + 1).minutes, index))
            }
            add(SessionEvent.Finished(start + phases.size.minutes))
        }
        events.forEach { graph.store.appendEvent(id, it) }
        graph.writeLog(id, start, events, workout)
        graph.store.finishSession(id, events.last().at)
    }

    private fun finished() = runBlocking { graph.store.finishedSessions().first() }

    @Test
    fun theTotalsComeFromWhatWasDone() {
        record("totals", workout("w", "push-up", "plank"))

        val totals = sessionTotals(assertNotNull(graph.store.recordedSession("totals")))

        assertEquals(2.minutes, totals.active)
        assertEquals(2, totals.setsDone)
        assertEquals(0, totals.setsSkipped)
        assertEquals(2, totals.setsPlanned)
        assertNull(totals.distanceMeters)
    }

    @Test
    fun aMachinesReadingsAddUpToTheSessionsFigures() {
        val readings = listOf(
            SessionEvent.Sample(start, DeviceMetrics(speedKmh = 6.0, distanceMeters = 100.0, heartRateBpm = 110)),
            SessionEvent.Sample(start + 30.seconds, DeviceMetrics(speedKmh = 6.0, distanceMeters = 160.0, heartRateBpm = 130)),
        )
        record("machine", workout("walk", "walk"), readings)

        val totals = sessionTotals(assertNotNull(graph.store.recordedSession("machine")))

        assertEquals(60.0, totals.distanceMeters)
        assertEquals(130, totals.maxHeartRateBpm)
        assertEquals(120, totals.averageHeartRateBpm)
        assertNotNull(totals.estimatedSteps)
    }

    @Test
    fun aSessionWithNoPlanHasNothingToShow() {
        graph.store.startSession(SessionRecord(SessionId("before"), SessionSource.GUIDED, start))
        graph.store.finishSession("before", start + 5.minutes)

        assertNull(graph.store.recordedSession("before"))
        assertNull(graph.sessionRecap("before", "en"))
        assertNull(graph.sessionFitFile("before"))
        assertNull(graph.sessionShareCard("before", UnitSystem.METRIC, "en"))
    }

    @Test
    fun aSessionOfOnlyWalksAndRunsKeepsItsBadgeWhenItsWorkoutIsDeleted() {
        val walks = workout("walks", "walk", "easy-run")
        val mixed = workout("mixed", "walk", "push-up")
        record("walks", walks)
        record("mixed", mixed)
        graph.deleteWorkout(walks.id.value)
        graph.deleteWorkout(mixed.id.value)

        assertEquals(setOf("walks"), walkPlansOf(finished(), graph.store))
    }

    @Test
    fun theShareCardAndTheFitFileAreTheSameAfterTheWorkoutIsDeleted() {
        val workout = workout("gone", "push-up", "plank")
        record("gone", workout)
        val card = assertNotNull(graph.sessionShareCard("gone", UnitSystem.METRIC, "en"))
        val fit = assertNotNull(graph.sessionFitFile("gone"))

        graph.deleteWorkout(workout.id.value)

        assertEquals(card, graph.sessionShareCard("gone", UnitSystem.METRIC, "en"))
        assertEquals(fit.fileName, graph.sessionFitFile("gone")?.fileName)
        assertEquals(fit.bytes.toList(), graph.sessionFitFile("gone")?.bytes?.toList())
        assertEquals(listOf("Time" to "2:00", "Sets" to "2"), card.lines.map { it.label to it.value })
    }
}
