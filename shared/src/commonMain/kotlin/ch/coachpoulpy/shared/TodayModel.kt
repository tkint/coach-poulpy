package ch.coachpoulpy.shared

import ch.coachpoulpy.core.model.StepHour
import ch.coachpoulpy.data.local.LocalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Turns the phone's step counter, which counts from when the phone started, into steps per local hour. Each reading
 * adds what was walked since the one before to the hour it arrives in; a lower total means the phone restarted.
 */
class StepCounter(
    private val store: LocalStore,
    private val memory: KeyValueStore,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    fun record(total: Long, at: Instant) {
        val last = memory.getString(KEY)?.toLongOrNull()
        memory.putString(KEY, total.toString())
        if (last == null) return
        val walked = if (total >= last) total - last else total
        if (walked <= 0) return
        val local = at.toLocalDateTime(zone())
        store.addSteps(local.date, local.hour, walked)
    }

    /**
     * Adds [steps] walked in the local hour of [atEpochMillis], for a phone that keeps its own history (iOS's motion
     * data), which the app reads back hour by hour instead of a running total.
     */
    fun add(steps: Long, atEpochMillis: Long) {
        if (steps <= 0) return
        val local = Instant.fromEpochMilliseconds(atEpochMillis).toLocalDateTime(zone())
        store.addSteps(local.date, local.hour, steps)
    }

    private companion object {
        const val KEY = "steps.counterTotal"
    }
}

/** Today's steps: the total, what the past week usually had by this hour, and each hour's count. */
data class TodaySteps(val total: Long, val usualByNow: Long?, val perHour: List<Long>) {
    companion object {
        /** Days the usual is taken over, before today. */
        const val USUAL_DAYS = 7

        fun of(hours: List<StepHour>, now: LocalDateTime): TodaySteps {
            val today = now.date
            val perHour = List(24) { h -> hours.filter { it.day == today && it.hour == h }.sumOf { it.steps } }
            val past = (1..USUAL_DAYS).map { today.minus(DatePeriod(days = it)) }
                .map { day -> hours.filter { it.day == day } }
                .filter { it.isNotEmpty() }
                .map { day -> day.filter { it.hour <= now.hour }.sumOf { it.steps } }
            return TodaySteps(perHour.sum(), past.takeIf { it.isNotEmpty() }?.let { it.sum() / it.size }, perHour)
        }
    }
}

/**
 * What a health app (Health Connect, Apple Health) has: steps by hour over the past week, steps by day over the past
 * year, and today's totals.
 */
data class HealthDay(
    val hours: List<StepHour>,
    val days: Map<LocalDate, Long>,
    val activeKcal: Int?,
    val distanceMeters: Double?,
    val restingHeartRate: Int?,
) {
    companion object {
        /**
         * For Swift, which reads Apple Health in epoch milliseconds: steps by the hour and by the day that start at each
         * of [hourStarts] and [dayStarts], placed in the phone's local time.
         */
        fun of(
            hourStarts: List<Long>,
            hourSteps: List<Long>,
            dayStarts: List<Long>,
            daySteps: List<Long>,
            activeKcal: Double?,
            distanceMeters: Double?,
            restingHeartRate: Double?,
        ): HealthDay = of(hourStarts, hourSteps, dayStarts, daySteps, activeKcal, distanceMeters, restingHeartRate, TimeZone.currentSystemDefault())

        internal fun of(
            hourStarts: List<Long>,
            hourSteps: List<Long>,
            dayStarts: List<Long>,
            daySteps: List<Long>,
            activeKcal: Double?,
            distanceMeters: Double?,
            restingHeartRate: Double?,
            zone: TimeZone,
        ): HealthDay {
            fun local(millis: Long) = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)
            return HealthDay(
                hours = hourStarts.zip(hourSteps).map { (start, steps) -> local(start).let { StepHour(it.date, it.hour, steps) } },
                days = dayStarts.zip(daySteps).associate { (start, steps) -> local(start).date to steps },
                activeKcal = activeKcal?.toInt(),
                distanceMeters = distanceMeters,
                restingHeartRate = restingHeartRate?.toInt(),
            )
        }
    }
}

/** What You's Today cards show; a null value has nothing to show yet. */
data class TodayState(
    /** The heart rate the chosen source sends now, while a device is connected. */
    val heartRate: Int?,
    /** From a health app only: it needs readings through the day and night. */
    val restingHeartRate: Int?,
    val steps: TodaySteps?,
    /** Steps by day over the past year, for the Steps page's 7 days, 30 days and Year. */
    val stepsByDay: Map<LocalDate, Long>,
    /** Walked today: the steps times the stride. */
    val distanceMeters: Double?,
    /** Active energy, from a health app only: the phone alone doesn't measure it. */
    val energyKcal: Int?,
    /** Where today's steps come from: [DevicesModel.PEDOMETER] or [TodayModel.HEALTH]. */
    val stepsSource: String?,
)

