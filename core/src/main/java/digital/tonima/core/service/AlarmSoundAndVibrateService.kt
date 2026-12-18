package digital.tonima.core.service

import android.app.AlarmManager
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
import android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dagger.hilt.android.AndroidEntryPoint
import digital.tonima.core.analytics.Analytics
import digital.tonima.core.analytics.CrashReporter
import digital.tonima.core.analytics.coroutineExceptionHandler
import digital.tonima.core.analytics.runOrReport
import digital.tonima.core.receiver.AlarmReceiver
import digital.tonima.core.repository.AppPreferencesRepositoryImpl
import digital.tonima.core.repository.RawAppPreferences
import digital.tonima.core.sync.WearMessagingHelper
import digital.tonima.kairos.core.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import logcat.logcat
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@AndroidEntryPoint
class AlarmSoundAndVibrateService : Service() {
    companion object {
        val VIBRATION_PATTERN = longArrayOf(0, 500, 500)
        const val VIBRATION_REPEAT_INDEX = 0
        const val ACTION_START_ALARM = "digital.tonima.core.service.START_ALARM_SOUND"
        const val ACTION_STOP_ALARM = "digital.tonima.core.service.STOP_ALARM_SOUND"
        const val EXTRA_SOURCE = "EXTRA_SOURCE"
        const val EXTRA_UNIQUE_ID = "EXTRA_UNIQUE_ID"
        const val ACTION_FINISH_ALARM_ACTIVITY = "digital.tonima.core.service.FINISH_ALARM_ACTIVITY"

        /** Set when the alarm screen is opened by the fallback notification and must start the sound itself. */
        const val EXTRA_START_ALARM_SOUND = "EXTRA_START_ALARM_SOUND"
        private const val NOTIFICATION_CHANNEL_ID = "calendar_alarm_channel"
        const val NOTIFICATION_ID = 0xA11A7
        private const val WEAR_SYNC_TIMEOUT_MS = 2_000L

        fun startAlarm(
            context: Context,
            eventTitle: String? = null,
            uniqueId: Int = -1,
            eventId: Long = -1L,
            startTime: Long = -1L,
            meetingUrl: String? = null,
            eventLocation: String? = null,
            eventEndTime: Long = -1L,
            ruleVibrateOnly: Boolean = false,
            ruleForceRing: Boolean = false,
            challengeType: String? = null,
        ) {
            val intent =
                Intent(context, AlarmSoundAndVibrateService::class.java).apply {
                    action = ACTION_START_ALARM
                    if (!eventTitle.isNullOrEmpty()) {
                        putExtra(AlarmReceiver.EXTRA_EVENT_TITLE, eventTitle)
                    }
                    putExtra(AlarmReceiver.EXTRA_UNIQUE_ID, uniqueId)
                    putExtra(AlarmReceiver.EXTRA_EVENT_ID, eventId)
                    putExtra(AlarmReceiver.EXTRA_EVENT_START_TIME, startTime)
                    putExtra(AlarmReceiver.EXTRA_MEETING_URL, meetingUrl)
                    putExtra(AlarmReceiver.EXTRA_EVENT_LOCATION, eventLocation)
                    putExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, eventEndTime)
                    putExtra(AlarmReceiver.EXTRA_RULE_VIBRATE_ONLY, ruleVibrateOnly)
                    putExtra(AlarmReceiver.EXTRA_RULE_FORCE_RING, ruleForceRing)
                    if (challengeType != null) {
                        putExtra(AlarmReceiver.EXTRA_CHALLENGE_TYPE, challengeType)
                    }
                }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: IllegalStateException) {
                if (!isBackgroundStartBlocked(e)) throw e
                logcat(logcat.LogPriority.WARN) {
                    "AlarmSoundAndVibrateService: background start not allowed, posting fallback alarm notification"
                }
                AlarmFallbackNotification.post(context, intent, eventTitle, uniqueId)
            }
        }

        // ForegroundServiceStartNotAllowedException only exists on API 31+ (minSdk is 28),
        // so it cannot be named in a catch clause directly.
        private fun isBackgroundStartBlocked(e: IllegalStateException): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException

        fun stopAlarm(
            context: Context,
            source: String = Analytics.SOURCE_NOTIFICATION,
            uniqueId: Int = -1,
        ) {
            val stopIntent =
                Intent(context, AlarmSoundAndVibrateService::class.java).apply {
                    action = ACTION_STOP_ALARM
                    putExtra(EXTRA_SOURCE, source)
                    putExtra(EXTRA_UNIQUE_ID, uniqueId)
                }
            try {
                context.startService(stopIntent)
            } catch (e: IllegalStateException) {
                if (!isBackgroundStartBlocked(e)) throw e
                logcat(logcat.LogPriority.WARN) {
                    "AlarmSoundAndVibrateService: background stopService fallback for $source ($uniqueId)"
                }
                context.stopService(Intent(context, AlarmSoundAndVibrateService::class.java))
                (context.getSystemService(NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIFICATION_ID)
                context.sendBroadcast(
                    Intent(ACTION_FINISH_ALARM_ACTIVITY).setPackage(context.packageName),
                )
            }
        }
    }

    @Inject
    lateinit var analytics: Analytics

    @Inject
    lateinit var wearMessagingHelper: WearMessagingHelper

    @Inject
    lateinit var crashReporter: CrashReporter

    // Lazy because the handler needs the injected CrashReporter.
    private val serviceScope by lazy {
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main + crashReporter.coroutineExceptionHandler("AlarmSoundAndVibrateService"),
        )
    }
    private val dismissSyncScope by lazy {
        CoroutineScope(
            SupervisorJob() + Dispatchers.IO + crashReporter.coroutineExceptionHandler("AlarmDismissSync"),
        )
    }

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var autoDismissJob: kotlinx.coroutines.Job? = null
    private var volumeJob: kotlinx.coroutines.Job? = null
    private var announcer: AlarmAnnouncer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        logcat { "AlarmSoundAndVibrateService: onStartCommand - action: ${intent?.action}" }

        when (intent?.action) {
            ACTION_START_ALARM -> {
                stopAndReleaseResources()

                val eventTitle =
                    intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_TITLE)
                val uniqueId =
                    intent.getIntExtra(AlarmReceiver.EXTRA_UNIQUE_ID, -1)
                val eventId =
                    intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_ID, -1L)
                val startTime =
                    intent.getLongExtra(
                        AlarmReceiver.EXTRA_EVENT_START_TIME,
                        -1L,
                    )
                val meetingUrl = intent.getStringExtra(AlarmReceiver.EXTRA_MEETING_URL)
                val eventLocation = intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_LOCATION)
                val eventEndTime = intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, -1L)
                val ruleVibrateOnly = intent.getBooleanExtra(AlarmReceiver.EXTRA_RULE_VIBRATE_ONLY, false)
                val ruleForceRing = intent.getBooleanExtra(AlarmReceiver.EXTRA_RULE_FORCE_RING, false)
                val challengeType = intent.getStringExtra(AlarmReceiver.EXTRA_CHALLENGE_TYPE)

                ensureForeground(
                    eventTitle = eventTitle,
                    uniqueId = uniqueId,
                    eventId = eventId,
                    startTime = startTime,
                    meetingUrl = meetingUrl,
                    eventLocation = eventLocation,
                    eventEndTime = eventEndTime,
                    challengeType = challengeType,
                )

                val prefs =
                    crashReporter.runOrReport<RawAppPreferences?>(
                        "AlarmSoundAndVibrateService: failed to read preferences",
                        fallback = null,
                    ) {
                        runBlocking { AppPreferencesRepositoryImpl(applicationContext).observeAllPreferences().first() }
                    }
                val vibrateOnly =
                    if (ruleForceRing) {
                        false
                    } else {
                        (prefs?.vibrateOnly == true) ||
                            (prefs?.vibrateOnlyEventIds?.contains(uniqueId.toString()) == true) ||
                            ruleVibrateOnly
                    }
                val autoDismissMinutes = prefs?.autoDismissMinutes ?: 10

                autoDismissJob?.cancel()
                autoDismissJob =
                    serviceScope.launch {
                        delay((autoDismissMinutes * 60 * 1000L).milliseconds)
                        logcat {
                            "AlarmSoundAndVibrateService: " +
                                "Auto-dismissing alarm after $autoDismissMinutes minutes."
                        }
                        sendBroadcast(
                            Intent(ACTION_FINISH_ALARM_ACTIVITY).setPackage(packageName),
                        )
                        stopAlarm(
                            applicationContext,
                            source = "AUTO_DISMISS",
                            uniqueId = uniqueId,
                        )
                    }

                vibrator =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val vibratorManager = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
                        vibratorManager.defaultVibrator
                    } else {
                        @Suppress("DEPRECATION")
                        getSystemService(VIBRATOR_SERVICE) as Vibrator
                    }
                vibrator?.vibrate(
                    VibrationEffect
                        .createWaveform(VIBRATION_PATTERN, VIBRATION_REPEAT_INDEX),
                )

                if (!vibrateOnly) {
                    val customUri = prefs?.customRingtoneUri?.toUri()

                    val candidateUris =
                        listOfNotNull(
                            customUri,
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                        )

                    var obtained: Ringtone? = null
                    var usedUri: Uri? = null
                    for (u in candidateUris) {
                        val r = RingtoneManager.getRingtone(applicationContext, u)
                        if (r != null) {
                            obtained = r
                            usedUri = u
                            break
                        }
                    }

                    if (obtained != null) {
                        ringtone = obtained
                        try {
                            ringtone?.audioAttributes =
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build()
                        } catch (e: Exception) {
                            logcat(logcat.LogPriority.WARN) {
                                "AlarmSoundAndVibrateService: Falha ao definir AudioAttributes: " +
                                    e.localizedMessage
                            }
                        }
                        try {
                            ringtone?.isLooping = true
                        } catch (e: Exception) {
                            logcat(logcat.LogPriority.WARN) {
                                "AlarmSoundAndVibrateService: Falha ao definir isLooping: " +
                                    e.localizedMessage
                            }
                        }
                        try {
                            applyAlarmSoundOptions(eventTitle, prefs)
                            ringtone?.play()
                            logcat { "AlarmSoundAndVibrateService: Ringtone iniciado. Uri usada: $usedUri" }
                        } catch (e: Exception) {
                            // The alarm is now vibration-only: make it visible in production.
                            crashReporter.recordNonFatal(
                                e,
                                "AlarmSoundAndVibrateService: failed to play ringtone $usedUri",
                            )
                        }
                    } else {
                        logcat(logcat.LogPriority.ERROR) {
                            "AlarmSoundAndVibrateService: Falha ao obter Ringtone " +
                                "(todas as URIs padrão retornaram null)."
                        }
                    }
                } else {
                    logcat { "AlarmSoundAndVibrateService: Modo somente vibrar ativado. Som não será reproduzido." }
                }
            }

            ACTION_STOP_ALARM -> {
                logcat { "AlarmSoundAndVibrateService: Recebida solicitação para parar alarme." }
                val source = intent.getStringExtra(EXTRA_SOURCE) ?: Analytics.SOURCE_NOTIFICATION
                val uniqueId = intent.getIntExtra(EXTRA_UNIQUE_ID, -1)

                if (source == Analytics.SOURCE_NOTIFICATION) {
                    analytics.logEvent(
                        Analytics.EVENT_ALARM_STOP,
                        mapOf(Analytics.PARAM_SOURCE to Analytics.SOURCE_NOTIFICATION),
                    )
                }

                // Sync with Wear/Phone on a detached IO scope so stopSelf()/onDestroy()
                // does not cancel the DataClient write mid-flight.
                if (source != "WEAR_SYNC" && source != "PHONE_SYNC") {
                    dismissSyncScope.launch {
                        wearMessagingHelper.sendDismissAlarm(uniqueId)
                    }
                }

                ensureForegroundStopping()
                sendBroadcast(Intent(ACTION_FINISH_ALARM_ACTIVITY).setPackage(packageName))
                stopAndReleaseResources()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            else -> {
                logcat { "AlarmSoundAndVibrateService: Ação desconhecida ou nula." }
            }
        }

        return START_NOT_STICKY
    }

    private fun ensureForegroundStopping() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel =
            NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.event_alarm),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
        nm.createNotificationChannel(channel)
        val notification =
            NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_k_monochrome)
                .setContentTitle(getString(R.string.event_alarm))
                .setSilent(true)
                .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, foregroundServiceType())
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            crashReporter.recordNonFatal(e, "AlarmSoundAndVibrateService: failed to start foreground on stop")
        }
    }

    private fun ensureForeground(
        eventTitle: String?,
        uniqueId: Int = -1,
        eventId: Long = -1L,
        startTime: Long = -1L,
        meetingUrl: String? = null,
        eventLocation: String? = null,
        eventEndTime: Long = -1L,
        challengeType: String? = null,
    ) {
        val isWatch = packageManager.hasSystemFeature("android.hardware.type.watch")
        val fullScreenPendingIntent =
            try {
                val activityClassName =
                    if (isWatch) {
                        "digital.tonima.kairos.wear.WearAlarmActivity"
                    } else {
                        "digital.tonima.kairos.ui.view.AlarmActivity"
                    }
                val fullScreenIntent =
                    Intent(
                        applicationContext,
                        Class.forName(activityClassName),
                    ).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        putExtra(AlarmReceiver.EXTRA_EVENT_TITLE, eventTitle)
                        putExtra(AlarmReceiver.EXTRA_UNIQUE_ID, uniqueId)
                        putExtra(AlarmReceiver.EXTRA_EVENT_ID, eventId)
                        putExtra(AlarmReceiver.EXTRA_EVENT_START_TIME, startTime)
                        putExtra(AlarmReceiver.EXTRA_MEETING_URL, meetingUrl)
                        putExtra(AlarmReceiver.EXTRA_EVENT_LOCATION, eventLocation)
                        putExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, eventEndTime)
                        if (challengeType != null) {
                            putExtra(AlarmReceiver.EXTRA_CHALLENGE_TYPE, challengeType)
                        }
                    }
                PendingIntent.getActivity(
                    applicationContext,
                    uniqueId,
                    fullScreenIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            } catch (e: Exception) {
                crashReporter.recordNonFatal(e, "AlarmSoundAndVibrateService: failed to create full-screen intent")
                null
            }

        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel =
            NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.event_alarm),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = getString(R.string.notification_description)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        nm.createNotificationChannel(channel)

        val snoozeIntent =
            Intent(this, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_SNOOZE
                putExtra(AlarmReceiver.EXTRA_EVENT_TITLE, eventTitle)
                putExtra(AlarmReceiver.EXTRA_UNIQUE_ID, uniqueId)
                putExtra(AlarmReceiver.EXTRA_EVENT_ID, eventId)
                putExtra(AlarmReceiver.EXTRA_EVENT_START_TIME, startTime)
                putExtra(AlarmReceiver.EXTRA_MEETING_URL, meetingUrl)
                putExtra(AlarmReceiver.EXTRA_EVENT_LOCATION, eventLocation)
                putExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, eventEndTime)
            }
        val snoozePendingIntent =
            PendingIntent.getBroadcast(
                this,
                uniqueId,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val hasChallenge = !challengeType.isNullOrBlank() && challengeType != "NONE"
        val stopIntent =
            Intent(this, AlarmSoundAndVibrateService::class.java).apply {
                action = ACTION_STOP_ALARM
                putExtra(EXTRA_UNIQUE_ID, uniqueId)
            }
        val stopPendingIntent =
            if (hasChallenge && fullScreenPendingIntent != null) {
                fullScreenPendingIntent
            } else {
                PendingIntent.getService(
                    this,
                    uniqueId,
                    stopIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

        val joinMeetingPendingIntent =
            meetingUrl?.let {
                val joinIntent =
                    Intent(this, AlarmReceiver::class.java).apply {
                        action = AlarmReceiver.ACTION_JOIN_MEETING
                        putExtra(AlarmReceiver.EXTRA_MEETING_URL, it)
                        putExtra(AlarmReceiver.EXTRA_UNIQUE_ID, uniqueId)
                    }
                PendingIntent.getBroadcast(
                    this,
                    uniqueId + 1,
                    joinIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

        val openMapPendingIntent =
            eventLocation?.let {
                val mapIntent =
                    Intent(this, AlarmReceiver::class.java).apply {
                        action = AlarmReceiver.ACTION_OPEN_MAP
                        putExtra(AlarmReceiver.EXTRA_EVENT_LOCATION, it)
                        putExtra(AlarmReceiver.EXTRA_UNIQUE_ID, uniqueId)
                    }
                PendingIntent.getBroadcast(
                    this,
                    uniqueId + 2,
                    mapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

        val contentText = eventTitle ?: getString(R.string.upcoming_event)
        val notificationBuilder =
            NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_k_monochrome)
                .setContentTitle(getString(R.string.event_alarm))
                .setContentText(contentText)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setLocalOnly(true)
                .setAutoCancel(false)
                .addAction(0, getString(R.string.snooze), snoozePendingIntent)
                .addAction(0, getString(R.string.stop), stopPendingIntent)

        joinMeetingPendingIntent?.let {
            notificationBuilder.addAction(
                0,
                getString(R.string.join_meeting_label),
                it,
            )
        }

        openMapPendingIntent?.let {
            notificationBuilder.addAction(
                0,
                getString(R.string.open_map_label),
                it,
            )
        }

        if (fullScreenPendingIntent != null) {
            notificationBuilder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        val notification = notificationBuilder.build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    foregroundServiceType(),
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            crashReporter.recordNonFatal(e, "AlarmSoundAndVibrateService: failed to start foreground")
        }
    }

    /**
     * systemExempted is only allowed while the exact-alarm permission is granted; once the user
     * revokes it startForeground throws, so fall back to a short service (no permission needed,
     * but the system stops it after about 3 minutes — see [onTimeout]).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun foregroundServiceType(): Int =
        if (getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) {
            FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else {
            FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
        }

    /** Escalating volume and the spoken announcement: both start the ringtone quietly. */
    private fun applyAlarmSoundOptions(
        eventTitle: String?,
        prefs: RawAppPreferences?,
    ) {
        val escalatingVolume = prefs?.isEscalatingVolumeEnabled == true
        val announceEvent = !eventTitle.isNullOrBlank() && prefs?.isAnnounceEventEnabled == true
        if (!escalatingVolume && !announceEvent) return

        setRingtoneVolume(alarmInitialVolume(escalatingVolume, announceEvent))
        volumeJob =
            serviceScope.launch {
                if (escalatingVolume) rampRingtoneVolume() else restoreFullVolumeAfterAnnouncementTimeout()
            }
        if (announceEvent) {
            val onAnnouncementFinished: () -> Unit = {
                if (!escalatingVolume) {
                    serviceScope.launch {
                        volumeJob?.cancel()
                        setRingtoneVolume(ALARM_FULL_VOLUME)
                    }
                }
            }
            announcer =
                crashReporter.runOrReport("AlarmSoundAndVibrateService: failed to start announcement", null) {
                    AlarmAnnouncer(
                        applicationContext,
                        getString(R.string.announce_event_speech, eventTitle),
                        resources.configuration.locales[0],
                        onAnnouncementFinished,
                    )
                }
            if (announcer == null) onAnnouncementFinished()
        }
    }

    private suspend fun rampRingtoneVolume() {
        val rampStart = SystemClock.elapsedRealtime()
        do {
            val volume = alarmVolumeAt(SystemClock.elapsedRealtime() - rampStart)
            setRingtoneVolume(volume)
            delay(ALARM_VOLUME_STEP_MS.milliseconds)
        } while (volume < ALARM_FULL_VOLUME)
    }

    private suspend fun restoreFullVolumeAfterAnnouncementTimeout() {
        delay(ALARM_ANNOUNCE_TIMEOUT_MS.milliseconds)
        setRingtoneVolume(ALARM_FULL_VOLUME)
    }

    private fun setRingtoneVolume(volume: Float) {
        ringtone?.volume = volume
    }

    private fun stopAndReleaseResources() {
        volumeJob?.cancel()
        volumeJob = null
        announcer?.release()
        announcer = null

        if (ringtone?.isPlaying == true) {
            ringtone?.stop()
            logcat { "AlarmSoundAndVibrateService: Ringtone parado." }
        }
        ringtone = null

        vibrator?.cancel()
        vibrator = null
        logcat { "AlarmSoundAndVibrateService: Vibração cancelada." }

        autoDismissJob?.cancel()
        autoDismissJob = null
    }

    // A short-service fallback must stop within seconds of timing out, or the app gets an ANR.
    override fun onTimeout(startId: Int) {
        stopOnShortServiceTimeout()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) {
        stopOnShortServiceTimeout()
    }

    private fun stopOnShortServiceTimeout() {
        logcat(logcat.LogPriority.WARN) { "AlarmSoundAndVibrateService: short service timed out, stopping alarm." }
        stopAndReleaseResources()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        logcat { "AlarmSoundAndVibrateService: onDestroy chamado. Garantindo que os recursos sejam liberados." }
        serviceScope.cancel()
        stopAndReleaseResources()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
