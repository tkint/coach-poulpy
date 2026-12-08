package ch.coachpoulpy.shared

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Where a steps count comes from: measured by the phone, or calculated from a foot pod's cadence. */
enum class StepsSource { PHONE_PEDOMETER, CADENCE_ESTIMATE }

object StepsSources {
    /**
     * The source Live uses for steps. [choice] null is automatic, which prefers a measured source
     * (the phone pedometer) over the cadence estimate. A choice that is not available falls back to automatic.
     */
    fun pick(choice: StepsSource?, available: Set<StepsSource>): StepsSource? {
        if (choice != null && choice in available) return choice
        return StepsSource.entries.firstOrNull { it in available }
    }
}

/**
 * The length of one step in metres, worked out from the profile height until the user calibrates it
 * by walking a known distance. Stored apart from the profile, so calibrating never edits their height.
 */
class StrideLength(private val memory: KeyValueStore, private val heightCm: () -> Double?) {
    /** Calibrated length, else from the height, else null when neither is known. */
    val meters: Double?
        get() = calibrated ?: heightCm()?.let { fromHeight(it) }

    val isCalibrated: Boolean get() = calibrated != null

    private val calibrated: Double?
        get() = memory.getString(KEY)?.toDoubleOrNull()?.takeIf { it in PLAUSIBLE }

    /** [steps] counted over [distanceMeters]; ignored when the result is not a human stride. */
    fun calibrate(steps: Int, distanceMeters: Double): Boolean {
        if (steps <= 0) return false
        val stride = distanceMeters / steps
        if (stride !in PLAUSIBLE) return false
        memory.putString(KEY, stride.toString())
        return true
    }

    /** Back to the length from the height. */
    fun resetCalibration() = memory.putString(KEY, null)

    companion object {
        private const val KEY = "devices.strideMeters"
        private val PLAUSIBLE = 0.2..2.0

        /** A walking stride is about 0.47 of the height. */
        fun fromHeight(heightCm: Double): Double = (heightCm / 100 * 0.47 * 100).roundToInt() / 100.0
    }
}

/**
 * Steps calculated from a foot pod: its cadence over time. A reading without cadence falls
 * back to the distance covered at the speed, divided by the [stride] length.
 */
class CadenceSteps(private val stride: () -> Double?) {
    private var total = 0.0
    private var last: Instant? = null
    private var lastCadence: Int? = null
    private var lastSpeedKmh: Double? = null

    val steps: Int get() = total.roundToInt()

    fun add(at: Instant, cadenceSpm: Int?, speedKmh: Double?) {
        val previous = last
        if (previous != null) {
            // A longer gap is a pause or a lost connection, not walking.
            val seconds = (at - previous).coerceIn(Duration.ZERO, MAX_GAP).inWholeMilliseconds / 1000.0
            val cadence = lastCadence
            val speed = lastSpeedKmh
            val stepLength = stride()
            total += when {
                cadence != null -> cadence * seconds / 60
                speed != null && stepLength != null -> speed / 3.6 * seconds / stepLength
                else -> 0.0
            }
        }
        last = at
        lastCadence = cadenceSpm
        lastSpeedKmh = speedKmh
    }

    fun reset() {
        total = 0.0
        last = null
        lastCadence = null
        lastSpeedKmh = null
    }

    private companion object {
        val MAX_GAP = 3.seconds
    }
}

/** One value a source reported, for the comparison charts. */
data class SourceSample(val at: Instant, val value: Double) {
    /** [at] in epoch milliseconds, for Swift. */
    val atMillis: Long get() = at.toEpochMilliseconds()
}

/** The two sources that disagree most on a quantity: [percent] is of the larger of the two. */
data class BiggestGap(val higherKey: String, val lowerKey: String, val difference: Double, val percent: Double)

/**
 * What each source reported for each quantity since the session started, so the apps can draw
 * them on one chart and show the biggest gap. Keys are device keys, or a name for the phone itself.
 */
class SourceHistory {
    private val series = mutableMapOf<Pair<String, Quantity>, MutableList<SourceSample>>()

    fun record(key: String, quantity: Quantity, at: Instant, value: Double) {
        series.getOrPut(key to quantity) { mutableListOf() } += SourceSample(at, value)
    }

    fun series(quantity: Quantity): Map<String, List<SourceSample>> =
        series.filterKeys { it.second == quantity }.mapKeys { it.key.first }

