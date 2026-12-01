package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.sample.SampleCatalog
import ch.coachpoulpy.core.model.Equipment
import ch.coachpoulpy.core.model.ExerciseFocus
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.Target
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

class DiarySearchTest {
    private val zone = TimeZone.UTC
    private val now = Instant.parse("2026-10-24T12:00:00Z")
    private val catalog = SampleCatalog.catalog
    private val bySlug = catalog.exercises.associateBy { it.slug }

    private fun day(date: String) = LocalDate.parse(date).atStartOfDayIn(zone).toEpochMilliseconds()

    private fun row(id: String, title: String, date: String, minutes: Int, km: Double? = null, hour: Int = 9) = SessionRow(
        id = id, title = title, kind = SessionKind.WORKOUT, formatLabel = null,
        startedAtMillis = day(date) + hour * 3_600_000L, activeSeconds = minutes * 60L,
        setsDone = null, setsSkipped = null, setsPlanned = null, distanceMeters = km?.let { it * 1000 }, averageSpeedKmh = null,
        averageHeartRateBpm = null, maxHeartRateBpm = null, energyKcal = null, estimatedSteps = null,
    )

    private fun plan(vararg slugs: String): SessionPlan {
        val steps = slugs.map { slug ->
            Step.ExerciseStep(StepId(slug), ExerciseSlug(slug), Prescription(listOf(SetPrescription(Target.Time(5.minutes)))))
        }
        return SessionPlan.of(workoutOf("w", "W", steps), bySlug)
    }

    private val plans = mapOf(
        "legs" to plan("goblet-squat"),
        "push" to plan("push-up"),
        "stroll" to plan("walk"),
    )
    private val rows = listOf(
        row("legs", "Lower body strength", "2026-10-22", minutes = 36),
        row("push", "Upper body", "2026-10-20", minutes = 18),
        row("stroll", "Easy walk", "2026-10-20", minutes = 50, km = 4.2, hour = 18),
        row("empty", "Old session", "2026-09-01", minutes = 25),
    )
    private val search = DiarySearchModel(rows, plans::get, catalog, "en", now, zone)

    private fun ids(results: DiaryResults) = results.entries.filterIsInstance<DiaryEntry.Session>().map { it.row.id }

    @Test
    fun withoutAQueryOrFilterEverySessionShowsByDayNewestFirst() {
        val results = search.filter()
        assertEquals(listOf("legs", "stroll", "push", "empty"), ids(results))
        assertEquals(4, results.count)
        assertEquals("4 sessions", results.countLabel)
        assertEquals(
            listOf(day("2026-10-22"), day("2026-10-20"), day("2026-09-01")),
            results.entries.filterIsInstance<DiaryEntry.DayHeading>().map { it.dateMillis },
        )
    }

    @Test
    fun theQueryReadsTheSessionNameAndItsExercises() {
        assertEquals(listOf("legs"), ids(search.filter("lower")))
        assertEquals(listOf("legs"), ids(search.filter("squat")), "an exercise of the plan")
        assertEquals(listOf("legs"), ids(search.filter("SQUAT gobelet")), "accents, case and the other language")
        assertEquals(listOf("push"), ids(search.filter("press-up")), "an alias")
        assertEquals(emptyList(), ids(search.filter("zumba")))
        assertEquals("0 sessions", search.filter("zumba").countLabel)
    }

    @Test
    fun everyWordOfTheQueryMustMatch() {
        assertEquals(listOf("legs"), ids(search.filter("body squat")))
        assertEquals(emptyList(), ids(search.filter("body push-up squat")))
    }

    @Test
    fun equipmentUsesTheLibrarysRule() {
        assertEquals(listOf("legs"), ids(search.filter(filters = DiaryFilters(equipment = setOf(Equipment.DUMBBELL)))))
        assertEquals(listOf("stroll", "push"), ids(search.filter(filters = DiaryFilters(equipment = setOf(Equipment.BODYWEIGHT)))), "a walk needs nothing")
        assertEquals(listOf("stroll"), ids(search.filter(filters = DiaryFilters(equipment = setOf(Equipment.TREADMILL)))))
    }

    @Test
    fun focusAndZonesComeFromTheSessionsOwnPlan() {
        assertEquals(listOf("legs", "push"), ids(search.filter(filters = DiaryFilters(focus = setOf(ExerciseFocus.STRENGTH)))))
        assertEquals(listOf("stroll"), ids(search.filter(filters = DiaryFilters(focus = setOf(ExerciseFocus.CARDIO)))))
        assertEquals(listOf("stroll", "push"), ids(search.filter(filters = DiaryFilters(zones = setOf("pectoral")))), "a walk works the whole body")
        assertEquals(listOf("legs", "stroll"), ids(search.filter(filters = DiaryFilters(zones = setOf("quads")))))
        assertEquals(emptyList(), ids(search.filter(filters = DiaryFilters(zones = setOf("pectoral"), focus = setOf(ExerciseFocus.MOBILITY)))))
    }

    @Test
    fun durationAndDistanceKeepTheRangesTicked() {
        assertEquals(listOf("legs", "empty"), ids(search.filter(filters = DiaryFilters(durations = setOf(DurationRange.FROM_20_TO_30, DurationRange.FROM_30_TO_45)))))
        assertEquals(listOf("stroll"), ids(search.filter(filters = DiaryFilters(durations = setOf(DurationRange.OVER_45)))))
        assertEquals(listOf("stroll"), ids(search.filter(filters = DiaryFilters(distances = setOf(DistanceRange.FROM_3_TO_5)))))
        assertEquals(emptyList(), ids(search.filter(filters = DiaryFilters(distances = setOf(DistanceRange.UNDER_3)))), "no distance is not under 3 km")
    }

    @Test
    fun aRangeStartsAtItsLowerBoundAndStopsBeforeTheUpperOne() {
        assertEquals(true, 30 * 60L in DurationRange.FROM_30_TO_45)
        assertEquals(false, 30 * 60L in DurationRange.FROM_20_TO_30)
        assertEquals(true, 3000.0 in DistanceRange.FROM_3_TO_5)
        assertEquals(false, 3000.0 in DistanceRange.UNDER_3)
    }

    @Test
    fun filtersNarrowTogetherAndWithTheQuery() {
        val strength = DiaryFilters(focus = setOf(ExerciseFocus.STRENGTH))
        assertEquals(listOf("push"), ids(search.filter(filters = strength.copy(durations = setOf(DurationRange.UNDER_20)))))
        assertEquals(listOf("legs"), ids(search.filter("body", strength.copy(equipment = setOf(Equipment.DUMBBELL)))))
    }

    @Test
    fun sheetsListWhatSessionsHaveWithTheirCounts() {
        assertEquals(listOf(Equipment.BODYWEIGHT, Equipment.DUMBBELL, Equipment.KETTLEBELL, Equipment.TREADMILL), search.equipmentOptions.map { it.equipment })
        assertEquals(listOf(ExerciseFocus.STRENGTH, ExerciseFocus.CARDIO), search.focusOptions.map { it.value }.take(2))
        assertEquals(listOf(1, 1, 1, 1), search.durationOptions.map { it.count }, "18, 25, 36 and 50 minutes")
        assertEquals(listOf(0, 1, 0, 0), search.distanceOptions.map { it.count })
        assertEquals("1 session", search.durationOptions.first().countLabel)
    }
}
