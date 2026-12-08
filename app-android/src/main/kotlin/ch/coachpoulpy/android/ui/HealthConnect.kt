package ch.coachpoulpy.android.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import ch.coachpoulpy.core.model.StepHour
import ch.coachpoulpy.shared.HealthDay
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import kotlinx.datetime.LocalDate

/**
 * Health Connect, for You's Today (#585): the day's steps, energy, distance and resting heart rate from every app and
 * device that writes there, read only. Connected means every permission below is granted.
 */
internal object HealthConnect {
    private const val PROVIDER = "com.google.android.apps.healthdata"

    val permissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
    )

    /** Built in from Android 14; before that the Health Connect app, which may need installing or updating. */
    fun status(context: Context): Int = HealthConnectClient.getSdkStatus(context, PROVIDER)

    fun available(context: Context): Boolean = status(context) == HealthConnectClient.SDK_AVAILABLE

    /** Whether the phone can have Health Connect at all, installed or not. */
    fun possible(context: Context): Boolean = status(context) != HealthConnectClient.SDK_UNAVAILABLE

    /** The store page that installs or updates Health Connect, for phones before Android 14. */
    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding"))
        .setPackage("com.android.vending")

    suspend fun connected(context: Context): Boolean =
        available(context) && HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions().containsAll(permissions)

    /** Steps by hour over the past week, by day over the past year, and today's totals. */
    suspend fun read(context: Context): HealthDay {
        val client = HealthConnectClient.getOrCreate(context)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val startOfToday = now.toLocalDate().atStartOfDay()
        val hours = client.aggregateGroupByDuration(
            AggregateGroupByDurationRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(startOfToday.minusDays(7).atZone(zone).toInstant(), Instant.now()),
                timeRangeSlicer = Duration.ofHours(1),
            ),
        ).mapNotNull { bucket ->
            val steps = bucket.result[StepsRecord.COUNT_TOTAL] ?: return@mapNotNull null
            val start = bucket.startTime.atZone(zone)
            StepHour(start.toLocalDate().toShared(), start.hour, steps)
        }
        val days = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(startOfToday.minusYears(1), now),
                timeRangeSlicer = Period.ofDays(1),
            ),
        ).associate { it.startTime.toLocalDate().toShared() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L) }
        val totals = client.aggregate(
            AggregateRequest(
                metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, DistanceRecord.DISTANCE_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(startOfToday, now),
            ),
        )
        // The latest resting heart rate of the last day: watches write it once, often for the night before.
        val resting = client.readRecords(
            ReadRecordsRequest(
                recordType = RestingHeartRateRecord::class,
                timeRangeFilter = TimeRangeFilter.between(now.minusDays(1), now),
                ascendingOrder = false,
                pageSize = 1,
            ),
        ).records.firstOrNull()?.beatsPerMinute?.toInt()
        return HealthDay(
            hours = hours,
            days = days,
            activeKcal = totals[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.toInt(),
            distanceMeters = totals[DistanceRecord.DISTANCE_TOTAL]?.inMeters,
            restingHeartRate = resting,
        )
    }

    private fun java.time.LocalDate.toShared() = LocalDate(year, monthValue, dayOfMonth)
}
