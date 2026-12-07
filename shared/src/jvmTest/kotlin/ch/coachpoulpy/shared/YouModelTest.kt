package ch.coachpoulpy.shared

import kotlin.test.Test
import kotlinx.datetime.toLocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

class YouModelTest {
    private val zone = TimeZone.UTC
    // Saturday 24 October 2026, noon.
    private val now = Instant.parse("2026-10-24T12:00:00Z")

    private fun row(id: String, date: String, minutes: Int = 30, meters: Double? = null, steps: Int? = null) = SessionRow(
        id = id, title = id, kind = SessionKind.WORKOUT, formatLabel = null,
        startedAtMillis = LocalDate.parse(date).atStartOfDayIn(zone).toEpochMilliseconds() + 9 * 3_600_000L,
        activeSeconds = minutes * 60L, setsDone = null, setsSkipped = null, setsPlanned = null, distanceMeters = meters,
        averageSpeedKmh = null, averageHeartRateBpm = null, maxHeartRateBpm = null, energyKcal = null, estimatedSteps = steps,
    )

    private val rows = listOf(
        row("today", "2026-10-24", 20, 3000.0),
        row("sixDaysAgo", "2026-10-18", 40),
        row("sevenDaysAgo", "2026-10-17", 50, 5200.0),
        row("twentyNineDaysAgo", "2026-09-25", 60),
        row("thirtyDaysAgo", "2026-09-24", 70, 8000.0),
        row("lastYear", "2025-10-25", 10),
        row("overAYear", "2025-10-24", 15),
    )

    @Test
    fun sevenDaysCountTodayAndTheSixBefore() {
        val stats = PeriodStats.of(rows, StatsPeriod.DAYS_7, now, zone)
        assertEquals(2, stats.sessions)
        assertEquals(60 * 60L, stats.activeSeconds)
        assertEquals(3000.0, stats.distanceMeters)
    }

    @Test
    fun thirtyDaysStopTheDayBeforeTheThirtiethDayAgo() {
        val stats = PeriodStats.of(rows, StatsPeriod.DAYS_30, now, zone)
        assertEquals(4, stats.sessions)
        assertEquals(170 * 60L, stats.activeSeconds)
        assertEquals(5200.0, stats.longestRunMeters)
    }

    @Test
    fun aYearKeepsTheSameDateLastYearPlusOne() {
        assertEquals(6, PeriodStats.of(rows, StatsPeriod.YEAR, now, zone).sessions)
    }

    @Test
    fun allTimeCountsEverySessionAndPicksTheLongestRun() {
        val stats = PeriodStats.of(rows, StatsPeriod.ALL_TIME, now, zone)
        assertEquals(7, stats.sessions)
        assertEquals(8000.0, stats.longestRunMeters)
        assertEquals(rows.first { it.id == "thirtyDaysAgo" }.startedAtMillis, stats.longestRunMillis)
    }

    @Test
    fun noDistanceMeansNoLongestRun() {
        val stats = PeriodStats.of(listOf(row("a", "2026-10-24")), StatsPeriod.ALL_TIME, now, zone)
        assertNull(stats.longestRunMeters)
        assertNull(stats.longestRunMillis)
    }

    @Test
    fun aSessionInTheFutureIsNotCounted() {
        assertEquals(0, PeriodStats.of(listOf(row("later", "2026-10-25")), StatsPeriod.ALL_TIME, now, zone).sessions)
    }

    @Test
    fun blocksComeBackInTheSavedOrderWithWhatWasSwitchedOff() {
        val saved = StatBlocks.write(listOf(StatBlockChoice(StatBlock.RECORDS_AND_WEIGHT, false), StatBlockChoice(StatBlock.SESSIONS_AND_TIME, true)))
        assertEquals("records:0,sessions:1", saved)
        // The blocks missing from the saved text come last, shown.
        assertEquals(
            listOf(StatBlockChoice(StatBlock.RECORDS_AND_WEIGHT, false), StatBlockChoice(StatBlock.SESSIONS_AND_TIME, true), StatBlockChoice(StatBlock.TIME_GRAPH, true), StatBlockChoice(StatBlock.DISTANCE_GRAPH, true), StatBlockChoice(StatBlock.STEPS_GRAPH, true)),
            StatBlocks.parse(saved),
        )
    }

