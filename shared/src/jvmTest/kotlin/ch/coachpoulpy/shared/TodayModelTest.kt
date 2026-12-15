package ch.coachpoulpy.shared

import ch.coachpoulpy.core.model.StepHour
import ch.coachpoulpy.data.local.DriverFactory
import ch.coachpoulpy.data.local.LocalStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TodayModelTest {
    private val day = LocalDate(2026, 12, 7)
    private fun at(hour: Int, minute: Int = 0) = LocalDateTime(2026, 12, 7, hour, minute).toInstant(TimeZone.UTC)

    @Test
    fun theFirstReadingOnlySetsWhereCountingStarts() = runBlocking {
        val store = LocalStore(DriverFactory())
        val counter = StepCounter(store, MemoryStore()) { TimeZone.UTC }
        counter.record(10_000, at(8))
        counter.record(10_250, at(8, 30))
        counter.record(10_400, at(9, 5))
        assertEquals(listOf(StepHour(day, 8, 250), StepHour(day, 9, 150)), store.stepHours(day).first())
    }

    @Test
    fun aLowerTotalMeansThePhoneRestartedAndCountsFromZero() = runBlocking {
        val store = LocalStore(DriverFactory())
        val counter = StepCounter(store, MemoryStore()) { TimeZone.UTC }
        counter.record(10_000, at(8))
        counter.record(120, at(8, 40))
        assertEquals(listOf(StepHour(day, 8, 120)), store.stepHours(day).first())
    }

    @Test
    fun todayAddsTheHoursAndTheUsualIsThePastDaysUpToThisHour() {
        val yesterday = LocalDate(2026, 12, 6)
        val before = LocalDate(2026, 12, 5)
        val hours = listOf(
            StepHour(before, 9, 1000), StepHour(before, 18, 5000),
            StepHour(yesterday, 8, 3000), StepHour(yesterday, 20, 4000),
            StepHour(day, 7, 600), StepHour(day, 9, 900),
        )
        val today = TodaySteps.of(hours, LocalDateTime(2026, 12, 7, 9, 30))
        assertEquals(1500, today.total)
        assertEquals(600, today.perHour[7])
        assertEquals(24, today.perHour.size)
        // Up to 9 o'clock: 1000 the day before yesterday, 3000 yesterday.
        assertEquals(2000, today.usualByNow)
    }

    @Test
    fun noPastDayMeansNoUsual() {
        assertNull(TodaySteps.of(listOf(StepHour(day, 9, 900)), LocalDateTime(2026, 12, 7, 10, 0)).usualByNow)
    }

    private fun clockAt(instant: Instant) = object : Clock { override fun now() = instant }

    @Test
    fun withoutAHealthAppTheDayComesFromThePhoneWithNoEnergy() = runTest {
        val store = LocalStore(DriverFactory())
        store.addSteps(day, 9, 2000)
        val devices = DevicesModel(FakeCentral(), MemoryStore(), backgroundScope)
        devices.setHeight(180.0)
        val today = TodayModel(store, devices, backgroundScope, clockAt(at(10))) { TimeZone.UTC }
        val state = today.state.first { it.steps != null }
        assertEquals(2000, state.steps!!.total)
        assertEquals(DevicesModel.PEDOMETER, state.stepsSource)
        // 0.47 × 180 cm, to the centimetre: 0.85 m a step.
        assertEquals(1700.0, state.distanceMeters!!, 0.5)
        assertNull(state.energyKcal)
        assertNull(state.restingHeartRate)
    }

    @Test
    fun aHealthAppReplacesThePhonesCount() = runTest {
        val store = LocalStore(DriverFactory())
        store.addSteps(day, 9, 2000)
        val devices = DevicesModel(FakeCentral(), MemoryStore(), backgroundScope)
        val today = TodayModel(store, devices, backgroundScope, clockAt(at(10))) { TimeZone.UTC }
        today.reportHealth(HealthDay(listOf(StepHour(day, 8, 5000)), mapOf(day to 5000L), activeKcal = 300, distanceMeters = 3500.0, restingHeartRate = 54))
        val state = today.state.first { it.stepsSource == TodayModel.HEALTH }
        assertEquals(5000, state.steps!!.total)
        assertEquals(300, state.energyKcal)
        assertEquals(54, state.restingHeartRate)
    }

    @Test
    fun aHealthAppIsAStepsSourceUntilItIsGone() = runTest {
        val devices = DevicesModel(FakeCentral(), MemoryStore(), backgroundScope)
        val today = TodayModel(LocalStore(DriverFactory()), devices, backgroundScope, clockAt(at(10))) { TimeZone.UTC }
        today.reportHealth(HealthDay(listOf(StepHour(day, 8, 5000)), mapOf(day to 5000L), null, null, null))
        val row = devices.state.value.liveData.single { it.quantity == Quantity.STEPS }.rows.single()
        assertEquals(RowKind.HEALTH_APP, row.kind)
        assertEquals(5000.0, row.value)
        today.reportHealth(null)
        assertTrue(devices.state.value.liveData.single { it.quantity == Quantity.STEPS }.rows.isEmpty())
    }

    @Test
    fun theYearAddsEachMonthsDaysAndEndsOnThisMonth() {
        val byDay = mapOf(LocalDate(2026, 12, 1) to 100L, LocalDate(2026, 12, 6) to 50L, LocalDate(2026, 1, 31) to 7L, LocalDate(2025, 12, 31) to 9L)
        val chart = StepsChart.of(StepsPeriod.YEAR, null, byDay, LocalDateTime(2026, 12, 7, 10, 0))
        assertEquals(12, chart.steps.size)
        assertEquals(150, chart.steps.last())
        assertEquals(7, chart.steps.first())
        assertEquals(LocalDate(2026, 1, 1), chart.starts.first())
    }

    @Test
    fun sevenDaysEndOnToday() {
        val chart = StepsChart.of(StepsPeriod.DAYS_7, null, mapOf(day to 300L, LocalDate(2026, 12, 1) to 20L), LocalDateTime(2026, 12, 7, 10, 0))
        assertEquals(listOf(20L, 0, 0, 0, 0, 0, 300), chart.steps)
        assertEquals(6, chart.currentIndex)
    }

    @Test
    fun aHealthDayFromSwiftIsPlacedInLocalTime() {
        val nine = at(9).toEpochMilliseconds()
        val midnight = LocalDateTime(2026, 12, 7, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        val health = HealthDay.of(listOf(nine), listOf(700L), listOf(midnight), listOf(4000L), 210.6, 2500.0, 55.0, TimeZone.UTC)
        assertEquals(listOf(StepHour(day, 9, 700)), health.hours)
        assertEquals(mapOf(day to 4000L), health.days)
        assertEquals(210, health.activeKcal)
        assertEquals(55, health.restingHeartRate)
    }

    @Test
    fun stepsAddedFromAnHourlyHistoryGoToTheirHour() = runTest {
        val store = LocalStore(DriverFactory())
        val counter = StepCounter(store, MemoryStore()) { TimeZone.UTC }
        counter.add(300, at(9).toEpochMilliseconds())
        counter.add(200, at(9).toEpochMilliseconds())
        assertEquals(listOf(StepHour(day, 9, 500)), store.stepHours(day).first())
    }
}
