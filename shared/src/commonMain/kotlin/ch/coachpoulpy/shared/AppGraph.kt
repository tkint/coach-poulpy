package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.Catalog
import ch.coachpoulpy.core.engine.TimelineCompiler
import ch.coachpoulpy.core.model.BodyMetric
import ch.coachpoulpy.core.model.SessionRecord
import ch.coachpoulpy.core.model.Ids
import ch.coachpoulpy.core.model.Workout
import ch.coachpoulpy.core.model.WorkoutFormat
import ch.coachpoulpy.core.model.WorkoutId
import ch.coachpoulpy.data.local.DriverFactory
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.remote.AccountClient
import ch.coachpoulpy.data.remote.CatalogClient
import ch.coachpoulpy.device.ftms.KableCentral
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.TimeZone
import kotlin.time.TimeSource

/**
 * Wires the app together once at start-up. Android builds it in its Application,
 * iOS in the App struct. Guest mode: the only call a guest's phone makes is the catalog update.
 *
 * [sessionTime] times sessions (ADR 0035): a monotonic clock that goes on while the phone sleeps, so a set or a rest
 * with the screen off keeps its length. Each platform gives its own; the default one stops during deep sleep.
 */
class AppGraph(driverFactory: DriverFactory, private val sessionTime: TimeSource = TimeSource.Monotonic) {
    val compiler = TimelineCompiler()
    val store = LocalStore(driverFactory)
    val catalogRepository = CatalogRepository(store)
    val catalog: Catalog get() = catalogRepository.current

    private val sessionMigration = SessionMigration(store, compiler) { catalog }

    init {
        // Sessions recorded before ADR 0035 move onto a plan and a log before any screen reads them (#572).
        sessionMigration.run(includeOpen = true)
    }

    /** Brings the catalog up to date from the API at [baseUrl], such as https://api.coach-poulpy.com; call `start()` once at launch. */
    fun catalogUpdater(baseUrl: String) = CatalogUpdater(catalogRepository, CatalogClient(baseUrl))

    fun exerciseList(languageCode: String) = ExerciseListModel(catalog, languageCode) { recentlyUsedExercises(store) }

    /** What the user ticked in the exercise list's Equipment sheet. The apps pass the same [memory] every time. */
    fun equipmentFilter(memory: KeyValueStore) = EquipmentFilter(memory)
    /** [memory] is the one the profile uses, so Poulpy knows about pain or rehab. */
    fun home(languageCode: String, memory: KeyValueStore): HomeModel {
        val profile = profile(memory)
        return HomeModel(store, compiler, catalog, languageCode, discardOpen = ::discardOpen, painActive = profile::painActive, ledger = AchievementLedger(memory))
    }
    /** Search and filters over the finished sessions as they are now, read once: open a new one each time the search shows. */
    fun diarySearch(languageCode: String): DiarySearchModel = DiarySearchModel.of(store, catalog, languageCode)

    /** Achievements: Poulpy's tentacles and the badges. [memory] is the one the profile uses, so pain or rehab shows. */
    fun achievements(languageCode: String, memory: KeyValueStore): AchievementsModel {
        val profile = profile(memory)
        return AchievementsModel(store, languageCode, AchievementLedger(memory), profile::painActive)
    }
    fun library(languageCode: String) = LibraryModel(store, compiler, catalog, languageCode)
    /** [memory] is the one the profile uses, so the page can show the worked muscles that hurt. */
    fun workoutPage(workoutId: String, languageCode: String, memory: KeyValueStore): WorkoutPageModel {
        val profile = profile(memory)
        return WorkoutPageModel(
            WorkoutId(workoutId), store, compiler, catalog, languageCode, units = ::units,
            painAreas = { if (profile.painActive()) profile.pain.value?.areas.orEmpty().toList() else emptyList() },
        )
    }
    /** A workout file's text, read for the preview before it is added to the library. */
    fun importWorkout(fileText: String, languageCode: String) = WorkoutImport(fileText, store, catalog, compiler, languageCode, ::units)
    fun history(languageCode: String) = HistoryModel(store, languageCode)

    /** You's Statistics: the sessions of a period, the latest weight, Poulpy's tentacles and the blocks shown. */
    fun you(languageCode: String, memory: KeyValueStore) =
        YouModel(history(languageCode), store, memory, today(memory).state.map { it.stepsByDay }.distinctUntilChanged())

    /** The picture to share for a finished session of the history, the same one as straight after the session. */
    fun sessionShareCard(sessionId: String, units: UnitSystem, languageCode: String): ShareCard? =
        SessionShare(store, languageCode).card(sessionId, units)