/**
 * You's Today section (#585): heart rate from the devices, and the day's steps, distance and energy from a connected
 * health app, else steps and distance from the steps the phone counted. Only what is measured is shown: without a
 * health app there is no energy and no resting heart rate.
 */
class TodayModel(
    store: LocalStore,
    private val devices: DevicesModel,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private fun now() = clock.now().toLocalDateTime(zone())
    private val health = MutableStateFlow<HealthDay?>(null)

    /** What the health app has for today, read by the app; null when none is connected. */
    fun reportHealth(day: HealthDay?) {
        health.value = day
        devices.reportHealthSteps(day?.let { TodaySteps.of(it.hours, now()).total })
    }

    val state: StateFlow<TodayState> = combine(
        store.stepHours(now().date.minus(DatePeriod(years = 1))),
        devices.state,
        health,
    ) { phoneHours, live, health ->
        val heartRate = live.liveData.firstOrNull { it.quantity == Quantity.HEART_RATE }?.rows?.firstOrNull { it.selected }?.value?.toInt()
        if (health != null) {
            return@combine TodayState(
                heartRate = heartRate,
                restingHeartRate = health.restingHeartRate,
                steps = TodaySteps.of(health.hours, now()),
                stepsByDay = health.days,
                distanceMeters = health.distanceMeters,
                energyKcal = health.activeKcal,
                stepsSource = HEALTH,
            )
        }
        val steps = TodaySteps.of(phoneHours, now()).takeIf { phoneHours.isNotEmpty() }
        val distance = steps?.let { s -> devices.stride.meters?.let { it * s.total } }
        TodayState(
            heartRate = heartRate,
            restingHeartRate = null,
            steps = steps,
            stepsByDay = phoneHours.groupBy { it.day }.mapValues { (_, hours) -> hours.sumOf { it.steps } },
            distanceMeters = distance,
            energyKcal = null,
            stepsSource = steps?.let { DevicesModel.PEDOMETER },
        )
    }.stateIn(scope, SharingStarted.Eagerly, TodayState(null, null, null, emptyMap(), null, null, null))

    /** The latest state, for Swift, which cannot read a StateFlow's typed value. */
    val current: TodayState get() = state.value

    /** Callback form of [state] for Swift. Returns a handle to stop watching. */
    fun watch(onChange: (TodayState) -> Unit): Cancellable = state.watchIn(scope, onChange)

    companion object {
        /** The steps source when a health app (Health Connect, Apple Health) counts them. */
        const val HEALTH = DevicesModel.HEALTH_APP
    }
}


/** The Steps page's tabs. */
enum class StepsPeriod { TODAY, DAYS_7, DAYS_30, YEAR }

/** How long each bar of the Steps chart is. */
enum class StepsBarUnit { HOUR, DAY, MONTH }

/**
 * The Steps page's chart: a bar per hour of today, per day of the last 7 or 30 days, or per month of the last year.
 * [starts] is the day (or the first of the month) each bar begins; for hours it is today. [currentIndex] is now's bar.
 */
data class StepsChart(val unit: StepsBarUnit, val starts: List<LocalDate>, val steps: List<Long>, val currentIndex: Int) {
    val total: Long get() = steps.sum()

    /** [starts] at local midnight in epoch milliseconds, for Swift's date formatting. */
    val startMillis: List<Long> get() = starts.map { it.atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds() }

    companion object {
        /** For Swift: the chart as of now, in the phone's time zone. */
        fun now(period: StepsPeriod, today: TodaySteps?, byDay: Map<LocalDate, Long>): StepsChart =
            of(period, today, byDay, Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()))

        fun of(period: StepsPeriod, today: TodaySteps?, byDay: Map<LocalDate, Long>, now: LocalDateTime): StepsChart {
            val date = now.date
            return when (period) {
                StepsPeriod.TODAY -> StepsChart(StepsBarUnit.HOUR, List(24) { date }, today?.perHour ?: List(24) { 0L }, now.hour)
                StepsPeriod.DAYS_7, StepsPeriod.DAYS_30 -> {
                    val count = if (period == StepsPeriod.DAYS_7) 7 else 30
                    val days = (count - 1 downTo 0).map { date.minus(DatePeriod(days = it)) }
                    StepsChart(StepsBarUnit.DAY, days, days.map { byDay[it] ?: 0L }, days.lastIndex)
                }
                StepsPeriod.YEAR -> {
                    val thisMonth = LocalDate(date.year, date.month, 1)
                    val months = (11 downTo 0).map { thisMonth.minus(DatePeriod(months = it)) }
                    val steps = months.map { start ->
                        val end = start.plus(1, DateTimeUnit.MONTH)
                        byDay.filterKeys { it >= start && it < end }.values.sum()
                    }
                    StepsChart(StepsBarUnit.MONTH, months, steps, months.lastIndex)
                }
            }
        }
    }
}
