package ch.coachpoulpy.shared

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** The top of a bar chart's scale. The charts draw gridlines at 0, half the top and the top, so values can be read off them. */
object ChartScale {
    /** The smallest 1, 2 or 5 times a power of ten that is at least [value]; 1 when [value] is 0 or less. */
    fun niceTop(value: Double): Double {
        if (value <= 0) return 1.0
        val magnitude = 10.0.pow(floor(log10(value)))
        val fraction = value / magnitude
        val step = when {
            fraction <= 1 -> 1.0
            fraction <= 2 -> 2.0
            fraction <= 5 -> 5.0
            else -> 10.0
        }
        return step * magnitude
    }

    private val SECONDS = longArrayOf(10, 20, 30, 60, 120, 300, 600, 1200, 1800, 3600)

    /** The top of a time scale: 10, 20 or 30 s, 1, 2, 5, 10, 20 or 30 min, 1 h, then 1, 2 or 5 times a power of ten hours. */
    fun niceTopSeconds(seconds: Long): Long {
        SECONDS.firstOrNull { it >= seconds }?.let { return it }
        return (niceTop(seconds / 3600.0) * 3600).roundToLong()
    }
}
