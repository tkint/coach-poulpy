package ch.coachpoulpy.android

import android.app.Application
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import ch.coachpoulpy.android.ui.AppPreferences
import ch.coachpoulpy.android.ui.KeystoreSecrets
import ch.coachpoulpy.data.local.DriverFactory
import ch.coachpoulpy.shared.AccountModel
import ch.coachpoulpy.shared.AppGraph
import java.util.Locale
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit

class CoachPoulpyApp : Application() {
    lateinit var graph: AppGraph
        private set

    /** The account, made at start-up so that a signed-in phone syncs as soon as the app opens. */
    lateinit var account: AccountModel
        private set

    override fun onCreate() {
        super.onCreate()
        CrashCatcher.install(this)
        graph = AppGraph(DriverFactory(this), sessionTime = ElapsedRealtime)
        // The only call a guest's phone makes: the exercises published since the last launch (ADR 0030). Offline, it keeps the catalog it has.
        graph.catalogUpdater(BuildConfig.API_URL).start()
        StepCountWorker.schedule(this)
        account = graph.account(
            baseUrl = BuildConfig.API_URL,
            secrets = KeystoreSecrets(this),
            memory = AppPreferences(this),
            // The name the phone's owner gave it, as in the server's device list; the model otherwise.
            deviceName = Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL,
            languageCode = Locale.getDefault().language,
        )
    }
}

/** Time since boot, sleep included: a set or a rest timed with the screen off keeps its length (ADR 0035). */
private object ElapsedRealtime : AbstractLongTimeSource(DurationUnit.NANOSECONDS) {
    override fun read(): Long = SystemClock.elapsedRealtimeNanos()
}
