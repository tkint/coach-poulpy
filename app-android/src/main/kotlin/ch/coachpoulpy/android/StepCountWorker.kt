@file:OptIn(kotlin.time.ExperimentalTime::class)

package ch.coachpoulpy.android

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ch.coachpoulpy.android.ui.AppPreferences
import ch.coachpoulpy.android.ui.PhonePedometer
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

/**
 * Reads the phone's step counter every quarter of an hour, so You's Today has the day's steps by hour even while the
 * app is closed (#585). The counter counts in hardware, so a reading costs next to nothing.
 */
class StepCountWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!PhonePedometer.allowed(context)) return Result.success()
        val total = PhonePedometer.readOnce(context) ?: return Result.success()
        (context as CoachPoulpyApp).graph.stepCounter(AppPreferences(context)).record(total, Clock.System.now())
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "step-count",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<StepCountWorker>(15, TimeUnit.MINUTES).build(),
            )
        }
    }
}
