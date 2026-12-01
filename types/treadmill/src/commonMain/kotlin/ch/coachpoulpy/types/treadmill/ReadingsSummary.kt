package ch.coachpoulpy.types.treadmill

import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.core.model.OccurrenceId
import ch.coachpoulpy.core.model.Reading

/**
 * What a session's machine readings add up to (ADR 0035): the totals over all of them, and the same for the readings
 * taken in one set. Machine values are null when no machine sent them.
 */
data class ReadingsSummary(
    val distanceMeters: Double?,
    val averageSpeedKmh: Double?,
    val averageHeartRateBpm: Int?,
    val maxHeartRateBpm: Int?,
    val energyKcal: Int?,
    val elevationGainMeters: Double?,
    /** Estimated from the speed: see [StepEstimate]. */
    val estimatedSteps: Int?,
) {
    companion object {
        fun of(readings: List<Reading>): ReadingsSummary {
            val metrics = readings.map { it.metrics }
            val heartRates = metrics.mapNotNull { it.heartRateBpm }
            return ReadingsSummary(
                distanceMeters = metrics.counterDelta { it.distanceMeters },
                averageSpeedKmh = metrics.mapNotNull { it.speedKmh }.averageOrNull(),
                averageHeartRateBpm = heartRates.map { it.toDouble() }.averageOrNull()?.toInt(),
                maxHeartRateBpm = heartRates.maxOrNull(),
                energyKcal = metrics.counterDelta { it.energyKcal?.toDouble() }?.toInt(),
                elevationGainMeters = metrics.counterDelta { it.elevationGainMeters },
                estimatedSteps = StepEstimate.stepsOf(readings),
            )
        }

        /**
         * What the readings taken in [set] show. Its distance runs from the last reading before it to its own last
         * reading, so the sets add up to the total.
         */
        fun during(readings: List<Reading>, set: OccurrenceId): SetReadings {
            val inSet = readings.filter { it.occurrence == set }
            val first = readings.indexOfFirst { it.occurrence == set }
            if (first < 0) return SetReadings(null, null, null)
            val metrics = inSet.map { it.metrics }
            val base = readings.getOrNull(first - 1)?.metrics
            return SetReadings(
                distanceMeters = (listOfNotNull(base) + metrics).counterDelta { it.distanceMeters },
                averageSpeedKmh = metrics.mapNotNull { it.speedKmh }.averageOrNull(),
                averageHeartRateBpm = metrics.mapNotNull { it.heartRateBpm }.map { it.toDouble() }.averageOrNull()?.toInt(),
            )
        }

        /** How much a machine's running total grew across these readings. */
        private fun List<DeviceMetrics>.counterDelta(value: (DeviceMetrics) -> Double?): Double? {
            val values = mapNotNull(value)
            return if (values.size < 2) null else values.last() - values.first()
        }

        private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()
    }
}

/** What the machine reported while one set ran. */
data class SetReadings(val distanceMeters: Double?, val averageSpeedKmh: Double?, val averageHeartRateBpm: Int?)