    /** What opening a finished session shows: its figures and the exercises it went through; null when the session is gone. */
    fun sessionRecap(sessionId: String, languageCode: String): SessionRecap? =
        SessionRecaps(store, languageCode, ::units).recap(sessionId)?.let { recap ->
            recap.copy(canCreateWorkout = store.recordedSession(sessionId)?.let { SessionWorkout.draft(it, catalog) } != null)
        }

    /** The .FIT file of a finished session, to import into Garmin Connect or upload to Strava; null when it never started. */
    fun sessionFitFile(sessionId: String): SessionFitFile? =
        SessionFitExport.file(store, sessionId, TimeZone.currentSystemDefault())

    private var profileModel: ProfileModel? = null

    /** The profile, created on first use. The apps pass the same [memory] every time. */
    fun profile(memory: KeyValueStore): ProfileModel =
        profileModel ?: ProfileModel(SyncedSettings(memory, store)).also { profileModel = it }

    /** The weight or height page's model; the chart follows the log, so a new one per screen is fine. */
    fun body(metric: BodyMetric) = BodyModel(metric, store)

    private var settingsModel: SettingsModel? = null
    private var devicesModel: DevicesModel? = null
    private var liveModel: LiveModel? = null

    /** The app's settings, created on first use. The apps pass the same [memory] every time. */
    fun settings(memory: KeyValueStore): SettingsModel =
        settingsModel ?: SettingsModel(SyncedSettings(memory, store)).also { settingsModel = it }

    /**
     * The one devices model of the app. Like [live], it outlives the screens so that
     * leaving a tab mid-walk keeps the devices connected and the recording going.
     */
    fun devices(memory: KeyValueStore): DevicesModel =
        devicesModel ?: DevicesModel(KableCentral(), memory).also { devices ->
            devicesModel = devices
            // The stride length follows the profile height.
            store.bodyMeasurements(BodyMetric.HEIGHT)
                .onEach { log -> devices.setHeight(log.maxByOrNull { it.day }?.value) }
                .launchIn(CoroutineScope(SupervisorJob() + Dispatchers.Main))
        }

    /** Turns the phone's step counter into steps per hour, for Today; the apps feed it each reading. */
    fun stepCounter(memory: KeyValueStore) = StepCounter(store, memory)

    private var todayModel: TodayModel? = null

    /** You's Today section, one for the app: it follows the devices and the steps counted through the day. */
    fun today(memory: KeyValueStore): TodayModel =
        todayModel ?: TodayModel(store, devices(memory), CoroutineScope(SupervisorJob() + Dispatchers.Main)).also { todayModel = it }

    /** Live once a screen has opened it, for what follows its recording outside the screens, such as Android's notification. */
    val liveIfCreated: LiveModel? get() = liveModel

    fun live(memory: KeyValueStore, languageCode: String): LiveModel =
        liveModel ?: LiveModel(devices(memory), settings(memory).state, store, compiler, memory, catalog = { catalog }, languageCode = languageCode, time = sessionTime)
            .also {
                liveModel = it
                liveCreated.value = it
            }

    private val liveCreated = MutableStateFlow<LiveModel?>(null)
    private val playersOpen = MutableStateFlow(0)

    /** True while a guided session is open or Live records, so that nothing pops up over the workout. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val training: Flow<Boolean> = combine(
        playersOpen,
        liveCreated.flatMapLatest { live -> live?.state?.map { it.recording != null } ?: flowOf(false) },
    ) { players, recording -> players > 0 || recording }.distinctUntilChanged()

    /** The cards of the format sheet, Circuit and Sets with their names, for a screen that asks before a builder exists. */
    fun formatOptions(languageCode: String): List<WorkoutFormatOption> =
        Labels(languageCode).let { labels -> WorkoutFormat.entries.map { WorkoutFormatOption(it, labels.format(it)) } }

    // Not "newWorkout": Swift reserves the "new" prefix, and Kotlin would rename it.
    fun createWorkout(format: WorkoutFormat, languageCode: String) =
        BuilderModel(WorkoutDraft.empty(format), catalog, store, compiler, languageCode, ::units)

    /** A new workout in [format] that holds [exerciseSlug], for an exercise page's "Add to a workout". */
    fun createWorkoutWith(format: WorkoutFormat, exerciseSlug: String, languageCode: String) =
        BuilderModel(WorkoutDraft.empty(format), catalog, store, compiler, languageCode, ::units, firstExercise = exerciseSlug)

    /** Null when the workout is gone or was not made with the builder. */
    fun editWorkout(workoutId: String, languageCode: String): BuilderModel? {
        val workout = store.latestWorkout(WorkoutId(workoutId)) ?: return null
        val draft = WorkoutDraft.from(workout, catalog) ?: return null
        return BuilderModel(draft, catalog, store, compiler, languageCode, ::units)
    }

