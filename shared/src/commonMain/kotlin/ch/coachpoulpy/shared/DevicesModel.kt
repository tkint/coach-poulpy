package ch.coachpoulpy.shared

import ch.coachpoulpy.core.model.DeviceMetrics
import ch.coachpoulpy.device.ftms.BleCentral
import ch.coachpoulpy.device.ftms.DeviceKind
import ch.coachpoulpy.device.ftms.FoundDevice
import ch.coachpoulpy.device.ftms.MachineMetric
import ch.coachpoulpy.device.ftms.SensorConnection
import ch.coachpoulpy.device.ftms.TreadmillConnection
import ch.coachpoulpy.device.ftms.TreadmillState
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ConnectionStatus { IDLE, CONNECTING, CONNECTED, RECONNECTING, FAILED }

/** Whether the belt moves, as [ch.coachpoulpy.device.ftms.BeltState] tells: STOPPED only for a Stop pressed on the console. */
enum class BeltStatus { UNKNOWN, MOVING, PAUSED, STOPPED, SAFETY_KEY, STILL }

/** What a device can measure, and what a data source is picked for. SPEED also covers pace and distance. */
enum class Quantity { SPEED, HEART_RATE, CADENCE, INCLINE, ENERGY, POWER, STEPS }

/** Small values kept between launches: SharedPreferences on Android, UserDefaults on iOS. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

/** A device the user added. [key] is a MAC address on Android, a UUID on iOS. */
data class KnownDeviceUi(
    val key: String,
    val name: String,
    /** Null: the device lists no service the app knows, so it is shown as unknown (and tried as a treadmill when connecting). */
    val kind: DeviceKind?,
    val status: ConnectionStatus,
    val batteryPercent: Int?,
    /** Connects on its own when the app opens and the device is nearby. */
    val autoConnect: Boolean,
    /** What it measures, as far as the app knows: its kind's usual numbers and any it has sent. */
    val provides: List<Quantity>,
    /** One entry per number in [provides]: whether this device is the one used for it, and whether another added device could be instead. */
    val measures: List<DeviceMeasureUi> = emptyList(),
    /** Why connecting failed, in English: shown as a detail under a localized title. */
    val error: String?,
    /** Connected, and expected to send these, but silent for a while: "not sharing". */
    val notSharing: List<Quantity> = emptyList(),
    /** How steadily it sends; null until the first reading. */
    val signal: SignalQuality? = null,
)

/**
 * One number of a device's page. [canChoose]: another added device sends [quantity] too, so the page offers a
 * "Use this device" switch. [isSource]: the user picked this device for it, or nothing else sends it, so it is used.
 * Automatic is not a pick: the switch stays off while the app chooses by itself, as Data sources shows "Automatic".
 */
data class DeviceMeasureUi(val quantity: Quantity, val isSource: Boolean, val canChoose: Boolean)

/** A device the scan found that is not added yet. [kind] null: it lists no known service, so it is tried as a treadmill. */
data class FoundDeviceUi(val key: String, val name: String, val kind: DeviceKind?, val rssi: Int)

data class DevicesUiState(
    val known: List<KnownDeviceUi> = emptyList(),
    val scanning: Boolean = false,
    val found: List<FoundDeviceUi> = emptyList(),
    val error: String? = null,
    val connectedCount: Int = 0,
    /**
     * Just launched, with added devices that connect on their own, before [DevicesModel.connectAutomatically]
     * ran: they are about to connect, so Live waits for them rather than flashing its empty state.
     */
    val startingUp: Boolean = false,
    /** Data sources: one card per number the app reads, with every added device, the phone or health app that can send it; no rows when none can yet. */
    val liveData: List<LiveDataCardUi> = emptyList(),
)

/** The merged reading of every connected device, with the name of the device each number came from. */
internal data class MergedReading(val metrics: DeviceMetrics, val sources: Map<Quantity, String>)

