package digital.tonima.kairos

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.gms.ads.MobileAds
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import digital.tonima.core.analytics.CrashReporter
import digital.tonima.core.analytics.coroutineExceptionHandler
import digital.tonima.core.data.service.IcsSubscriptionSyncWorker
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.service.AlarmSchedulingWorker
import digital.tonima.core.utils.DeviceInfoUtils
import digital.tonima.core.utils.NotificationHelper
import digital.tonima.kairos.core.ads.consent.AdsConsent
import digital.tonima.kairos.receivers.WakeUpReceiver
import digital.tonima.kairos.service.CalendarChangeObserver
import digital.tonima.kairos.service.PhoneEventSyncWorker.Companion.enqueuePeriodic
import digital.tonima.kairos.shortcuts.KairosShortcutsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import logcat.AndroidLogcatLogger
import logcat.LogPriority
import logcat.LogPriority.VERBOSE
import logcat.logcat
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class KairosApplication :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var appPreferencesRepository: AppPreferencesRepository

    @Inject
    lateinit var proUserProvider: ProUserProvider

    @Inject
    lateinit var crashReporter: CrashReporter

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        installAppCheck()
        AdsConsent.install(this)
        CoroutineScope(Dispatchers.IO + crashReporter.coroutineExceptionHandler("MobileAds"))
            .launchMobileAdsInitialization(
                crashReporter,
                awaitConsent = { AdsConsent.canRequestAds.first { it } },
            ) {
                MobileAds.initialize(this) { initializationStatus ->
                    logcat(LogPriority.INFO) { "MobileAds initialized: $initializationStatus" }
                }
            }
        try {
            WorkManager.initialize(this, workManagerConfiguration)
        } catch (e: IllegalStateException) {
            logcat(LogPriority.WARN) {
                "WorkManager already initialized, probably by a ContentProvider. Ignoring."
            }
        }
        setupLogger()
        NotificationHelper.createNotificationChannels(this)
        KairosShortcutsManager.publish(this)

        logcat(LogPriority.INFO) {
            "Kairos running in: ${DeviceInfoUtils.getProfileDescription(this)}"
        }

        ContextCompat.registerReceiver(
            this,
            WakeUpReceiver(),
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        setupRecurringWork()
        enqueuePeriodic(this)
        try {
            CalendarChangeObserver.init(this)
        } catch (e: Exception) {
            // Calendar changes are then only picked up by the periodic sync.
            crashReporter.recordNonFatal(e, "KairosApplication: failed to init CalendarChangeObserver")
        }
        CoroutineScope(Dispatchers.IO + crashReporter.coroutineExceptionHandler("KairosApplication")).launch {
            val installationDate = appPreferencesRepository.getInstallationDate().first()
            if (installationDate == 0L) {
                appPreferencesRepository.setInstallationDate(System.currentTimeMillis())
            }
        }
    }

    /** Must run before any Firebase AI call; a failure must never stop the app from starting. */
    private fun installAppCheck() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            logcat(LogPriority.INFO) { "Skipping App Check: FirebaseApp is not initialized." }
            return
        }
        try {
            AppCheckInstaller.install()
        } catch (e: IllegalStateException) {
            logcat(LogPriority.ERROR) { "App Check could not be installed: ${e.message}" }
            crashReporter.recordNonFatal(e, "KairosApplication: failed to install App Check")
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
    }

    private fun setupLogger() {
        AndroidLogcatLogger.installOnDebuggableApp(this, minPriority = VERBOSE)
    }

    private fun setupRecurringWork() {
        val constraints =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build()

        val workManager = WorkManager.getInstance(applicationContext)

        val initialRequest =
            OneTimeWorkRequestBuilder<AlarmSchedulingWorker>()
                .setConstraints(constraints)
                .build()

        workManager.enqueueUniqueWork(
            "initial-event-scheduler",
            ExistingWorkPolicy.KEEP,
            initialRequest,
        )

        val repeatingRequest =
            PeriodicWorkRequestBuilder<AlarmSchedulingWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

        workManager.enqueueUniquePeriodicWork(
            "event-scheduler",
            ExistingPeriodicWorkPolicy.KEEP,
            repeatingRequest,
        )

        val icsConstraints =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
        val icsSyncRequest =
            PeriodicWorkRequestBuilder<IcsSubscriptionSyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(icsConstraints)
                .build()
        workManager.enqueueUniquePeriodicWork(
            IcsSubscriptionSyncWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            icsSyncRequest,
        )
    }
}
