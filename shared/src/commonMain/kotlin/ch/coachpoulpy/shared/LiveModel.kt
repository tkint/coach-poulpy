package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.Catalog
import ch.coachpoulpy.core.engine.Phase
import ch.coachpoulpy.core.engine.Session
import ch.coachpoulpy.core.engine.SessionEvent
import ch.coachpoulpy.core.engine.SessionState
import ch.coachpoulpy.core.engine.Timeline
import ch.coachpoulpy.core.engine.TimelineCompiler
import ch.coachpoulpy.core.engine.covering
import ch.coachpoulpy.core.model.Equipment
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.SessionId
import ch.coachpoulpy.core.model.SessionSource
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.core.model.SetValues
import ch.coachpoulpy.core.model.Exercise
import ch.coachpoulpy.core.model.ExerciseSlug
import ch.coachpoulpy.core.model.GroupKind
import ch.coachpoulpy.core.model.Ids
import ch.coachpoulpy.core.model.Intensity
import ch.coachpoulpy.core.model.Part
import ch.coachpoulpy.core.model.PartId
import ch.coachpoulpy.core.model.PartKind
import ch.coachpoulpy.core.model.Prescription
import ch.coachpoulpy.core.model.SetPrescription
import ch.coachpoulpy.core.model.Step
import ch.coachpoulpy.core.model.StepId
import ch.coachpoulpy.core.model.Target
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.core.model.WorkoutRef
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.local.StoredSession
import ch.coachpoulpy.types.treadmill.StepCounter
import ch.coachpoulpy.types.treadmill.TreadmillModule
import ch.coachpoulpy.types.treadmill.TreadmillRecorder
import ch.coachpoulpy.types.treadmill.TreadmillSummary
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Numbers the Live tab can show; each platform names them in its own language. */
enum class LiveMetric {
    SPEED, PACE, DISTANCE, HEART_RATE, CADENCE, INCLINE, ENERGY, POWER,

    /** Estimated from the speed when no pod counts steps: shown with "≈". */
    STEPS_ESTIMATED;

    /** Shown as minutes and seconds; the tile's value is then a number of seconds. */
    val isTime: Boolean get() = this == PACE
}

/**
 * One number of the Live tab, already in the user's units. [value] null keeps the tile
 * in place with a dash, for example the pace while the belt is paused, so tiles never jump.
 * [source] is the name of the device it comes from.
 */
data class LiveTile(val metric: LiveMetric, val value: Double?, val decimals: Int, val unit: String, val source: String?)

/**
 * Something the recorder can follow: a walk or a run from the catalog, recorded as one open
 * phase, or a treadmill workout. [note] says what it is in a few words, and may be empty.
 */
data class LiveChoice(val key: String, val name: String, val note: String)

data class RecordingUi(
    /** What is being recorded: the walk or run, or the workout's name. */
    val title: String,
    val paused: Boolean,
    /** Time recorded, without the pauses. */
    val elapsedSeconds: Long,
    /** Time in the current step, without the pauses. */
    val stepElapsedSeconds: Long,
    /** The steps already done in this session, oldest first. */
    val steps: List<PhaseResultUi>,
    /** Paused after ending a step: how long the rest has lasted so far. */
    val restSeconds: Long?,
    /** 1-based, out of [phaseCount]. */
    val phaseNumber: Int,
    val phaseCount: Int,
    val isRest: Boolean,
    val phaseRemainingSeconds: Long?,
    val targetSpeedKmh: Double?,
    val targetDistanceMeters: Double?,
    val freeRun: Boolean,
    /**
     * The step as the workout player draws it, for a workout that mixes walks and runs with other exercises (#82):
     * the apps then show that player full screen, with [LiveUiState.tiles] on top. Null for a walk, a run and a
     * workout of walks and runs only, which keep the Live layout.
     */
    val player: PlayerState? = null,
    /** Whether the step under way is a walk or a run, which follows the belt and records treadmill readings. */
    val onTreadmill: Boolean = true,
    /** Why the step under way has not begun, in a mixed workout. */
    val wait: StepWait = StepWait.NOT_WAITING,
)

/** What a walk or run step of a mixed workout waits for before it begins. */
enum class StepWait {
    NOT_WAITING,

    /** Following the treadmill: the step begins when the belt moves. The user can start it without. */
    FOR_BELT,

    /** The belt already moves: the step begins when the user taps Start, as they may not be on the treadmill yet. */
    FOR_TAP,

    /** No treadmill to follow, or none connected yet: the step begins when the user taps Start, and is timed by the phone. */
    FOR_START,
}

data class PhaseResultUi(
    val phaseNumber: Int,
    val isRest: Boolean,
    val durationSeconds: Long,
    val distanceMeters: Double?,
    val averageSpeedKmh: Double?,
    val targetSpeedKmh: Double?,
    /** 0 to 100, or null without a target speed or readings. */
    val onTargetPercent: Int?,
    /** The pause between this step and the next, when the step was ended while paused. */
    val restAfterSeconds: Long? = null,
)

data class SummaryUi(
    val durationSeconds: Long,
    val distanceMeters: Double?,
    val averageSpeedKmh: Double?,
    val averageHeartRateBpm: Int?,
    val maxHeartRateBpm: Int?,
    val energyKcal: Int?,
    /** Estimated from the speed, shown with "≈". */
    val estimatedSteps: Int?,
    val phases: List<PhaseResultUi>,
)

/** Why Poulpy asks whether the session is over. */
enum class FinishReason {
    /** The belt has not moved for a long time, or the safety key was pulled. */
    BELT_STILL,

    /** The treadmill disconnected and has not come back. */
    TREADMILL_LOST,