    @Test
    fun nothingSavedShowsEveryBlockInTheDefaultOrder() {
        assertEquals(StatBlocks.DEFAULT, StatBlocks.parse(null))
        assertEquals(StatBlocks.DEFAULT, StatBlocks.parse("nonsense"))
    }

    @Test
    fun aBlockMissingFromTheSavedTextIsAddedLastAndShown() {
        assertEquals(
            listOf(StatBlockChoice(StatBlock.RECORDS_AND_WEIGHT, false), StatBlockChoice(StatBlock.SESSIONS_AND_TIME, true), StatBlockChoice(StatBlock.TIME_GRAPH, true), StatBlockChoice(StatBlock.DISTANCE_GRAPH, true), StatBlockChoice(StatBlock.STEPS_GRAPH, true)),
            StatBlocks.parse("records:0,gone:1"),
        )
    }

    @Test
    fun movingABlockPutsItAtThatPlace() {
        val moved = StatBlocks.move(StatBlocks.DEFAULT, StatBlock.RECORDS_AND_WEIGHT, 0)
        assertEquals(listOf(StatBlock.RECORDS_AND_WEIGHT, StatBlock.SESSIONS_AND_TIME, StatBlock.TIME_GRAPH, StatBlock.DISTANCE_GRAPH, StatBlock.STEPS_GRAPH), moved.map { it.block })
        assertEquals(StatBlocks.DEFAULT, StatBlocks.move(moved, StatBlock.RECORDS_AND_WEIGHT, 5))
    }

    @Test
    fun switchingABlockOffKeepsItsPlace() {
        val off = StatBlocks.show(StatBlocks.DEFAULT, StatBlock.SESSIONS_AND_TIME, false)
        assertEquals(listOf(false, true, true, true, true), off.map { it.shown })
    }

    @Test
    fun eachGraphIsItsOwnBlockAfterSessionsAndTimeByDefault() {
        assertEquals(listOf(StatBlock.SESSIONS_AND_TIME, StatBlock.TIME_GRAPH, StatBlock.DISTANCE_GRAPH, StatBlock.STEPS_GRAPH, StatBlock.RECORDS_AND_WEIGHT), StatBlocks.DEFAULT.map { it.block })
    }

    @Test
    fun theStepsChartTakesTheStepsCountedThroughTheDayOverTheSessionsSteps() {
        val today = now.toLocalDateTime(zone).date
        val bars = PeriodBars.of(rows, StatsPeriod.DAYS_7, now, zone, mapOf(today to 8000L)).bars
        assertEquals(8000L, bars.last().steps)
        // A day Today didn't count keeps its sessions' steps, none here.
        assertEquals(0L, bars.first().steps)
    }

    @Test
    fun sevenDaysDrawABarPerDayEndingToday() {
        val bars = PeriodBars.of(rows, StatsPeriod.DAYS_7, now, zone)
        assertEquals(BarUnit.DAY, bars.unit)
        assertEquals(7, bars.bars.size)
        assertEquals(40 * 60L, bars.bars.first().activeSeconds)
        assertEquals(20 * 60L, bars.bars.last().activeSeconds)
        assertEquals(3000.0, bars.bars.last().distanceMeters)
        assertEquals(0L, bars.bars[1].activeSeconds)
    }

    @Test
    fun thirtyDaysDrawABarPerDayEndingToday() {
        val bars = PeriodBars.of(rows, StatsPeriod.DAYS_30, now, zone)
        assertEquals(BarUnit.DAY, bars.unit)
        assertEquals(30, bars.bars.size)
        assertEquals(LocalDate.parse("2026-09-25").atStartOfDayIn(zone).toEpochMilliseconds(), bars.bars.first().startMillis)
        assertEquals(LocalDate.parse("2026-10-24").atStartOfDayIn(zone).toEpochMilliseconds(), bars.bars.last().startMillis)
        // Today 20, 6 days ago 40, 7 days ago 50 and 29 days ago 60; the session 30 days ago is out.
        assertEquals(170L, bars.bars.sumOf { it.activeSeconds } / 60)
        assertEquals(60L, bars.bars.first().activeSeconds / 60)
        assertEquals(20L, bars.bars.last().activeSeconds / 60)
    }

