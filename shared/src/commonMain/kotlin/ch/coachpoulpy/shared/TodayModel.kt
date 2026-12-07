package ch.coachpoulpy.shared

import ch.coachpoulpy.core.model.BodyMetric
import ch.coachpoulpy.core.model.StepHour
import ch.coachpoulpy.data.local.LocalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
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

/** A day as a health app (Health Connect, Apple Health) has it: steps by hour over the past week, and today's totals. */
data class HealthDay(
    val hours: List<StepHour>,
    val activeKcal: Int?,
    val distanceMeters: Double?,
    val restingHeartRate: Int?,
)

/** What You's Today cards show; a null value has nothing to show yet. */
data class TodayState(
    /** The heart rate the chosen source sends now, while a device is connected. */
    val heartRate: Int?,
    /** From a health app only: it needs readings through the day and night. */
    val restingHeartRate: Int?,
    val steps: TodaySteps?,
    /** Walked today: the steps times the stride. */
    val distanceMeters: Double?,
    /** Estimated from the distance walked and the latest weight. */
    val energyKcal: Int?,
    /** Where today's steps come from: [DevicesModel.PEDOMETER] or [TodayModel.HEALTH]. */
    val stepsSource: String?,
)

/**
 * You's Today section (#585): heart rate from the devices, and the day's steps, distance and energy from a connected
 * health app, else from the steps the phone counted. Without a health app, energy is an estimate: about
 * [KCAL_PER_KG_KM] kilocalories per kilogram per kilometre walked, and there is no resting heart rate.
 */
class TodayModel(
    store: LocalStore,
    private val devices: DevicesModel,
    scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private fun now() = clock.now().toLocalDateTime(zone())
    private val health = MutableStateFlow<HealthDay?>(null)

    /** What the health app has for today, read by the app; null when none is connected. */
    fun reportHealth(day: HealthDay?) {
        health.value = day
    }

    val state: StateFlow<TodayState> = combine(
        store.stepHours(now().date.minus(DatePeriod(days = TodaySteps.USUAL_DAYS))),
        store.bodyMeasurements(BodyMetric.WEIGHT),
        devices.state,
        health,
    ) { phoneHours, weights, live, health ->
        val heartRate = live.liveData.firstOrNull { it.quantity == Quantity.HEART_RATE }?.rows?.firstOrNull { it.selected }?.value?.toInt()
        if (health != null) {
            return@combine TodayState(
                heartRate = heartRate,
                restingHeartRate = health.restingHeartRate,
                steps = TodaySteps.of(health.hours, now()),
                distanceMeters = health.distanceMeters,
                energyKcal = health.activeKcal,
                stepsSource = HEALTH,
            )
        }
        val steps = TodaySteps.of(phoneHours, now()).takeIf { phoneHours.isNotEmpty() }
        val distance = steps?.let { s -> devices.stride.meters?.let { it * s.total } }
        val weight = weights.maxByOrNull { it.day }?.value
        TodayState(
            heartRate = heartRate,
            restingHeartRate = null,
            steps = steps,
            distanceMeters = distance,
            energyKcal = if (distance != null && weight != null) (distance / 1000 * weight * KCAL_PER_KG_KM).toInt() else null,
            stepsSource = steps?.let { DevicesModel.PEDOMETER },
        )
    }.stateIn(scope, SharingStarted.Eagerly, TodayState(null, null, null, null, null, null))

    companion object {
        const val KCAL_PER_KG_KM = 0.5
        /** The steps source when a health app (Health Connect, Apple Health) counts them. */
        const val HEALTH = "health"
    }
}