    /** Stop was pressed on the console: the user may start another program, or be done. */
    BELT_STOPPED,

    /** The app was closed during the recording, and Live found it again when it reopened, paused at its last event. */
    APP_CLOSED,
}

/** "Finish the session?", asked when the treadmill went quiet or away for a long time. */
data class FinishPromptUi(
    val reason: FinishReason,
    /** How long ago the belt stopped, the treadmill went away or the app was closed. */
    val sinceMinutes: Int,
    /** With no answer, the session finishes on its own in this many minutes. */
    val autoFinishMinutes: Int,
    /**
     * Where the session would end, in seconds since it started: when the belt last moved, the treadmill was last seen,
     * or the last thing recorded before the app was closed.
     */
    val endsAtSeconds: Long,
)

/** Where the Live tab stands with the added devices. */
enum class LiveConnection {
    /** No device added, or none of the added ones is connecting: the empty state shows. */
    EMPTY,

    /**
     * At least one added device is connecting or reconnecting, or about to just after launch, and none is
     * connected yet: Live shows read-only.
     */
    CONNECTING,

    /** At least one device is connected. */
    CONNECTED,
}

data class LiveUiState(
    val connectedCount: Int = 0,
    val connection: LiveConnection = LiveConnection.EMPTY,
    /** The devices being connected while [connection] is CONNECTING, for "Connecting to …". */
    val connecting: List<String> = emptyList(),
    /**
     * SPEED and PACE first when a device measures speed: the apps show those two large.
     * While connecting, the tiles of what the connecting devices usually measure, all without a value.
     */
    val tiles: List<LiveTile> = emptyList(),
    val belt: BeltStatus = BeltStatus.UNKNOWN,
    /** Whether a treadmill is connected, for the "Follow the treadmill" switch. */
    val hasTreadmill: Boolean = false,
    /**
     * When on, Start waits for the belt to move, the recording pauses and resumes with the belt,
     * and Stop on the console finishes it. When off, the recording is driven from the phone only.
     */
    val followTreadmill: Boolean = true,
    /** What Start will record, while it waits for the belt to move. */
    val waitingFor: LiveChoice? = null,
    /** Set when the treadmill went quiet or away for a long time during the recording. */
    val finishPrompt: FinishPromptUi? = null,
    /** For the summary, which the apps format with [Units]. */
    val units: UnitSystem = UnitSystem.METRIC,
    /** What Start records, shown in the "What are you doing?" field; null until the choices load. */
    val choice: LiveChoice? = null,
    /** Up to three choices last started, most recent first, at the top of the sheet. */
    val recent: List<LiveChoice> = emptyList(),
    /** Every treadmill-ready walk not in [recent], easiest first. */
    val walking: List<LiveChoice> = emptyList(),
    /** Every treadmill-ready run not in [recent], easiest first. */
    val running: List<LiveChoice> = emptyList(),
    /** The saved workouts with a walk or a run not in [recent]: walks and runs only first, then the ones that mix in other exercises. */
    val workouts: List<LiveChoice> = emptyList(),
    /** The [LiveChoice.key] that Start records. */
    val selected: String = "",
    val recording: RecordingUi? = null,
    val summary: SummaryUi? = null,
)

/**
 * The Live tab: the merged numbers of every connected device, and the recorder, free
 * or following a treadmill workout. Each recorded event is written to the phone's
 * database as it happens, like any guided session.
 */