    /**
     * An unsaved copy of a workout made with the builder: a new id, version 1, "(copy)"
     * after the name, the same format and parts, and no days or history. Null otherwise.
     * Not "copyWorkout": Objective-C reserves the "copy" prefix, and Kotlin would rename it.
     */
    fun duplicateWorkout(workoutId: String, languageCode: String): BuilderModel? {
        val workout = store.latestWorkout(WorkoutId(workoutId)) ?: return null
        val draft = WorkoutDraft.from(workout, catalog) ?: return null
        val copy = draft.copy(id = null, version = 1, name = Labels(languageCode).copyName(workout.name))
        return BuilderModel(copy, catalog, store, compiler, languageCode, ::units)
    }

    /**
     * An unsaved workout of what a finished session actually did, opened in the builder to name and check
     * (`Create a workout` in the session's menu). Null when the session is gone or cannot give one: see
     * [SessionRecap.canCreateWorkout].
     */
    fun workoutFromSession(sessionId: String, languageCode: String): BuilderModel? {
        val session = store.recordedSession(sessionId) ?: return null
        val draft = SessionWorkout.draft(session, catalog) ?: return null
        return BuilderModel(draft, catalog, store, compiler, languageCode, ::units)
    }

    private var accountModel: AccountModel? = null

    /**
     * The account at [baseUrl], such as https://api.coach-poulpy.com, and its sync: one for the app's
     * life. [secrets] keeps the tokens, the Keychain on iOS and the Android Keystore; [deviceName]
     * names this phone in the server's device list and in the copies of a workout edited on two phones.
     * [memory] is the apps' own store, the one the profile and settings use. The emails are in the
     * language picked in Settings, or else in [languageCode], the phone's.
     */
    fun account(baseUrl: String, secrets: SecretStore, memory: KeyValueStore, deviceName: String, languageCode: String): AccountModel =
        accountModel ?: AccountModel(
            store, memory, secrets, AccountClient(baseUrl, SecretTokenStore(secrets)), deviceName,
            { LanguageChoice.entries.firstOrNull { it.name == memory.getString(SettingsModel.LANGUAGE) }?.code ?: languageCode },
            CoroutineScope(SupervisorJob() + Dispatchers.Main),
            training = training,
            afterSync = { sessionMigration.run(includeOpen = false) },
        ).also { accountModel = it }

    /** The units chosen in Settings, once the app has opened them; metric until then. */
    private fun units() = settingsModel?.state?.value?.units ?: UnitSystem.METRIC

    fun deleteWorkout(workoutId: String) = store.deleteWorkout(WorkoutId(workoutId))

    /** A new guided session of the latest version of a workout, ready to start. */
    fun player(workoutId: String, languageCode: String): PlayerModel? {
        val workout = store.latestWorkout(WorkoutId(workoutId)) ?: return null
        // Only one session is open at a time: one left behind ends where it was left. Live ends its own, with its summary.
        liveModel?.stopRecording()
        store.unfinishedRecord()?.let(::closeLeftOpen)
        return player(workout, Ids.newUuidV7(), languageCode)
    }

    /** The session left open when the app was closed, if any, exactly where it was. Null for a Live recording, which Live brings back. */
    fun resumeSession(languageCode: String): PlayerModel? {
        val record = store.unfinishedRecord()?.takeUnless { it.source.isLive } ?: return null
        val ref = record.workout
        val workout = ref?.let { store.workout(it.workoutId, it.version) }
        if (workout == null) {
            // Its workout was deleted: close it so it stops being offered.
            closeLeftOpen(record)
            return null
        }
        return player(workout, record.id.value, languageCode)
    }

    /**
     * Deletes [sessionId], the session left open, with everything it recorded: nothing of it shows in the history
     * or the totals. Live drops it itself when it holds the recording.
     */
    private fun discardOpen(sessionId: String) {
        if (liveModel?.discardRecording(sessionId) == true) return
        store.deleteSession(sessionId)
    }

    private fun closeLeftOpen(record: SessionRecord) = store.closeLeftOpen(record)

    private fun player(workout: Workout, sessionId: String, languageCode: String) = PlayerModel(
        workout = workout,
        timeline = compiler.compile(workout),
        catalog = catalog,
        store = store,
        languageCode = languageCode,
        units = ::units,
        sessionId = sessionId,
        events = store.events(sessionId),
        time = sessionTime,
        onClose = { playersOpen.update { it - 1 } },
        // The profile exists once Home has been shown, which is before any session starts.
        painActive = { profileModel?.painActive() ?: false },
    ).also { playersOpen.update { it + 1 } }
}
