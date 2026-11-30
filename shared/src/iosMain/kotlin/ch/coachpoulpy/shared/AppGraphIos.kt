package ch.coachpoulpy.shared

import ch.coachpoulpy.data.local.DriverFactory
import ch.coachpoulpy.device.ftms.enableBluetoothStateRestoration
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.convert
import platform.posix.CLOCK_MONOTONIC
import platform.posix.clock_gettime_nsec_np

/** Entry point for Swift: `IosAppGraphFactory().create()`. */
class IosAppGraphFactory {
    fun create(): AppGraph {
        // Before anything opens Bluetooth: the central can only be configured before its first use.
        enableBluetoothStateRestoration()
        return AppGraph(DriverFactory(), sessionTime = MonotonicWithSleep)
    }
}

/** Time since boot, sleep included: a set or a rest timed with the screen off keeps its length (ADR 0035). */
private object MonotonicWithSleep : AbstractLongTimeSource(DurationUnit.NANOSECONDS) {
    // CLOCK_MONOTONIC goes on during sleep on Apple platforms; CLOCK_UPTIME_RAW would not.
    @OptIn(ExperimentalForeignApi::class)
    override fun read(): Long = clock_gettime_nsec_np(CLOCK_MONOTONIC.convert()).toLong()
}
