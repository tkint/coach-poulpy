package ch.coachpoulpy.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class LiveDataSourcesTest {
    private val start = Instant.fromEpochMilliseconds(1_700_000_000_000)

    @Test
    fun automaticStepsPreferTheMeasuredSourceOverTheEstimate() {
        val both = setOf(StepsSource.PHONE_PEDOMETER, StepsSource.CADENCE_ESTIMATE)
        assertEquals(StepsSource.PHONE_PEDOMETER, StepsSources.pick(null, both))
        assertEquals(StepsSource.CADENCE_ESTIMATE, StepsSources.pick(StepsSource.CADENCE_ESTIMATE, both))
        // A choice that is gone (no pod connected) falls back to automatic.
        assertEquals(StepsSource.PHONE_PEDOMETER, StepsSources.pick(StepsSource.CADENCE_ESTIMATE, setOf(StepsSource.PHONE_PEDOMETER)))
        assertEquals(StepsSource.CADENCE_ESTIMATE, StepsSources.pick(null, setOf(StepsSource.CADENCE_ESTIMATE)))
        assertNull(StepsSources.pick(null, emptySet()))
    }

    @Test
    fun strideComesFromTheHeightUntilCalibrated() {
        val memory = MemoryStore()
        var height: Double? = 175.0
        val stride = StrideLength(memory, { height })
        assertEquals(0.82, stride.meters)
        assertFalse(stride.isCalibrated)

        assertTrue(stride.calibrate(steps = 100, distanceMeters = 75.0))
        assertEquals(0.75, stride.meters)
        assertTrue(stride.isCalibrated)

        // Not a human stride: ignored.
        assertFalse(stride.calibrate(steps = 10, distanceMeters = 100.0))
        assertEquals(0.75, stride.meters)

        stride.resetCalibration()
        assertEquals(0.82, stride.meters)
        height = null
        assertNull(stride.meters)
    }

    @Test
    fun cadenceStepsAddUpAndFallBackToTheSpeedAndStride() {
        val steps = CadenceSteps { 0.8 }
        for (i in 0..60) steps.add(start + i.seconds, cadenceSpm = 120, speedKmh = null)
        assertEquals(120, steps.steps) // two a second for a minute

        // No cadence: 4.32 km/h is 1.2 m/s, so 1.5 steps a second at 0.8 m.
        steps.reset()
        for (i in 0..10) steps.add(start + i.seconds, cadenceSpm = null, speedKmh = 4.32)
        assertEquals(15, steps.steps)

        // A long silence is not walking.
        steps.reset()
        steps.add(start, 120, null)
        steps.add(start + 60.seconds, 120, null)
        assertEquals(6, steps.steps)
    }

    @Test
    fun historyKeepsEachSourceAndFindsTheBiggestGap() {
        val history = SourceHistory()
        assertNull(history.biggestGap(Quantity.STEPS))
        history.record("phone", Quantity.STEPS, start, 100.0)
        assertNull(history.biggestGap(Quantity.STEPS)) // one source has nothing to compare with
        history.record("air", Quantity.STEPS, start, 100.0)
        history.record("phone", Quantity.STEPS, start + 1.seconds, 4_802.0)
        history.record("air", Quantity.STEPS, start + 1.seconds, 4_812.0)
        history.record("estimate", Quantity.STEPS, start + 1.seconds, 4_790.0)

        assertEquals(listOf(100.0, 4_802.0), history.series(Quantity.STEPS)["phone"]!!.map { it.value })
        val gap = history.biggestGap(Quantity.STEPS)!!
        assertEquals("air", gap.higherKey)
        assertEquals("estimate", gap.lowerKey)
        assertEquals(22.0, gap.difference)
        assertEquals(0.46, gap.percent, 0.01)
        assertTrue(history.series(Quantity.HEART_RATE).isEmpty())
    }

    @Test
    fun signalQualityCountsTheUpdateRateAndTheGaps() {
        val meter = SignalMeter()
        assertNull(meter.quality(start))
        for (i in 0..5) meter.add(start + i.seconds)
        assertEquals(SignalQuality(1.0, 0), meter.quality(start + 5.seconds))

        meter.add(start + 9.seconds) // 4 s of silence
        assertEquals(1, meter.quality(start + 9.seconds)!!.gaps)

        // Two readings a second apart show 1.0 a second whatever came before.
        meter.add(start + 30.seconds)
        meter.add(start + 31.seconds)
        assertEquals(1.0, meter.quality(start + 31.seconds)!!.updatesPerSecond)
        assertEquals(2, meter.quality(start + 31.seconds)!!.gaps)
    }

    @Test
    fun aConnectedBandThatSendsNothingIsNotSharing() = runTest {
        val central = FakeCentral()
        val clock = object : Clock {
            override fun now() = start + testScheduler.currentTime.let { it.toLong().div(1000).seconds }
        }
        val devices = DevicesModel(central, MemoryStore(), backgroundScope, clock)
        devices.startScan()
        runCurrent()
        devices.add("BAND")
        runCurrent()
        val band = { devices.state.value.known.single() }
        assertEquals(ConnectionStatus.CONNECTED, band().status)
        assertEquals(emptyList(), band().notSharing)

        advanceTimeBy(15.seconds)
        runCurrent()
        assertEquals(listOf(Quantity.HEART_RATE), band().notSharing)

        central.band.beat(139)
        runCurrent()
        assertEquals(emptyList(), band().notSharing)
        assertEquals(0, band().signal!!.gaps)
        assertEquals(listOf(139.0), devices.history.series(Quantity.HEART_RATE)["BAND"]!!.map { it.value })
    }
}