    @Test
    fun aYearDrawsTwelveMonthsEndingWithThisOne() {
        val bars = PeriodBars.of(rows, StatsPeriod.YEAR, now, zone)
        assertEquals(BarUnit.MONTH, bars.unit)
        assertEquals(12, bars.bars.size)
        assertEquals(LocalDate.parse("2025-11-01").atStartOfDayIn(zone).toEpochMilliseconds(), bars.bars.first().startMillis)
        // October 2026: today 20 + 40 + 50.
        assertEquals(110 * 60L, bars.bars.last().activeSeconds)
        assertEquals(8200.0, bars.bars.last().distanceMeters)
    }

    @Test
    fun allTimeDrawsAYearPerBarFromTheFirstSession() {
        val bars = PeriodBars.of(rows, StatsPeriod.ALL_TIME, now, zone)
        assertEquals(BarUnit.YEAR, bars.unit)
        assertEquals(2, bars.bars.size)
        assertEquals(25 * 60L, bars.bars.first().activeSeconds)
        assertEquals(240 * 60L, bars.bars.last().activeSeconds)
    }

    @Test
    fun withoutSessionsAllTimeDrawsOneEmptyBarForThisYear() {
        val bars = PeriodBars.of(emptyList(), StatsPeriod.ALL_TIME, now, zone)
        assertEquals(listOf(0L), bars.bars.map { it.activeSeconds })
    }

    @Test
    fun aSessionInTheFutureIsNotDrawn() {
        val bars = PeriodBars.of(listOf(row("later", "2026-10-25")), StatsPeriod.DAYS_7, now, zone)
        assertEquals(0L, bars.bars.sumOf { it.activeSeconds })
    }

    @Test
    fun theShortestSessionKeepsItsSeconds() {
        val blink = row("blink", "2026-10-24", minutes = 0).copy(activeSeconds = 4)
        assertEquals(4L, PeriodStats.of(listOf(blink), StatsPeriod.DAYS_7, now, zone).activeSeconds)
        val bar = PeriodBars.of(listOf(blink), StatsPeriod.DAYS_7, now, zone).bars.last()
        assertEquals(1, bar.sessions)
        assertEquals(4L, bar.activeSeconds)
    }

    @Test
    fun noActivityIsZeroSeconds() {
        assertEquals(0L, PeriodBars.of(emptyList(), StatsPeriod.DAYS_7, now, zone).bars.last().activeSeconds)
    }

    @Test
    fun aBarAddsUpTheStepsOfItsSessionsAndASessionWithoutStepsAddsNone() {
        val withSteps = listOf(
            row("morning", "2026-10-24", steps = 4200),
            row("evening", "2026-10-24", steps = 3100),
            row("noSteps", "2026-10-23", meters = 2000.0),
        )
        val bars = PeriodBars.of(withSteps, StatsPeriod.DAYS_7, now, zone).bars
        assertEquals(7300L, bars.last().steps)
        assertEquals(0L, bars[bars.lastIndex - 1].steps)
    }

    @Test
    fun stepsFollowTheSameBarsAsTheOtherGraphsForYearAndAllTime() {
        val withSteps = listOf(row("a", "2026-10-24", steps = 5000), row("b", "2026-10-02", steps = 2500), row("c", "2025-03-05", steps = 900))
        assertEquals(7500L, PeriodBars.of(withSteps, StatsPeriod.YEAR, now, zone).bars.last().steps)
        assertEquals(listOf(900L, 7500L), PeriodBars.of(withSteps, StatsPeriod.ALL_TIME, now, zone).bars.map { it.steps })
    }
}
