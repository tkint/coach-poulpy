package ch.coachpoulpy.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.TestScope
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

    private fun TestScope.model(central: FakeCentral): DevicesModel {
        val clock = object : Clock {
            override fun now() = start + (testScheduler.currentTime / 1000).seconds
        }
        return DevicesModel(central, MemoryStore(), backgroundScope, clock)
    }

    @Test
    fun oneCardPerNumberWithAnAutomaticRowWhenSeveralDevicesSendIt() = runTest {
        val central = FakeCentral()
        val devices = model(central)
        devices.startScan()
        runCurrent()
        devices.add("AA:BB")
        devices.add("POD")
        devices.add("BAND")
        runCurrent()
        central.treadmill.send(speedCentiKmh = 1000, meters = 100, bpm = 150)
        central.pod.pod(metersPerSecond256 = 2_800, cadence = 168)
        central.band.beat(142)
        runCurrent()

        val cards = devices.state.value.liveData.associateBy { it.quantity }
        val speed = cards.getValue(Quantity.SPEED)
        assertTrue(speed.hasDetails)
        assertEquals(listOf(RowKind.AUTOMATIC, RowKind.DEVICE, RowKind.DEVICE), speed.rows.map { it.kind })
        assertTrue(speed.rows.first().selected)
        assertEquals("Test pod", speed.rows.first().name) // a pod on the body wins over the treadmill
        assertEquals(listOf("Test pod", "Test treadmill"), speed.rows.drop(1).map { it.name }.sorted())

        // One source: no automatic row, nothing to compare, the only row is ticked.
        val cadence = cards.getValue(Quantity.CADENCE)
        assertFalse(cadence.hasDetails)
        assertEquals(listOf(RowKind.DEVICE), cadence.rows.map { it.kind })
        assertEquals(168.0, cadence.rows.single().value)
        assertTrue(cadence.rows.single().selected)

        // Heart rate: the band and the treadmill both send it. Picking a source ticks its row instead of automatic.
        val heart = cards.getValue(Quantity.HEART_RATE)
        assertEquals("Test band", heart.rows.first().name)
        devices.setSource(Quantity.HEART_RATE, "AA:BB")
        val picked = devices.state.value.liveData.first { it.quantity == Quantity.HEART_RATE }
        assertFalse(picked.rows.first().selected)
        assertTrue(picked.rows.first { it.key == "AA:BB" }.selected)
    }

    @Test
    fun aDevicePageChoosesAndReleasesItsSourceAndDataSourcesAgrees() = runTest {
        val central = FakeCentral()
        val devices = model(central)
        devices.startScan()
        runCurrent()
        devices.add("AA:BB")
        devices.add("POD")
        devices.add("BAND")
        runCurrent()
        central.treadmill.send(speedCentiKmh = 1000, meters = 100, bpm = 150)
        central.pod.pod(metersPerSecond256 = 2_800, cadence = 168)
        central.band.beat(142)
        runCurrent()

        fun measure(key: String, quantity: Quantity) =
            devices.state.value.known.first { it.key == key }.measures.first { it.quantity == quantity }

        // Heart rate comes from two devices: a choice exists, and nothing is picked yet.
        assertTrue(measure("BAND", Quantity.HEART_RATE).canChoose)
        assertFalse(measure("BAND", Quantity.HEART_RATE).isSource)
        // Only the pod sends cadence: it is used, with no switch.
        assertFalse(measure("POD", Quantity.CADENCE).canChoose)
        assertTrue(measure("POD", Quantity.CADENCE).isSource)

        devices.useDevice("AA:BB", Quantity.HEART_RATE, on = true)
        assertTrue(measure("AA:BB", Quantity.HEART_RATE).isSource)
        assertFalse(measure("BAND", Quantity.HEART_RATE).isSource)
        val picked = devices.state.value.liveData.first { it.quantity == Quantity.HEART_RATE }
        assertEquals("AA:BB", picked.rows.first { it.selected }.key)

        // Switching on the band moves the choice; switching off a device that is not the pick changes nothing.
        devices.useDevice("BAND", Quantity.HEART_RATE, on = true)
        devices.useDevice("AA:BB", Quantity.HEART_RATE, on = false)
        assertTrue(measure("BAND", Quantity.HEART_RATE).isSource)

        // Switching off the pick hands the number back to automatic.
        devices.useDevice("BAND", Quantity.HEART_RATE, on = false)
        assertFalse(measure("BAND", Quantity.HEART_RATE).isSource)
        assertTrue(devices.state.value.liveData.first { it.quantity == Quantity.HEART_RATE }.rows.first().selected)
    }

    @Test
    fun theStepsCardPrefersThePhonePedometerAndComparesItWithTheCadenceEstimate() = runTest {
        val central = FakeCentral()
        val devices = model(central)
        devices.startScan()
        runCurrent()
        devices.add("POD")
        runCurrent()
        devices.setHeight(175.0)
        for (i in 1..10) {
            advanceTimeBy(1.seconds)
            central.pod.pod(metersPerSecond256 = 700, cadence = 120)
            runCurrent()
        }
        // Only the estimate so far.
        assertEquals(listOf(RowKind.CADENCE_ESTIMATE), devices.state.value.liveData.first { it.quantity == Quantity.STEPS }.rows.map { it.kind })

        devices.reportPedometer(19)
        val steps = devices.state.value.liveData.first { it.quantity == Quantity.STEPS }
        assertEquals(listOf(RowKind.AUTOMATIC, RowKind.PHONE_PEDOMETER, RowKind.CADENCE_ESTIMATE), steps.rows.map { it.kind })
        assertEquals(RowKind.PHONE_PEDOMETER, steps.rows.first().via)
        assertEquals(Origin.CALCULATED, steps.rows.last().origin)

        val details = devices.details(Quantity.STEPS)!!
        assertEquals(setOf(DevicesModel.PEDOMETER, DevicesModel.ESTIMATE), details.series.map { it.key }.toSet())
        assertEquals(0.82, details.strideMeters)
        assertFalse(details.strideCalibrated)
        assertTrue(details.gap!!.difference >= 0.0)

        devices.setSource(Quantity.STEPS, DevicesModel.ESTIMATE)
        assertTrue(devices.state.value.liveData.first { it.quantity == Quantity.STEPS }.rows.last().selected)

        assertTrue(devices.calibrateStride(100, 75.0))
        assertEquals(0.75, devices.details(Quantity.STEPS)!!.strideMeters)
    }
}