class LiveModel(
    private val devices: DevicesModel,
    private val settings: StateFlow<SettingsUiState>,
    private val store: LocalStore,
    private val compiler: TimelineCompiler,
    private val memory: KeyValueStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    private val clock: Clock = Clock.System,
    private val catalog: () -> Catalog = { Catalog(emptyList()) },
    languageCode: String = "en",
    /** Times the session's log (ADR 0035): the phone's monotonic clock, see [AppGraph]. */
    private val time: TimeSource = TimeSource.Monotonic,
) {
    private val labels = Labels(languageCode)
    private val language = languageCode

    /** The keys last started, most recent first. */
    private var recents = memory.getString(RECENT)?.split(',')?.filter { it.isNotBlank() }.orEmpty()

    private val _state = MutableStateFlow(
        LiveUiState(
            // The old "pause and resume with the belt" switch seeds this one once.
            followTreadmill = (memory.getString(FOLLOW) ?: memory.getString(SYNC_PAUSE)) != "false",
            units = settings.value.units,
        ),
    )
    val state: StateFlow<LiveUiState> = _state.asStateFlow()

    private var savedWorkouts = emptyList<Workout>()
    private var latest: MergedReading? = null

    /** What the devices last being connected usually measure, for placeholder tiles before any is connected, and when none was found. */
    private var expected = emptySet<Quantity>()

    /** Steps since the recording started, or since connecting when not recording. */
    private val steps = StepCounter()

    /** True while the recording is paused because the belt stopped, so restarting the belt resumes it. */
    private var pausedByBelt = false
    private var recording: Recording? = null

    /** The key Start was tapped with, while the recording waits for the belt to move. */
    private var waiting: String? = null

    private class Recording(
        val sessionId: String,
        val title: String,
        val timeline: Timeline,
        val session: Session,
        val freeRun: Boolean,
        /** Writes the session's plan and log; null for a recording from before ADR 0035 (#572 migrates it). */
        val log: SessionLogRecorder?,
        /** How the workout player draws a step, for a workout that mixes walks and runs with other exercises; null otherwise. */
        val face: PlayerFace? = null,
        /** Whether the phase at an index follows the belt: a walk or a run, or a rest between them. */
        val follows: (Int) -> Boolean = { true },
    ) {
        val recorder = TreadmillRecorder(session)
        var ticker: Job? = null

        /** A walk or run step is paused before it begins, waiting for the belt or for Start. */
        var waiting = false

        /** The session is being ended: the steps left are skipped without waiting for any belt. */
        var ending = false

        /** Whether the step under way follows the belt: strength steps of a mixed workout do not. */
        fun followsNow(now: Instant): Boolean = follows(session.state(now).phaseIndex)

        /** Whether a treadmill took part, so its going quiet or away can end the session. */
        var hadTreadmill = false

        /** Since when the belt has not moved. */
        var stillSince: Instant? = null

        /** Since when the treadmill is disconnected. */
        var lostSince: Instant? = null

        /** "Keep going" was answered to Stop on the console; asked again only once the belt has moved. */
        var stopAnswered = false

        /** Stop was pressed on the console, or the treadmill switched off, since the last resume: restarting the belt starts a new step. */
        var stoppedOnConsole = false
        var prompt: Prompt? = null

        /** The finished steps, kept until another one ends or a rest closes. */
        var steps: List<PhaseResultUi> = emptyList()
        var stepsKey: Pair<Int, Int>? = null

        /** Paused right after ending a step, so the next one has not begun. */
        fun stepJustEnded(): Boolean =
            session.events.lastOrNull { it !is SessionEvent.Sample } is SessionEvent.PhaseCompleted
    }

    /** A finish question asked [at], which would end the session at [since]. */
    private class Prompt(val reason: FinishReason, val since: Instant, val at: Instant)

    init {
        scope.launch {
            store.workouts().collect { workouts ->
                // Workouts of walks and runs only come first; the ones that mix in other exercises follow.
                savedWorkouts = workouts.filter { it.hasWalkOrRun(catalog()) }.sortedBy { !it.isWalksAndRuns(catalog()) }
                publishChoices()
            }
        }
        publishChoices()
        scope.launch { devices.merged.collect(::onReading) }
        scope.launch {
            devices.belt.collect { belt ->
                _state.update { it.copy(belt = belt) }
                onBelt(belt)
            }
        }
        // Read once now, not only when the collector first runs: the first frame would show the empty state.
        onDevices(devices.state.value)
        scope.launch { devices.state.collect(::onDevices) }
        scope.launch { devices.available.collect { _state.update { it.copy(tiles = tiles()) } } }
        scope.launch { settings.collect { s -> _state.update { it.copy(units = s.units, tiles = tiles()) } } }
        store.unfinishedSession()?.takeIf { it.record.source.isLive }?.let(::recover)
    }

    /**
     * Brings back a recording the app was closed in, for example killed by the system in the background: paused at
     * its last event, with the finish question. A recording that cannot be rebuilt is closed at its last event.
     */
    private fun recover(open: StoredSession) {
        val record = open.record
        val id = record.id.value
        val events = store.events(id)
        val freeRun = record.source == SessionSource.DEVICE_ONLY
        val workout = record.workout?.let { store.workout(it.workoutId, it.version) }
        val timeline = when {
            // begin() puts the key it records first in the recent ones before writing anything.
            freeRun -> TreadmillModule.freeRecording(lastStartedExercise() ?: TreadmillModule.treadmillRun)
            workout != null -> compiler.compile(workout)
            else -> null
        }
        val last = events.lastOrNull()
        if (timeline == null || last == null || Session(timeline, events).state(last.at).status == SessionState.Status.FINISHED) {
            store.closeLeftOpen(record, timeline ?: store.timelineOf(record, compiler))
            return
        }
        val log = SessionLogRecorder.reopen(store, id, timeline, events, catalog(), clock, time)
        val recovered = newRecording(id, open.title ?: workout?.name.orEmpty(), timeline, Session(timeline, events), freeRun, workout, log)
        recording = recovered
        // Paused at the last second it was known to be alive, which the finish question ends it at.
        val stoppedAt = store.pauseReopened(id, recovered.session, log) ?: last.at
        recovered.prompt = Prompt(FinishReason.APP_CLOSED, since = stoppedAt, at = clock.now())
        startTicker(recovered)
        refreshRecording(recovered)
    }

    private fun lastStartedExercise(): ExerciseSlug? =
        recents.firstOrNull()?.takeIf { it.startsWith(EXERCISE) }?.let { ExerciseSlug(it.removePrefix(EXERCISE)) }

    /** Follows the added devices: how many are connected, and whether Live waits for some. */
    private fun onDevices(d: DevicesUiState) {
        if (d.connectedCount == 0) latest = null
        val connecting = d.known.filter {
            it.status == ConnectionStatus.CONNECTING || it.status == ConnectionStatus.RECONNECTING ||
                (d.startingUp && it.autoConnect && it.status == ConnectionStatus.IDLE)
        }
        val connection = when {
            d.connectedCount > 0 -> LiveConnection.CONNECTED
            connecting.isNotEmpty() -> LiveConnection.CONNECTING
            else -> LiveConnection.EMPTY
        }
        // Kept once the search ends empty-handed, so the numbers card stays where it was.
        if (connecting.isNotEmpty()) expected = connecting.flatMap { it.provides }.toSet()
        _state.update {
            it.copy(
                connectedCount = d.connectedCount,
                connection = connection,
                connecting = if (connection == LiveConnection.CONNECTING) connecting.map { device -> device.name } else emptyList(),
                hasTreadmill = devices.hasTreadmill,
                tiles = tiles(),
            )
        }
        recording?.let(::followConnection)
    }

    /**
     * Notes when the treadmill of the recording goes away and comes back. Following the treadmill, a treadmill
     * switched off pauses the recording like a halted belt, and it resumes once the belt moves again.
     */
    private fun followConnection(current: Recording) {
        if (devices.hasTreadmill) {
            current.hadTreadmill = true
            if (current.lostSince != null) {
                current.lostSince = null
                if (current.prompt?.reason == FinishReason.TREADMILL_LOST) current.prompt = null
            }
        } else if (current.hadTreadmill && current.lostSince == null) {
            current.lostSince = clock.now()
            // Switched off, then on again: another run, like after a Stop.
            current.stoppedOnConsole = true
            val running = current.session.state(clock.now()).status == SessionState.Status.RUNNING
            // A treadmill switched off during a strength step changes nothing.
            if (_state.value.followTreadmill && running && current.followsNow(clock.now())) {
                pausedByBelt = true
                persist(current, current.session.pause(clock.now()))
            }
        }
        refreshRecording(current)
    }

    private fun onReading(reading: MergedReading) {
        latest = reading
        reading.metrics.speedKmh?.let { steps.add(clock.now(), it) }
        _state.update { it.copy(tiles = tiles()) }
        val current = recording ?: return
        // Off the belt, in a strength step of a mixed workout, no treadmill samples are recorded.
        if (current.followsNow(clock.now())) persist(current, current.recorder.onReading(clock.now(), reading.metrics))
        refreshRecording(current)
    }

    /**
     * The tiles follow what the connected devices measure, not what the last reading
     * held: a number that goes missing for a moment keeps its tile, with a dash.
     */
    private fun tiles(): List<LiveTile> {
        val available = devices.available.value.ifEmpty { expected }
        val units = settings.value.units
        val m = latest?.metrics
        val from = latest?.sources.orEmpty()
        val speedFrom = from[Quantity.SPEED]
        val tiles = mutableListOf<LiveTile>()
        if (Quantity.SPEED in available) {
            val speed = m?.speedKmh?.let { Units.speed(it, units) }
            tiles += LiveTile(LiveMetric.SPEED, speed?.value, 1, Units.speed(0.0, units).unit, speedFrom)
            tiles += LiveTile(LiveMetric.PACE, m?.speedKmh?.let { Units.paceSeconds(it, units) }, 0, Units.paceUnit(units), speedFrom)
            val distance = m?.distanceMeters?.let { Units.distance(it, units) }
            tiles += LiveTile(LiveMetric.DISTANCE, distance?.value, 2, Units.distance(0.0, units).unit, speedFrom)
        }
        if (Quantity.HEART_RATE in available) {
            tiles += LiveTile(LiveMetric.HEART_RATE, m?.heartRateBpm?.toDouble(), 0, "bpm", from[Quantity.HEART_RATE])
        }
        if (Quantity.CADENCE in available) {
            tiles += LiveTile(LiveMetric.CADENCE, m?.cadenceSpm?.toDouble(), 0, "spm", from[Quantity.CADENCE])
        }
        if (Quantity.INCLINE in available) {
            tiles += LiveTile(LiveMetric.INCLINE, m?.inclinePercent, 1, "%", from[Quantity.INCLINE])
        }
        if (Quantity.ENERGY in available) {
            tiles += LiveTile(LiveMetric.ENERGY, m?.energyKcal?.toDouble(), 0, "kcal", from[Quantity.ENERGY])
        }
        if (Quantity.POWER in available) {
            tiles += LiveTile(LiveMetric.POWER, m?.powerWatts?.toDouble(), 0, "W", from[Quantity.POWER])
        }
        if (Quantity.SPEED in available && Quantity.CADENCE !in available) {
            tiles += LiveTile(LiveMetric.STEPS_ESTIMATED, steps.steps.toDouble().takeIf { m?.speedKmh != null }, 0, "", speedFrom)
        }
        // A strength step of a mixed workout shows what is streamed to the phone, like the heart rate, not the treadmill's numbers.
        val off = recording?.let { it.face != null && !it.followsNow(clock.now()) } == true
        return if (off) tiles.filter { it.metric == LiveMetric.HEART_RATE } else tiles
    }

    /** The recording of [workout], drawn with the workout player when it mixes walks and runs with other exercises. */
    private fun newRecording(sessionId: String, title: String, timeline: Timeline, session: Session, freeRun: Boolean, workout: Workout?, log: SessionLogRecorder?): Recording {
        if (workout == null || freeRun || workout.isWalksAndRuns(catalog())) return Recording(sessionId, title, timeline, session, freeRun, log)
        return Recording(
            sessionId, title, timeline, session, freeRun, log,
            face = PlayerFace(workout, catalog(), language) { settings.value.units },
            follows = { index -> followsTreadmill(timeline, index) },
        )
    }

    /**
     * Whether the phase at [index] follows the belt: a walk or a run does, and a rest between them, or next to the
     * start or end, does too. A step that is not a walk or a run, and the rest next to it, does not (#82).
     */
    private fun followsTreadmill(timeline: Timeline, index: Int): Boolean {
        val catalog = catalog()
        fun onBelt(phase: Phase?) = phase !is Phase.Work || phase.exercise.isWalkOrRun(catalog)
        return when (val phase = timeline.phaseAt(index)) {
            null -> true
            is Phase.Work -> onBelt(phase)
            is Phase.Rest ->
                onBelt(timeline.phases.take(index).lastOrNull { it is Phase.Work }) &&
                    onBelt(timeline.phases.drop(index + 1).firstOrNull { it is Phase.Work })
        }
    }

    /** Every walk and run that can be done on a treadmill, as Walking then Running. */
    private fun exerciseGroups(): Pair<List<Exercise>, List<Exercise>> {
        val catalog = catalog()
        val ready = catalog.offered.filter { Equipment.TREADMILL in it.optionalEquipment }
        val walking = catalog.variationsOf(WALK).filter { it in ready }
        val running = catalog.variationsOf(RUN).filter { it in ready }
        // A treadmill exercise outside both chains still shows, after the runs.
        return walking to running + (ready - walking.toSet() - running.toSet())
    }

    private fun publishChoices() {
        val (walking, running) = exerciseGroups()
        fun exercise(e: Exercise) =
            LiveChoice(EXERCISE + e.slug.value, labels.text(e.name), e.variationNote?.let(labels::text).orEmpty())
        val walks = walking.map(::exercise)
        val runs = running.map(::exercise)
        val workouts = savedWorkouts.map { LiveChoice(it.id.value, it.name, "") }
        val all = (walks + runs + workouts).associateBy { it.key }
        val selected = _state.value.selected.takeIf { it in all }
            ?: recents.firstOrNull { it in all }
            ?: DEFAULT_CHOICE.takeIf { it in all }
            ?: all.keys.first()
        val recent = recents.mapNotNull(all::get).take(RECENT_COUNT)
        // A recent choice shows once, in Recent, not again in its group.
        fun others(choices: List<LiveChoice>) = choices.filterNot { it in recent }
        _state.update {
            it.copy(
                choice = all[selected],
                recent = recent,
                walking = others(walks),
                running = others(runs),
                workouts = others(workouts),
                selected = selected,
            )
        }
    }

    /** Picks what Start records, from the chips or the "More" sheet. */
    fun select(key: String) {
        _state.update { it.copy(selected = key) }
        publishChoices()
    }

    /**
     * Starts recording [key], an exercise or a workout from [LiveUiState]. Works without a device too, as a timer,
     * but not while the added devices are still connecting: Live is read-only until one is there.
     */
    fun startRecording(key: String) {
        if (recording != null || waiting != null || _state.value.connection == LiveConnection.CONNECTING) return
        val choice = with(_state.value) { recent + walking + running + workouts }.firstOrNull { it.key == key } ?: return
        if (_state.value.followTreadmill && devices.hasTreadmill && _state.value.belt != BeltStatus.MOVING && startsOnBelt(key)) {
            waiting = key
            _state.update { it.copy(waitingFor = choice, summary = null) }
            return
        }
        begin(key)
    }

    /** Whether the first step of [key] is a walk or a run: a mixed workout that opens with strength does not wait for the belt. */
    private fun startsOnBelt(key: String): Boolean {
        val workout = savedWorkouts.firstOrNull { it.id.value == key } ?: return true
        return followsTreadmill(compiler.compile(workout), 0)
    }

    /** While waiting for the belt: records right away, belt or not. */
    fun startNow() {
        val key = waiting ?: return
        cancelWaiting()
        begin(key)
    }

    /** While waiting for the belt: back to the choices, with nothing saved. */
    fun cancelWaiting() {
        waiting = null
        _state.update { it.copy(waitingFor = null) }
    }

    private fun begin(key: String) {
        val exercise = key.takeIf { it.startsWith(EXERCISE) }?.let { catalog()[ExerciseSlug(it.removePrefix(EXERCISE))] }
        val workout = if (exercise != null) null else savedWorkouts.firstOrNull { it.id.value == key } ?: return
        val freeRun = exercise != null
        val timeline = if (exercise != null) TreadmillModule.freeRecording(exercise.slug) else compiler.compile(workout!!)
        val now = clock.now()
        val sessionId = Ids.newUuidV7(now.toEpochMilliseconds())
        val title = exercise?.let { labels.text(it.name) } ?: workout!!.name
        store.startSession(
            SessionRecord(
                id = SessionId(sessionId),
                source = if (freeRun) SessionSource.DEVICE_ONLY else SessionSource.LIVE_WORKOUT,
                startedAt = now,
                workout = if (workout != null && workout in savedWorkouts) WorkoutRef(workout.id, workout.version) else null,
            ),
            title = title,
            format = workout?.format,
        )
        recents = (listOf(key) + (recents - key)).take(RECENT_KEPT)
        memory.putString(RECENT, recents.joinToString(","))
        publishChoices()
        // A free recording starts with an empty plan; each step it reaches is added with its exercise.
        val plan = if (workout != null) catalog().planOf(workout) else SessionPlan()
        val log = SessionLogRecorder.start(store, sessionId, plan, timeline, catalog(), clock, time)
        val started = newRecording(sessionId, title, timeline, Session(timeline), freeRun, workout, log)
        started.hadTreadmill = devices.hasTreadmill
        if (started.hadTreadmill && _state.value.belt != BeltStatus.MOVING && started.follows(0)) started.stillSince = now
        recording = started
        persist(started, started.session.start(now))
        startTicker(started)
        steps.reset()
        _state.update { it.copy(summary = null) }
        refreshRecording(started)
    }

    /** Timed phases end on the clock even when no reading arrives. */
    private fun startTicker(current: Recording) {
        current.ticker = scope.launch {
            while (isActive) {
                delay(500.milliseconds)
                persist(current, current.session.tick(clock.now()))
                current.log?.keepAlive()
                checkInactivity(current)
                refreshRecording(current)
            }
        }
    }

    fun pauseRecording() = act { it.pause(clock.now()) }

    fun resumeRecording() {
        pausedByBelt = false
        recording?.stoppedOnConsole = false
        recording?.waiting = false
        act { it.resume(clock.now()) }
    }

    /**
     * Begins the walk or run step of a mixed workout that is waiting, belt or no belt. Without a treadmill it is
     * timed by the phone, and a treadmill that is not there stops being a reason to ask whether the session is over.
     */
    fun startStep() {
        val current = recording ?: return
        if (!current.waiting) return
        current.stillSince = null
        if (!devices.hasTreadmill) {
            current.hadTreadmill = false
            current.lostSince = null
        }
        resumeRecording()
    }

    /** Drops the recording under way with everything it recorded, as if it never happened. */
    fun discardCurrent() {
        recording?.let { discardRecording(it.sessionId) }
    }

    /** Marks the step under way done, in a workout: the player's Done. */
    fun completeStep() = act { it.completeCurrent(clock.now()) }

    /** Adds [seconds] to the running rest of a workout, or removes them when negative. */
    fun adjustRest(seconds: Int) = act { it.adjustRest(clock.now(), seconds) }

    /**
     * While paused, in a free recording: closes the current step, and the next one starts on resume. The pause
     * between them is the rest. In a workout, moves on to the next phase like [skipPhase].
     */
    fun endStep() {
        val current = recording ?: return
        if (!current.freeRun) return skipPhase()
        if (current.stepJustEnded()) return
        act { it.completeCurrent(clock.now()) }
    }

    fun setFollowTreadmill(on: Boolean) {
        memory.putString(FOLLOW, on.toString())
        _state.update { it.copy(followTreadmill = on) }
        if (on) followBelt(_state.value.belt)
    }

    private fun onBelt(belt: BeltStatus) {
        if (belt == BeltStatus.MOVING && waiting != null && _state.value.followTreadmill) {
            startNow()
            return
        }
        val current = recording ?: return
        // The belt is nothing to a strength step of a mixed workout.
        current.stillSince = when {
            belt == BeltStatus.MOVING || belt == BeltStatus.UNKNOWN || !current.followsNow(clock.now()) -> null
            else -> current.stillSince ?: clock.now()
        }
        if (belt != BeltStatus.STOPPED) current.stopAnswered = false
        if (belt == BeltStatus.STOPPED) current.stoppedOnConsole = true
        if (belt == BeltStatus.MOVING && current.prompt?.reason in BELT_REASONS) current.prompt = null
        followBelt(belt)
        recording?.let {
            checkInactivity(it)
            refreshRecording(it)
        }
    }

    /**
     * With [LiveUiState.followTreadmill] on, the recording pauses and resumes with the belt. Stop on the console
     * pauses too, and asks whether the session is over. A pause the user made on the phone stays theirs.
     */
    private fun followBelt(belt: BeltStatus) {
        val current = recording ?: return
        if (!_state.value.followTreadmill || !devices.hasTreadmill) return
        val status = current.session.state(clock.now()).status
        when {
            belt in HALTED && status == SessionState.Status.RUNNING -> {
                if (!current.followsNow(clock.now())) return
                pausedByBelt = true
                act { it.pause(clock.now()) }
            }
            belt == BeltStatus.MOVING && status == SessionState.Status.PAUSED && (pausedByBelt || current.waiting) -> {
                // After a Stop, the belt restarting is another run: a new step, the stop its rest.
                if (current.stoppedOnConsole && current.freeRun) endStep()
                resumeRecording()
            }
        }
    }

    /**
     * Asks whether the session is over once the belt has been still for [STILL_AFTER] (at once for the safety key,
     * and for Stop on the console while following the treadmill) or the treadmill gone for [LOST_AFTER], and
     * finishes it when nobody answers within [AUTO_FINISH_AFTER].
     */
    private fun checkInactivity(current: Recording) {
        if (recording !== current) return
        val now = clock.now()
        val prompt = current.prompt
        if (prompt != null) {
            if (now - prompt.at >= AUTO_FINISH_AFTER) finishAt(current, prompt.since)
            return
        }
        // A lost treadmill or a still belt during a strength step, or before a walk or run begins, is no reason to ask.
        if (!current.hadTreadmill || !current.followsNow(now)) return
        val lost = current.lostSince.takeIf { !current.waiting }
        val still = current.stillSince
        current.prompt = when {
            lost != null && now - lost >= LOST_AFTER -> Prompt(FinishReason.TREADMILL_LOST, lost, now)
            still != null && _state.value.belt == BeltStatus.STOPPED && _state.value.followTreadmill && !current.stopAnswered -> Prompt(FinishReason.BELT_STOPPED, still, now)
            still != null && (_state.value.belt == BeltStatus.SAFETY_KEY || now - still >= STILL_AFTER) -> Prompt(FinishReason.BELT_STILL, still, now)
            else -> null
        }
    }

    /** "Keep going" on the finish question: it comes back only after another full wait. */
    fun keepGoing() {
        val current = recording ?: return
        val now = clock.now()
        if (current.prompt?.reason == FinishReason.BELT_STOPPED) current.stopAnswered = true
        current.prompt = null
        if (current.stillSince != null) current.stillSince = now
        if (current.lostSince != null) current.lostSince = now
        refreshRecording(current)
    }

    /** Finishes at [since] rather than now, so the time nobody was there does not count. */
    private fun finishAt(current: Recording, since: Instant) {
        val lastControl = current.session.events.lastOrNull { it !is SessionEvent.Sample }?.at ?: since
        stopRecording(maxOf(since, lastControl))
    }

    fun skipPhase() = act { it.skipCurrent(clock.now()) }

    /** Closes the summary of the last recording. */
    fun clearSummary() = _state.update { it.copy(summary = null) }

    private fun act(action: (Session) -> List<SessionEvent>) {
        val current = recording ?: return
        persist(current, action(current.session))
        refreshRecording(current)
    }

    /**
     * Ends the recording; phases not reached are logged as skipped. A recording found again after the app was closed
     * ends where it was left, as its finish question says.
     */
    fun stopRecording() = stopRecording(recording?.prompt?.takeIf { it.reason == FinishReason.APP_CLOSED }?.since ?: clock.now())

    /** Drops the recording [sessionId] with everything it recorded, as if it never happened. False when it is not this one. */
    fun discardRecording(sessionId: String): Boolean {
        val current = recording?.takeIf { it.sessionId == sessionId } ?: return false
        recording = null
        current.ticker?.cancel()
        store.deleteSession(sessionId)
        _state.update { it.copy(recording = null, finishPrompt = null) }
        return true
    }

    private fun stopRecording(now: Instant) {
        val current = recording ?: return
        if (current.freeRun) {
            // A step ended during the pause has nothing after it: the session ends with it.
            if (!current.stepJustEnded()) persist(current, current.session.completeCurrent(now))
            persist(current, current.session.finish(now))
            refreshRecording(current)
            return
        }
        current.ending = true
        current.waiting = false
        if (current.session.state(now).status == SessionState.Status.PAUSED) persist(current, current.session.resume(now))
        while (current.session.state(now).status != SessionState.Status.FINISHED) {
            persist(current, if (current.freeRun) current.session.completeCurrent(now) else current.session.skipCurrent(now))
        }
        refreshRecording(current)
    }

    private fun persist(recording: Recording, events: List<SessionEvent>) {
        events.forEach { store.appendEvent(recording.sessionId, it) }
        // The distance the treadmill counted in a walk or run that ends is what was done.
        recording.log?.write(events) { event ->
            val index = (event as? SessionEvent.PhaseCompleted)?.phaseIndex
            index?.let(recording.recorder::distanceIn)?.let { SetValues(distanceMeters = it) }
        }
        events.lastOrNull { it is SessionEvent.Finished }?.let { finish(recording, it.at) }
        if (this.recording === recording && events.any { it is SessionEvent.PhaseCompleted || it is SessionEvent.PhaseSkipped }) enteredPhase(recording)
    }

    /**
     * A mixed workout moved on to another step. A walk or run reached from other exercises waits for the belt to
     * move, or for Start without a treadmill; a strength step ignores the belt, and ends a wait that was skipped.
     */
    private fun enteredPhase(current: Recording) {
        if (current.face == null || current.ending) return
        val now = clock.now()
        var state = current.session.state(now)
        if (state.status == SessionState.Status.FINISHED) return
        val index = state.phaseIndex
        val follows = current.follows(index)
        val wasWaiting = current.waiting
        current.waiting = false
        // The pause was the app's own, for a step that is no longer there to wait for.
        if (state.status == SessionState.Status.PAUSED && (wasWaiting || (pausedByBelt && !follows))) {
            pausedByBelt = false
            persist(current, current.session.resume(now))
            state = current.session.state(now)
        }
        if (!follows) {
            current.stillSince = null
            if (current.prompt?.reason in BELT_REASONS || current.prompt?.reason == FinishReason.TREADMILL_LOST) current.prompt = null
            return
        }
        if (index == 0 || current.follows(index - 1) || state.status != SessionState.Status.RUNNING) {
            if (current.hadTreadmill && _state.value.belt != BeltStatus.MOVING && current.stillSince == null) current.stillSince = now
            return
        }
        // Coming from other exercises: the first reading of this step is where it counts from.
        // CLEANUP: a console that reset its distance counter between two walks skews the session's distance, which is the
        // counter's growth from the first reading to the last (ADR 0018); sum the growth per step instead.
        current.recorder.restart()
        val auto = _state.value.followTreadmill && devices.hasTreadmill
        // Always wait: the person may still be on their way to the treadmill, or it may not be connected yet.
        current.waiting = true
        if (auto && _state.value.belt != BeltStatus.MOVING) {
            // Waiting for the belt counts as the belt being still, but is not a Stop pressed on the console.
            current.stillSince = now
            current.stopAnswered = true
        }
        persist(current, current.session.pause(now))
    }

    private fun finish(finished: Recording, at: Instant) {
        if (recording !== finished) return
        recording = null
        finished.ticker?.cancel()
        store.finishSession(finished.sessionId, at)
        store.saveTotals(finished.sessionId, sessionTotals(finished.session.events, finished.timeline))
        val summary = TreadmillSummary.of(finished.timeline, finished.session.events)
        _state.update { it.copy(recording = null, finishPrompt = null, summary = summary.toUi(finished.session.events)) }
    }

    private fun refreshRecording(current: Recording) {
        if (recording !== current) return
        val now = clock.now()
        val s = current.session.state(now)
        val work = s.phase as? Phase.Work
        val events = current.session.events
        val paused = s.status == SessionState.Status.PAUSED
        val key = s.phaseIndex to events.count { it is SessionEvent.Resumed }
        if (current.stepsKey != key) {
            current.steps = TreadmillSummary.of(current.timeline, events).toUi(events).phases.filter { it.phaseNumber <= s.phaseIndex }
            current.stepsKey = key
        }
        _state.update {
            it.copy(
                recording = RecordingUi(
                    title = current.title,
                    paused = paused,
                    elapsedSeconds = activeTime(events, now).inWholeSeconds,
                    stepElapsedSeconds = s.phaseElapsed.inWholeSeconds,
                    steps = current.steps,
                    restSeconds = if (paused && current.stepJustEnded()) {
                        events.lastOrNull { it is SessionEvent.Paused }?.let { (now - it.at).inWholeSeconds }
                    } else {
                        null
                    },
                    phaseNumber = s.phaseIndex + 1,
                    phaseCount = current.timeline.covering(events).phases.size,
                    isRest = s.phase is Phase.Rest,
                    phaseRemainingSeconds = s.phaseRemaining?.inWholeSeconds,
                    targetSpeedKmh = (work?.intensity as? Intensity.Speed)?.kmh,
                    targetDistanceMeters = (work?.target as? Target.Distance)?.meters,
                    freeRun = current.freeRun,
                    player = current.face?.of(current.session, now),
                    onTreadmill = current.followsNow(now),
                    wait = when {
                        !current.waiting -> StepWait.NOT_WAITING
                        it.followTreadmill && devices.hasTreadmill && it.belt != BeltStatus.MOVING -> StepWait.FOR_BELT
                        devices.hasTreadmill -> StepWait.FOR_TAP
                        else -> StepWait.FOR_START
                    },
                ),
                tiles = tiles(),
                finishPrompt = current.prompt?.let { p ->
                    val left = AUTO_FINISH_AFTER - (now - p.at)
                    FinishPromptUi(
                        reason = p.reason,
                        sinceMinutes = (now - p.since).inWholeMinutes.toInt(),
                        autoFinishMinutes = ((left.inWholeSeconds + 59) / 60).toInt().coerceAtLeast(0),
                        endsAtSeconds = activeTime(current.session.events.filter { e -> e.at <= p.since }, p.since).inWholeSeconds,
                    )
                },
            )
        }
    }

    /** [events] give the rest after each step: a pause that a step ended in, once it is over. */
    private fun TreadmillSummary.toUi(events: List<SessionEvent>): SummaryUi {
        val rests = TreadmillSummary.pauses(events, end = null)
        val ends = events.filter { it is SessionEvent.PhaseCompleted || it is SessionEvent.PhaseSkipped }.map { it.at }
        return toUi { index ->
            ends.getOrNull(index)?.let { end -> rests.firstOrNull { (from, to) -> end in from..to } }
                ?.let { (from, to) -> (to - from).inWholeSeconds }
        }
    }

    private fun TreadmillSummary.toUi(restAfter: (Int) -> Long?) = SummaryUi(
        durationSeconds = duration.inWholeSeconds,
        distanceMeters = distanceMeters,
        averageSpeedKmh = averageSpeedKmh,
        averageHeartRateBpm = averageHeartRateBpm,
        maxHeartRateBpm = maxHeartRateBpm,
        energyKcal = energyKcal,
        estimatedSteps = estimatedSteps,
        phases = phases.map { p ->
            PhaseResultUi(
                phaseNumber = p.phaseIndex + 1,
                isRest = p.phase is Phase.Rest,
                durationSeconds = p.duration.inWholeSeconds,
                distanceMeters = p.distanceMeters,
                averageSpeedKmh = p.averageSpeedKmh,
                targetSpeedKmh = p.targetSpeedKmh,
                onTargetPercent = p.timeOnTargetSpeed?.let { f -> (f * 100).toInt() },
                restAfterSeconds = restAfter(p.phaseIndex),
            )
        },
    )

    /** Callback form of [state] for Swift. Returns a handle to stop watching. */
    fun watch(onChange: (LiveUiState) -> Unit): Cancellable = state.watchIn(scope, onChange)

    fun close() {
        recording?.let { stopRecording() }
        scope.cancel()
    }

    companion object {
        private const val SYNC_PAUSE = "treadmill.syncPause"
        private const val FOLLOW = "treadmill.follow"

        private val HALTED = setOf(BeltStatus.PAUSED, BeltStatus.STOPPED, BeltStatus.SAFETY_KEY, BeltStatus.STILL)

        /** The questions that go away when the belt moves again. */
        private val BELT_REASONS = setOf(FinishReason.BELT_STILL, FinishReason.BELT_STOPPED)
        internal val STILL_AFTER = 10.minutes
        internal val LOST_AFTER = 2.minutes
        internal val AUTO_FINISH_AFTER = 10.minutes
        private const val RECENT = "live.recent"
        private const val RECENT_COUNT = 3

        /** More than [RECENT_COUNT], so a deleted workout leaves room for the next one. */
        private const val RECENT_KEPT = 6

        /** The key prefix of a walk or a run from the catalog. */
        const val EXERCISE = "exercise:"

        private val WALK = ExerciseSlug("walk")
        private val RUN = ExerciseSlug("run")
        /** What Start records before anything was ever started. */
        private const val DEFAULT_CHOICE = "${EXERCISE}walk"

        /** A short workout to try plan checking on a real treadmill before the workout builder existed; History still reads it. */
        val demoIntervals = Workout(
            id = WorkoutId("demo-intervals"),
            version = 1,
            name = "Demo intervals",
            format = WorkoutFormat.CIRCUIT,
            parts = listOf(
                Part(
                    PartId("work"),
                    PartKind.WORK,
                    listOf(
                        run("warm-up", Target.Time(3.minutes), 6.0),
                        Step.Group(
                            id = StepId("intervals"),
                            kind = GroupKind.INTERVALS,
                            rounds = 3,
                            children = listOf(run("fast", Target.Time(1.minutes), 9.0), run("easy", Target.Time(1.minutes), 6.0)),
                        ),
                        run("finish", Target.Distance(200.0), 7.0),
                    ),
                ),
            ),
        )

        private fun run(id: String, target: Target, kmh: Double) = Step.ExerciseStep(
            id = StepId(id),
            exercise = TreadmillModule.treadmillRun,
            prescription = Prescription(listOf(SetPrescription(target, intensity = Intensity.Speed(kmh)))),
        )
    }
}