    /** The latest values of two sources disagree most: null with fewer than two sources. */
    fun biggestGap(quantity: Quantity): BiggestGap? {
        val latest = series(quantity).mapValues { it.value.last().value }.entries.sortedBy { it.value }
        if (latest.size < 2) return null
        val low = latest.first()
        val high = latest.last()
        val difference = high.value - low.value
        val percent = if (abs(high.value) < 1e-9) 0.0 else difference / abs(high.value) * 100
        return BiggestGap(high.key, low.key, difference, percent)
    }

    fun clear() = series.clear()
}

/** How steadily a device sends: readings a second over the last few seconds, and how often it went quiet. */
data class SignalQuality(val updatesPerSecond: Double, val gaps: Int)

/** Measures [SignalQuality] from the instants readings arrived at. */
class SignalMeter {
    private val recent = ArrayDeque<Instant>()
    private var last: Instant? = null
    private var gaps = 0

    fun add(at: Instant) {
        last?.let { if (at - it > GAP) gaps++ }
        last = at
        recent += at
        trim(at)
    }

    /** Null before the first reading. Readings older than [WINDOW] no longer count. */
    fun quality(now: Instant): SignalQuality? {
        if (last == null) return null
        trim(now)
        val rate = if (recent.size < 2) 0.0 else {
            val seconds = (recent.last() - recent.first()).inWholeMilliseconds / 1000.0
            if (seconds <= 0) 0.0 else (recent.size - 1) / seconds
        }
        return SignalQuality((rate * 10).roundToInt() / 10.0, gaps)
    }

    private fun trim(now: Instant) {
        while (recent.isNotEmpty() && now - recent.first() > WINDOW) recent.removeFirst()
    }

    companion object {
        /** No reading for longer than this is a gap. */
        val GAP = 3.seconds
        val WINDOW = 10.seconds
    }
}

internal object Sharing {
    /** How long a connected device may stay silent on a quantity before it reads as not sharing it. */
    val GRACE = 10.seconds

    /** [lastReading] null: nothing yet since [connectedAt]. */
    fun silent(connectedAt: Instant, lastReading: Instant?, now: Instant): Boolean =
        now - (lastReading ?: connectedAt) > GRACE
}

/** What a row of a live data card stands for. */
enum class RowKind { AUTOMATIC, DEVICE, PHONE_PEDOMETER, CADENCE_ESTIMATE, HEALTH_APP }

/** How a number was obtained: read from a device or sensor, or calculated from another number. */
enum class Origin { MEASURED, CALCULATED }

/**
 * One choice in a live data card. [key] is what [DevicesModel.setSource] takes: a device key, [DevicesModel.PEDOMETER],
 * [DevicesModel.ESTIMATE] or [DevicesModel.HEALTH_APP]; null for the automatic row, whose [name] and [via] say what it picks right now.
 * [value] is in the quantity's base unit (km/h, bpm, spm, %, kcal, W, steps); the apps convert it.
 */
data class SourceRowUi(
    val kind: RowKind,
    val key: String?,
    val name: String,
    val origin: Origin,
    val value: Double?,
    /** Seconds since the last reading, null before the first. */
    val ageSeconds: Double?,
    val selected: Boolean,
    /** For the automatic row: the kind of the row it picks. */
    val via: RowKind? = null,
    /** False for an added device that isn't connected now: listed so it can be picked, with no value. */
    val connected: Boolean = true,
)

/** One card of Settings › Live data: every source of a number, one of them picked. */
data class LiveDataCardUi(
    val quantity: Quantity,
    val rows: List<SourceRowUi>,
    /** Several sources: the card opens a details screen to compare them. */
    val hasDetails: Boolean,
)

/** A source's values over the last [LiveDataDetailsUi.WINDOW_SECONDS] seconds, oldest first, for the comparison chart. */
data class SourceSeriesUi(val key: String, val name: String, val chosen: Boolean, val points: List<SourceSample>)

data class LiveDataDetailsUi(
    val card: LiveDataCardUi,
    val series: List<SourceSeriesUi>,
    /** Between the two sources that disagree most right now. */
    val gap: BiggestGap?,
    val strideMeters: Double?,
    val strideCalibrated: Boolean,
) {
    companion object {
        const val WINDOW_SECONDS = 60
    }
}