/**
 * Settings › Devices, and the source of the Live tab's numbers: the devices the user
 * added, several connected at once, and one merged reading where each number comes
 * from the device picked for it (automatic: what is on the runner's body wins).
 */
class DevicesModel(
    private val central: BleCentral,
    private val memory: KeyValueStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    private val clock: Clock = Clock.System,
) {
    private data class Known(val key: String, val name: String, val kind: DeviceKind?, val autoConnect: Boolean)

    /** A connected (or connecting) device and what it last sent. */
    private inner class Link(val known: Known) {
        var treadmill: TreadmillConnection? = null
        var sensor: SensorConnection? = null
        var status = ConnectionStatus.CONNECTING
        var battery: Int? = null
        var latest: DeviceMetrics? = null
        var belt = BeltStatus.UNKNOWN
        val seen = mutableSetOf<Quantity>()

        /** Metres from the speed, for a pod that sends no distance of its own. */
        var odometer = 0.0
        var lastAt: Instant? = null
        var connectedAt: Instant? = null
        val lastSeenAt = mutableMapOf<Quantity, Instant>()
        val signal = SignalMeter()
        var jobs = emptyList<Job>()
    }

    private var known: List<Known> = loadKnown()
    private val links = mutableMapOf<String, Link>()
    private val failures = mutableMapOf<String, String>()

    /** In the order first seen, so a row never moves under the user's finger while the scan runs. */
    private val found = linkedMapOf<String, FoundDevice>()

    /** Added devices to connect as soon as the scan sees them. */
    private val pending = mutableSetOf<String>()
    private var scanJob: Job? = null
    private var pendingTimeout: Job? = null

    /** True while the Add screen is open: the scan then runs until it is left. */
    private var userScan = false
    private var autoConnectedOnce = false

    /** See [DevicesUiState.startingUp]. Ends after [STARTUP_GRACE] too, for a phone whose Bluetooth is off. */
    private var startingUp = known.any { it.autoConnect }

    /** What each device reported, for the comparison charts and the biggest gap. */
    val history = SourceHistory()

    private var heightCm: Double? = null

    /** The length of a step, from the profile height until calibrated. */
    val stride = StrideLength(memory) { heightCm }
    private val cadenceSteps = CadenceSteps { stride.meters }
    private var pedometer: Pair<Int, Instant>? = null

    /** The profile height, which the stride length follows. The app passes it on whenever it changes. */
    fun setHeight(cm: Double?) {
        heightCm = cm
        publish()
    }

    /** The phone pedometer's count since the session started: the apps call it whenever it changes. */
    fun reportPedometer(steps: Int) {
        val now = clock.now()
        pedometer = steps to now
        history.record(PEDOMETER, Quantity.STEPS, now, steps.toDouble())
        publish()
    }

    private var healthSteps: Pair<Long, Instant>? = null

    /**
     * Today's steps from a connected health app (Health Connect, Apple Health), or null when none is: the steps card
     * lists it, so the steps always have a source to show even with no device or pedometer.
     */
    fun reportHealthSteps(steps: Long?) {
        healthSteps = steps?.let { it to clock.now() }
        publish()
    }

    /** Restarts the steps counts, for a new session. */
    fun resetSteps() {
        cadenceSteps.reset()
        pedometer = null
        history.clear()
        publish()
    }

    /** [steps] counted over [distanceMeters]: the stride length follows from them. Returns false for an implausible stride. */
    fun calibrateStride(steps: Int, distanceMeters: Double): Boolean = stride.calibrate(steps, distanceMeters).also { publish() }

    fun resetStride() {
        stride.resetCalibration()
        publish()
    }

    /** The details screen of a card, or null when no connected device sends [quantity]. */
    fun details(quantity: Quantity): LiveDataDetailsUi? {
        val card = liveCard(quantity).takeIf { it.rows.isNotEmpty() } ?: return null
        val now = clock.now()
        val sources = card.rows.filter { it.key != null }
        val chosenKey = card.rows.firstOrNull { it.selected }?.let { row -> row.key ?: sources.firstOrNull { it.kind == row.via && (it.kind != RowKind.DEVICE || it.name == row.name) }?.key }
        val window = LiveDataDetailsUi.WINDOW_SECONDS.seconds
        val series = sources.map { row ->
            val points = history.series(quantity)[row.key].orEmpty().filter { now - it.at <= window }
            SourceSeriesUi(row.key!!, row.name, row.key == chosenKey, points)
        }.filter { it.points.isNotEmpty() }
        val latest = sources.mapNotNull { row -> row.value?.let { row.key!! to it } }.sortedBy { it.second }
        val gap = if (latest.size < 2) null else {
            val high = latest.last()
            val low = latest.first()
            BiggestGap(high.first, low.first, high.second - low.second, if (high.second == 0.0) 0.0 else (high.second - low.second) / kotlin.math.abs(high.second) * 100)
        }
        return LiveDataDetailsUi(card, series, gap, stride.meters, stride.isCalibrated)
    }

    private val _state = MutableStateFlow(DevicesUiState())
    val state: StateFlow<DevicesUiState> = _state.asStateFlow()

    private val _merged = MutableSharedFlow<MergedReading>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    internal val merged: SharedFlow<MergedReading> = _merged.asSharedFlow()

    private val _belt = MutableStateFlow(BeltStatus.UNKNOWN)

    /** The connected treadmill's belt; UNKNOWN without one. */
    val belt: StateFlow<BeltStatus> = _belt.asStateFlow()

    /** What the connected devices measure together, for the Live tab's tiles. */
    private val _available = MutableStateFlow(emptySet<Quantity>())
    internal val available: StateFlow<Set<Quantity>> = _available.asStateFlow()

    val hasTreadmill: Boolean get() = links.values.any { it.known.kind == DeviceKind.TREADMILL && it.status == ConnectionStatus.CONNECTED }

    init {
        publish()
        if (startingUp) {
            scope.launch {
                delay(STARTUP_GRACE)
                startingUp = false
                publish()
            }
        }
    }

    /**
     * Connects every added device marked to connect on its own, once per launch, without
     * asking for anything: the apps call it when Bluetooth is already allowed and on.
     */
    fun connectAutomatically() {
        if (autoConnectedOnce) return
        autoConnectedOnce = true
        known.filter { it.autoConnect }.forEach { connect(it.key) }
        startingUp = false
        publish()
    }

    /** Scans for devices to add, until [stopScan]. Added devices are left out of [DevicesUiState.found]. */
    fun startScan() {
        userScan = true
        // A new scan may order the list afresh: known kinds first, then the strongest signal.
        val sorted = found.values.sortedWith(compareByDescending<FoundDevice> { it.kind != null }.thenByDescending { it.rssi })
        found.clear()
        sorted.forEach { found[it.id] = it }
        publish()
        scan()
    }

    fun stopScan() {
        userScan = false
        if (pending.isEmpty()) stopScanning()
    }

    /**
     * Phones cannot connect to a Bluetooth address without having seen it in a scan
     * since launch, so connecting to an added device goes through the scan on both platforms.
     */
    fun connect(key: String) {
        val device = known.firstOrNull { it.key == key } ?: return
        if (links.containsKey(key)) return
        failures.remove(key)
        val seen = found[key]
        if (seen != null) {
            open(device, seen)
            return
        }
        pending += key
        scan()
        // A device that is off would otherwise read as connecting forever.
        pendingTimeout?.cancel()
        pendingTimeout = scope.launch {
            delay(PENDING_TIMEOUT)
            pending.clear()
            if (!userScan) stopScanning()
            publish()
        }
        publish()
    }

    /** Adds a device the scan found and connects to it. */
    fun add(key: String) {
        val device = found[key] ?: return
        if (known.none { it.key == key }) {
            known = known + Known(key, device.name ?: key, device.kind, autoConnect = true)
            saveKnown()
        }
        connect(key)
    }

    fun disconnect(key: String) {
        pending -= key
        val link = links.remove(key) ?: run { publish(); return }
        link.jobs.forEach { it.cancel() }
        scope.launch {
            link.treadmill?.close()
            link.sensor?.close()
        }
        publish()
    }

    fun forget(key: String) {
        disconnect(key)
        failures.remove(key)
        known = known.filterNot { it.key == key }
        saveKnown()
        Quantity.entries.forEach { if (memory.getString(sourceKey(it)) == key) memory.putString(sourceKey(it), null) }
        publish()
    }

    fun setAutoConnect(key: String, on: Boolean) {
        known = known.map { if (it.key == key) it.copy(autoConnect = on) else it }
        saveKnown()
        publish()
    }

    /** Null goes back to automatic. */
    fun setSource(quantity: Quantity, key: String?) {
        memory.putString(sourceKey(quantity), key)
        publish()
    }

    /**
     * The switch of a device's page: on makes [key] the source of [quantity], off hands it back to automatic.
     * Off does nothing when another device is the pick, so a switch never clears someone else's choice.
     */
    fun useDevice(key: String, quantity: Quantity, on: Boolean) {
        val chosen = memory.getString(sourceKey(quantity))
        if (on) setSource(quantity, key) else if (chosen == key) setSource(quantity, null)
    }

    private fun scan() {
        if (scanJob != null) return
        _state.update { it.copy(scanning = true, error = null) }
        scanJob = scope.launch {
            val self = coroutineContext[Job]
            try {
                central.scan().collect { device ->
                    // Unnamed devices with none of the known services are phones, earbuds and the like.
                    if (device.name == null && device.kind == null) return@collect
                    found[device.id] = device
                    if (device.id in pending) {
                        pending -= device.id
                        known.firstOrNull { it.key == device.id }?.let { open(it, device) }
                        if (pending.isEmpty() && !userScan) stopScanning()
                    }
                    publish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: e.toString()) }
            } finally {
                if (scanJob === self) {
                    scanJob = null
                    _state.update { it.copy(scanning = false) }
                }
            }
        }
    }

    private fun stopScanning() {
        scanJob?.cancel()
        scanJob = null
        pendingTimeout?.cancel()
        _state.update { it.copy(scanning = false) }
    }

    private fun open(device: Known, seen: FoundDevice) {
        if (links.containsKey(device.key)) return
        val bleLink = try {
            central.open(seen)
        } catch (e: Exception) {
            failures[device.key] = e.message ?: e.toString()
            publish()
            return
        }
        val link = Link(device)
        links[device.key] = link
        link.seen += defaults(device.kind)
        // An unknown device is tried as a treadmill: some machines list FTMS only once connected.
        if (device.kind == null || device.kind == DeviceKind.TREADMILL) {
            val connection = TreadmillConnection(bleLink, scope)
            link.treadmill = connection
            link.jobs = listOf(
                scope.launch { connection.state.collect { onState(link, it) } },
                scope.launch {
                    connection.beltState.collect { belt ->
                        link.belt = BeltStatus.valueOf(belt.name)
                        _belt.value = treadmillBelt()
                    }
                },
                scope.launch { connection.readings.collect { onReading(link, it.toMetrics()) } },
            )
            connection.start()
        } else {
            val connection = SensorConnection(bleLink, checkNotNull(device.kind), scope)
            link.sensor = connection
            link.jobs = listOf(
                scope.launch { connection.state.collect { onState(link, it) } },
                scope.launch { connection.batteryPercent.collect { link.battery = it; publish() } },
                scope.launch { connection.readings.collect { onReading(link, it) } },
            )
            connection.start()
        }
        publish()
    }

    private fun onState(link: Link, state: TreadmillState) {
        if (links[link.known.key] !== link) return
        link.status = when (state) {
            TreadmillState.Connecting -> ConnectionStatus.CONNECTING
            is TreadmillState.Connected -> ConnectionStatus.CONNECTED.also {
                if (link.connectedAt == null) {
                    link.connectedAt = clock.now()
                    // Nothing wakes the model when a device stays silent, so look again once the grace is over.
                    scope.launch { delay(Sharing.GRACE + 1.seconds); publish() }
                }
                state.capabilities.metrics.forEach { metric -> capability(metric)?.let { link.seen += it } }
            }
            is TreadmillState.Reconnecting -> ConnectionStatus.RECONNECTING
            is TreadmillState.Failed -> ConnectionStatus.FAILED
            TreadmillState.Closed -> ConnectionStatus.IDLE
        }
        if (state is TreadmillState.Failed) {
            failures[link.known.key] = state.reason
            links.remove(link.known.key)
            link.jobs.forEach { it.cancel() }
        }
        _belt.value = treadmillBelt()
        publish()
    }

    private fun onReading(link: Link, metrics: DeviceMetrics) {
        if (links[link.known.key] !== link) return
        val now = clock.now()
        val speed = metrics.speedKmh
        val previous = link.latest?.speedKmh
        val lastAt = link.lastAt
        if (previous != null && lastAt != null) {
            val seconds = (now - lastAt).coerceIn(0.seconds, MAX_GAP).inWholeMilliseconds / 1000.0
            link.odometer += previous / 3.6 * seconds
        }
        link.lastAt = now
        link.latest = metrics
        link.signal.add(now)
        record(link, now, metrics)
        if (source(Quantity.CADENCE) === link) {
            cadenceSteps.add(now, metrics.cadenceSpm, source(Quantity.SPEED)?.latest?.speedKmh)
            history.record(ESTIMATE, Quantity.STEPS, now, cadenceSteps.steps.toDouble())
        }
        if (speed != null) link.seen += Quantity.SPEED
        if (metrics.heartRateBpm != null) link.seen += Quantity.HEART_RATE
        if (metrics.cadenceSpm != null) link.seen += Quantity.CADENCE
        if (metrics.inclinePercent != null) link.seen += Quantity.INCLINE
        if (metrics.energyKcal != null) link.seen += Quantity.ENERGY
        if (metrics.powerWatts != null) link.seen += Quantity.POWER
        // Every reading refreshes the device's signal quality, and ends a "not sharing" the moment it arrives.
        publish()

        // One merged reading per reading of the device that sets the pace of the recording.
        val primary = source(Quantity.SPEED) ?: source(Quantity.HEART_RATE) ?: link
        if (primary === link) _merged.tryEmit(merge())
    }

    private fun record(link: Link, now: Instant, metrics: DeviceMetrics) {
        val values = mapOf(
            Quantity.SPEED to metrics.speedKmh,
            Quantity.HEART_RATE to metrics.heartRateBpm?.toDouble(),
            Quantity.CADENCE to metrics.cadenceSpm?.toDouble(),
            Quantity.INCLINE to metrics.inclinePercent,
            Quantity.ENERGY to metrics.energyKcal?.toDouble(),
            Quantity.POWER to metrics.powerWatts?.toDouble(),
        )
        values.forEach { (quantity, value) ->
            if (value == null) return@forEach
            link.lastSeenAt[quantity] = now
            history.record(link.known.key, quantity, now, value)
        }
    }

    private fun notSharing(link: Link?): List<Quantity> {
        val connectedAt = link?.connectedAt ?: return emptyList()
        if (link.status != ConnectionStatus.CONNECTED) return emptyList()
        val now = clock.now()
        return defaults(link.known.kind).filter { Sharing.silent(connectedAt, link.lastSeenAt[it], now) }
    }

    private fun merge(): MergedReading {
        val names = mutableMapOf<Quantity, String>()
        fun <T> take(quantity: Quantity, value: (Link, DeviceMetrics) -> T?): T? {
            val link = source(quantity) ?: return null
            val latest = link.latest ?: return null
            return value(link, latest)?.also { names[quantity] = link.known.name }
        }
        val speedLink = source(Quantity.SPEED)
        val treadmill = speedLink?.takeIf { it.known.kind == DeviceKind.TREADMILL }?.latest
        return MergedReading(
            metrics = DeviceMetrics(
                speedKmh = take(Quantity.SPEED) { _, m -> m.speedKmh },
                distanceMeters = speedLink?.let { link -> link.latest?.distanceMeters ?: link.odometer.takeIf { link.lastAt != null } },
                heartRateBpm = take(Quantity.HEART_RATE) { _, m -> m.heartRateBpm },
                cadenceSpm = take(Quantity.CADENCE) { _, m -> m.cadenceSpm },
                inclinePercent = take(Quantity.INCLINE) { _, m -> m.inclinePercent },
                energyKcal = take(Quantity.ENERGY) { _, m -> m.energyKcal },
                powerWatts = take(Quantity.POWER) { _, m -> m.powerWatts },
                elevationGainMeters = treadmill?.elevationGainMeters,
                machineElapsed = treadmill?.machineElapsed,
            ),
            sources = names,
        )
    }

    /** The connected device picked for [quantity]: the user's choice, else the one on the body. */
    private fun source(quantity: Quantity): Link? {
        val candidates = links.values.filter { it.status == ConnectionStatus.CONNECTED && quantity in it.seen }
        val chosen = memory.getString(sourceKey(quantity))
        return candidates.firstOrNull { it.known.key == chosen }
            ?: candidates.minByOrNull { priority(quantity, it.known.kind) }
    }

    /** Lower wins; an unknown device comes last. */
    private fun priority(quantity: Quantity, kind: DeviceKind?) = when (quantity) {
        Quantity.SPEED, Quantity.CADENCE -> listOf(DeviceKind.FOOT_POD, DeviceKind.TREADMILL, DeviceKind.HEART_RATE)
        Quantity.HEART_RATE -> listOf(DeviceKind.HEART_RATE, DeviceKind.TREADMILL, DeviceKind.FOOT_POD)
        else -> listOf(DeviceKind.TREADMILL, DeviceKind.FOOT_POD, DeviceKind.HEART_RATE)
    }.indexOf(kind).let { if (it < 0) Int.MAX_VALUE else it }

    private fun treadmillBelt(): BeltStatus =
        links.values.firstOrNull { it.known.kind == DeviceKind.TREADMILL && it.status == ConnectionStatus.CONNECTED }?.belt
            ?: BeltStatus.UNKNOWN

    private fun provides(device: Known): Set<Quantity> = links[device.key]?.seen ?: defaults(device.kind)

    private fun publish() {
        val rows = known.map { device ->
            val link = links[device.key]
            val provides = Quantity.entries.filter { it in provides(device) }
            KnownDeviceUi(
                key = device.key,
                name = device.name,
                kind = device.kind,
                status = when {
                    link != null -> link.status
                    device.key in pending -> ConnectionStatus.CONNECTING
                    device.key in failures -> ConnectionStatus.FAILED
                    else -> ConnectionStatus.IDLE
                },
                batteryPercent = link?.battery,
                autoConnect = device.autoConnect,
                provides = provides,
                measures = provides.map { quantity ->
                    val canChoose = known.any { other -> other.key != device.key && quantity in provides(other) }
                    DeviceMeasureUi(quantity, isSource = !canChoose || memory.getString(sourceKey(quantity)) == device.key, canChoose = canChoose)
                },
                error = failures[device.key],
                notSharing = notSharing(link),
                signal = link?.signal?.quality(clock.now()),
            )
        }
        val knownKeys = known.map { it.key }.toSet()
        _available.value = links.values.filter { it.status == ConnectionStatus.CONNECTED }.flatMap { it.seen }.toSet()
        _state.update {
            it.copy(
                known = rows,
                found = found.values
                    .filter { device -> device.id !in knownKeys }
                    .map { d -> FoundDeviceUi(d.id, d.name ?: d.id, d.kind, d.rssi) },
                connectedCount = links.values.count { link -> link.status == ConnectionStatus.CONNECTED },
                startingUp = startingUp,
                liveData = Quantity.entries.map { q -> liveCard(q) },
            )
        }
    }

    /** The sources of [quantity] among the added devices (connected or not), the phone and a health app, with the one Live uses ticked. */
    private fun liveCard(quantity: Quantity): LiveDataCardUi {
        val now = clock.now()
        val rows = mutableListOf<SourceRowUi>()
        fun seconds(at: Instant?) = at?.let { (now - it).inWholeMilliseconds / 1000.0 }
        if (quantity == Quantity.STEPS) {
            pedometer?.let { (count, at) ->
                rows += SourceRowUi(RowKind.PHONE_PEDOMETER, PEDOMETER, "", Origin.MEASURED, count.toDouble(), seconds(at), false)
            }
            val cadenceLink = source(Quantity.CADENCE)
            if (cadenceLink != null) {
                rows += SourceRowUi(RowKind.CADENCE_ESTIMATE, ESTIMATE, "", Origin.CALCULATED, cadenceSteps.steps.toDouble(), seconds(cadenceLink.lastAt), false)
            }
            healthSteps?.let { (count, at) ->
                rows += SourceRowUi(RowKind.HEALTH_APP, HEALTH_APP, "", Origin.MEASURED, count.toDouble(), seconds(at), false)
            }
        } else {
            links.values.filter { it.status == ConnectionStatus.CONNECTED && quantity in it.seen }.forEach { link ->
                val m = link.latest
                val value = when (quantity) {
                    Quantity.SPEED -> m?.speedKmh
                    Quantity.HEART_RATE -> m?.heartRateBpm?.toDouble()
                    Quantity.CADENCE -> m?.cadenceSpm?.toDouble()
                    Quantity.INCLINE -> m?.inclinePercent
                    Quantity.ENERGY -> m?.energyKcal?.toDouble()
                    Quantity.POWER -> m?.powerWatts?.toDouble()
                    Quantity.STEPS -> null
                }
                rows += SourceRowUi(RowKind.DEVICE, link.known.key, link.known.name, Origin.MEASURED, value, seconds(link.lastSeenAt[quantity]), false)
            }
            // Added devices that aren't connected are sources too: they can be picked for when they are.
            known.filter { device -> rows.none { it.key == device.key } && quantity in provides(device) }.forEach { device ->
                rows += SourceRowUi(RowKind.DEVICE, device.key, device.name, Origin.MEASURED, null, null, false, connected = false)
            }
        }
        // No source yet: the card still shows, so the screen tells what the app can read.
        if (rows.isEmpty()) return LiveDataCardUi(quantity, emptyList(), hasDetails = false)
        val chosen = memory.getString(sourceKey(quantity))
        val automatic: SourceRowUi? = if (quantity == Quantity.STEPS) {
            val byKind = rows.associateBy { it.kind }
            val pick = StepsSources.pick(
                null,
                buildSet {
                    if (RowKind.PHONE_PEDOMETER in byKind) add(StepsSource.PHONE_PEDOMETER)
                    if (RowKind.CADENCE_ESTIMATE in byKind) add(StepsSource.CADENCE_ESTIMATE)
                },
            )
            when (pick) {
                StepsSource.PHONE_PEDOMETER -> byKind[RowKind.PHONE_PEDOMETER]
                StepsSource.CADENCE_ESTIMATE -> byKind[RowKind.CADENCE_ESTIMATE]
                null -> null
            }
        } else {
            source(quantity)?.known?.key?.let { key -> rows.firstOrNull { it.key == key } }
        }
        val picked = rows.firstOrNull { it.key == chosen }
        val withTick = rows.map { it.copy(selected = picked != null && it === picked) }
        if (rows.size < 2) return LiveDataCardUi(quantity, rows.map { it.copy(selected = true) }, hasDetails = false)
        val auto = SourceRowUi(
            RowKind.AUTOMATIC, null, automatic?.name.orEmpty(), automatic?.origin ?: Origin.MEASURED, automatic?.value, automatic?.ageSeconds,
            selected = picked == null, via = automatic?.kind,
        )
        return LiveDataCardUi(quantity, listOf(auto) + withTick, hasDetails = true)
    }

    private fun loadKnown(): List<Known> {
        // The treadmill remembered before Devices existed becomes the first added device.
        val oldKey = memory.getString(OLD_KEY)
        if (oldKey != null && memory.getString(KNOWN) == null) {
            memory.putString(KNOWN, encode(listOf(Known(oldKey, memory.getString(OLD_NAME) ?: oldKey, DeviceKind.TREADMILL, autoConnect = true))))
            memory.putString(OLD_KEY, null)
            memory.putString(OLD_NAME, null)
        }
        return memory.getString(KNOWN).orEmpty().lines().mapNotNull { line ->
            val parts = line.split('\t', limit = 4)
            if (parts.size < 4) return@mapNotNull null
            val kind = if (parts[0] == UNKNOWN) null else DeviceKind.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
            Known(key = parts[2], name = parts[3], kind = kind, autoConnect = parts[1] == "auto")
        }
    }

    private fun saveKnown() = memory.putString(KNOWN, encode(known))

    /** One line per device, tab-separated, the name last since it is the only free text. */
    private fun encode(devices: List<Known>) =
        devices.joinToString("\n") { "${it.kind?.name ?: UNKNOWN}\t${if (it.autoConnect) "auto" else "manual"}\t${it.key}\t${it.name.replace('\n', ' ')}" }

    /** Callback form of [state] for Swift. Returns a handle to stop watching. */
    fun watch(onChange: (DevicesUiState) -> Unit): Cancellable = state.watchIn(scope, onChange)

    fun close() {
        links.keys.toList().forEach(::disconnect)
        stopScanning()
    }

    companion object {
        /** Source keys of the steps card that are not devices. */
        const val PEDOMETER = "pedometer"
        const val ESTIMATE = "estimate"
        const val HEALTH_APP = "health"
        private const val KNOWN = "devices.known"
        private const val OLD_KEY = "treadmill.key"
        private const val OLD_NAME = "treadmill.name"
        private val PENDING_TIMEOUT = 30.seconds
        private val STARTUP_GRACE = 3.seconds
        private val MAX_GAP = 5.seconds

        private fun sourceKey(quantity: Quantity) = "devices.source.${quantity.name}"

        private const val UNKNOWN = "UNKNOWN"

        private fun defaults(kind: DeviceKind?) = when (kind) {
            null -> emptySet()
            DeviceKind.TREADMILL -> setOf(Quantity.SPEED)
            DeviceKind.FOOT_POD -> setOf(Quantity.SPEED, Quantity.CADENCE)
            DeviceKind.HEART_RATE -> setOf(Quantity.HEART_RATE)
        }

        private fun capability(metric: MachineMetric) = when (metric) {
            MachineMetric.INCLINATION -> Quantity.INCLINE
            MachineMetric.HEART_RATE -> Quantity.HEART_RATE
            MachineMetric.EXPENDED_ENERGY -> Quantity.ENERGY
            MachineMetric.POWER -> Quantity.POWER
            MachineMetric.CADENCE -> Quantity.CADENCE
            else -> null
        }
    }
}
