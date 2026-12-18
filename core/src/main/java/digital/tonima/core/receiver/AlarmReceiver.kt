package digital.tonima.core.receiver

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors.fromApplication
import dagger.hilt.components.SingletonComponent
import digital.tonima.core.analytics.Analytics
import digital.tonima.core.analytics.CrashReporter
import digital.tonima.core.analytics.coroutineExceptionHandler
import digital.tonima.core.analytics.runOrReport
import digital.tonima.core.notifications.NotificationSignals
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.service.AlarmSoundAndVibrateService
import digital.tonima.core.service.EventAlarmScheduler
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.isAlarmPausedAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import logcat.logcat
import javax.inject.Inject

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SchedulerEntryPoint {
        fun scheduler(): EventAlarmScheduler
    }

    companion object {
        const val ACTION_ALARM_TRIGGERED = "digital.tonima.core.ALARM_TRIGGERED"
        const val EXTRA_EVENT_TITLE = "EXTRA_EVENT_TITLE"
        const val EXTRA_UNIQUE_ID = "EXTRA_UNIQUE_ID"
        const val EXTRA_EVENT_ID = "EXTRA_EVENT_ID"
        const val EXTRA_EVENT_START_TIME = "EXTRA_EVENT_START_TIME"
        const val EXTRA_MEETING_URL = "EXTRA_MEETING_URL"
        const val EXTRA_EVENT_LOCATION = "EXTRA_EVENT_LOCATION"
        const val EXTRA_EVENT_END_TIME = "EXTRA_EVENT_END_TIME"
        const val ACTION_SNOOZE = "digital.tonima.core.ACTION_SNOOZE"
        const val ACTION_JOIN_MEETING = "digital.tonima.core.ACTION_JOIN_MEETING"
        const val ACTION_OPEN_MAP = "digital.tonima.core.ACTION_OPEN_MAP"
        const val ACTION_FOCUS_END = "digital.tonima.core.ACTION_FOCUS_END"
        const val ACTION_CASCADE_PRE_ALERT = "digital.tonima.core.ACTION_CASCADE_PRE_ALERT"
        const val ACTION_MEETING_END_GUARD = "digital.tonima.core.ACTION_MEETING_END_GUARD"
        const val EXTRA_STAGE_MINUTES = "EXTRA_STAGE_MINUTES"
        const val EXTRA_RULE_VIBRATE_ONLY = "EXTRA_RULE_VIBRATE_ONLY"
        const val EXTRA_RULE_FORCE_RING = "EXTRA_RULE_FORCE_RING"
        const val EXTRA_CHALLENGE_TYPE = "EXTRA_CHALLENGE_TYPE"
        const val EXTRA_SOURCE = "EXTRA_SOURCE"
        private const val PRE_ALERT_CHANNEL_ID = "cascade_pre_alert_channel"
        private const val FOCUS_DND_PREFS = "kairos_focus_dnd"
        private const val KEY_PREVIOUS_FILTER = "previous_filter"
        private const val KEY_ACTIVE_FOCUS_END = "active_focus_end"
        private const val FOCUS_OVERLAP_TOLERANCE_MS = 1_000L
    }

    @Inject
    lateinit var scheduler: EventAlarmScheduler

    @Inject
    lateinit var analytics: Analytics

    @Inject
    lateinit var appStatusRepository: AppPreferencesRepository

    @Inject
    lateinit var crashReporter: CrashReporter

    // Escopo customizado para manter as tarefas rodando em background (IO) com segurança.
    // Lazy because the handler needs the injected CrashReporter.
    private val receiverScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.IO + crashReporter.coroutineExceptionHandler("AlarmReceiver"))
    }

    @SuppressLint("MissingPermission")
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            ACTION_SNOOZE -> handleSnooze(context, intent)
            ACTION_JOIN_MEETING -> handleJoinMeeting(context, intent)
            ACTION_OPEN_MAP -> handleOpenMap(context, intent)
            ACTION_FOCUS_END -> handleFocusEnd(context)
            ACTION_CASCADE_PRE_ALERT -> handleCascadePreAlert(context, intent)
            ACTION_MEETING_END_GUARD -> handleMeetingEndGuard(context, intent)
            ACTION_ALARM_TRIGGERED -> handleAlarmTriggered(context, intent)
            else -> return
        }
    }

    private fun handleOpenMap(
        context: Context,
        intent: Intent,
    ) {
        val location = intent.getStringExtra(EXTRA_EVENT_LOCATION)
        val uniqueId = intent.getIntExtra(EXTRA_UNIQUE_ID, -1)

        if (location.isNullOrBlank()) return

        analytics.logEvent(
            Analytics.EVENT_ALARM_STOP,
            mapOf(
                Analytics.PARAM_SOURCE to Analytics.SOURCE_NOTIFICATION,
                "action" to "open_map",
            ),
        )

        AlarmSoundAndVibrateService.stopAlarm(context, Analytics.SOURCE_NOTIFICATION, uniqueId)

        try {
            val uri = "google.navigation:q=${Uri.encode(location)}".toUri()
            val navigationIntent =
                Intent(Intent.ACTION_VIEW, uri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    setPackage("com.google.android.apps.maps")
                }
            context.startActivity(navigationIntent)
        } catch (e: Exception) {
            logcat { "Failed to open navigation for location '$location': ${e.message}" }
            try {
                val geoUri = "geo:0,0?q=${Uri.encode(location)}".toUri()
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, geoUri).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    },
                )
            } catch (inner: Exception) {
                logcat { "Failed to open fallback geo intent: ${inner.message}" }
            }
        }
    }

    private fun handleJoinMeeting(
        context: Context,
        intent: Intent,
    ) {
        val meetingUrl = intent.getStringExtra(EXTRA_MEETING_URL)
        val uniqueId = intent.getIntExtra(EXTRA_UNIQUE_ID, -1)

        if (meetingUrl.isNullOrBlank()) return

        analytics.logEvent(
            Analytics.EVENT_JOIN_MEETING,
            mapOf(Analytics.PARAM_SOURCE to Analytics.SOURCE_NOTIFICATION),
        )

        AlarmSoundAndVibrateService.stopAlarm(context, Analytics.SOURCE_NOTIFICATION, uniqueId)

        try {
            val meetIntent =
                Intent(Intent.ACTION_VIEW, meetingUrl.toUri()).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            context.startActivity(meetIntent)
        } catch (e: Exception) {
            logcat { "Failed to open meeting URL from notification: ${e.message}" }
        }
    }

    private fun handleSnooze(
        context: Context,
        intent: Intent,
    ) {
        val eventTitle = intent.getStringExtra(EXTRA_EVENT_TITLE) ?: ""
        val uniqueId = intent.getIntExtra(EXTRA_UNIQUE_ID, -1)
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        val startTime = intent.getLongExtra(EXTRA_EVENT_START_TIME, -1L)
        val meetingUrl = intent.getStringExtra(EXTRA_MEETING_URL)
        val eventLocation = intent.getStringExtra(EXTRA_EVENT_LOCATION)
        val endTime = intent.getLongExtra(EXTRA_EVENT_END_TIME, -1L)
        val ruleVibrateOnly = intent.getBooleanExtra(EXTRA_RULE_VIBRATE_ONLY, false)
        val ruleForceRing = intent.getBooleanExtra(EXTRA_RULE_FORCE_RING, false)
        val challengeType = intent.getStringExtra(EXTRA_CHALLENGE_TYPE)
        val source = intent.getStringExtra(EXTRA_SOURCE) ?: Analytics.SOURCE_NOTIFICATION

        if (source == Analytics.SOURCE_NOTIFICATION) {
            analytics.logEvent(
                Analytics.EVENT_ALARM_SNOOZE,
                mapOf(Analytics.PARAM_SOURCE to Analytics.SOURCE_NOTIFICATION),
            )
        }

        val pendingResult = goAsync()
        AlarmSoundAndVibrateService.stopAlarm(
            context = context,
            source = "SNOOZE",
            uniqueId = uniqueId,
        )

        receiverScope.launch(Dispatchers.IO) {
            try {
                try {
                    appStatusRepository.incrementSnoozeCount()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    crashReporter.recordNonFatal(e, "AlarmReceiver: failed to increment snooze count")
                }
                val schedulerEntryPoint =
                    fromApplication(
                        context.applicationContext,
                        SchedulerEntryPoint::class.java,
                    )
                schedulerEntryPoint
                    .scheduler()
                    .scheduleSnooze(eventTitle, uniqueId, eventId, startTime, meetingUrl, eventLocation, endTime)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                crashReporter.recordNonFatal(e, "AlarmReceiver: failed to handle snooze")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleFocusEnd(context: Context) {
        NotificationSignals.focusEnded()
        try {
            val prefs = context.getSharedPreferences(FOCUS_DND_PREFS, Context.MODE_PRIVATE)
            val activeFocusEnd = prefs.getLong(KEY_ACTIVE_FOCUS_END, -1L)
            if (activeFocusEnd > System.currentTimeMillis() + FOCUS_OVERLAP_TOLERANCE_MS) {
                logcat { "Auto Focus Mode: Overlapping meeting still active until $activeFocusEnd; keeping DND" }
                return
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                val previousFilter =
                    prefs.getInt(
                        KEY_PREVIOUS_FILTER,
                        android.app.NotificationManager.INTERRUPTION_FILTER_ALL,
                    )
                nm.setInterruptionFilter(previousFilter)
                prefs.edit().clear().apply()
                logcat { "Auto Focus Mode: DND restored to $previousFilter (meeting ended)" }
            }
        } catch (e: Exception) {
            logcat { "Auto Focus Mode: Failed to disable DND: ${e.message}" }
        }
    }

    private fun handleAlarmTriggered(
        context: Context,
        intent: Intent,
    ) {
        val eventTitle =
            intent.getStringExtra(EXTRA_EVENT_TITLE) ?: context.getString(R.string.upcoming_event)
        val uniqueId = intent.getIntExtra(EXTRA_UNIQUE_ID, System.currentTimeMillis().toInt())
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        val startTime = intent.getLongExtra(EXTRA_EVENT_START_TIME, -1L)
        val meetingUrl = intent.getStringExtra(EXTRA_MEETING_URL)
        val eventLocation = intent.getStringExtra(EXTRA_EVENT_LOCATION)
        val endTime = intent.getLongExtra(EXTRA_EVENT_END_TIME, -1L)
        val ruleVibrateOnly = intent.getBooleanExtra(EXTRA_RULE_VIBRATE_ONLY, false)
        val ruleForceRing = intent.getBooleanExtra(EXTRA_RULE_FORCE_RING, false)
        val challengeType = intent.getStringExtra(EXTRA_CHALLENGE_TYPE)

        analytics.logEvent(
            Analytics.EVENT_ALARM_FIRED,
            mapOf(Analytics.PARAM_HAS_MEETING_URL to !meetingUrl.isNullOrEmpty()),
        )

        val pendingResult = goAsync()

        receiverScope.launch {
            try {
                // ── Safety net: re-check disabled state at fire time ────────────────
                // Scheduling-side cancellation can miss stale PendingIntents (e.g. other
                // occurrences of a recurring series already armed before it was disabled),
                // so re-validate here instead of trusting AlarmManager alone.
                val isGloballyEnabled =
                    crashReporter.runOrReport("AlarmReceiver: failed to read global alarm switch", fallback = true) {
                        appStatusRepository.isGlobalAlarmEnabled().first()
                    }
                if (!isGloballyEnabled) {
                    logcat { "Alarm fired for '$eventTitle' but alarms are globally disabled; ignoring." }
                    return@launch
                }

                val pauseUntil =
                    crashReporter.runOrReport("AlarmReceiver: failed to read pause mode", fallback = null) {
                        appStatusRepository.getPauseUntilEpochMillis().first()
                    }
                if (isAlarmPausedAt(pauseUntil, System.currentTimeMillis())) {
                    logcat { "Alarm fired for '$eventTitle' during vacation pause; ignoring." }
                    return@launch
                }

                val isDisabled =
                    crashReporter.runOrReport("AlarmReceiver: failed to read disabled events", fallback = false) {
                        val disabledInstanceIds = appStatusRepository.getDisabledEventIds().first()
                        val disabledSeriesIds = appStatusRepository.getDisabledSeriesIds().first()
                        disabledInstanceIds.contains(uniqueId.toString()) ||
                            disabledSeriesIds.contains(eventId.toString())
                    }
                if (isDisabled) {
                    logcat { "Alarm fired for disabled event '$eventTitle'; ignoring." }
                    return@launch
                }

                // Optional notification features (no-ops without notification access) just read these facts.
                NotificationSignals.alarmFired(eventTitle, startTime)
                NotificationSignals.focusScheduled(startTime, endTime)

                // ── Auto Focus Mode: enable DND + schedule end ──────────────────────
                val isAutoFocusEnabled =
                    crashReporter.runOrReport("AlarmReceiver: failed to read auto focus setting", fallback = false) {
                        appStatusRepository.isAutoFocusModeEnabled().first()
                    }

                if (isAutoFocusEnabled && endTime > 0L) {
                    enableAutoFocusMode(context, endTime, uniqueId)
                }

                // ── Auto Join: skip alarm screen and open meeting URL ───────────────
                val isAutoJoinEnabled =
                    crashReporter.runOrReport("AlarmReceiver: failed to read auto join setting", fallback = false) {
                        appStatusRepository.isAutoJoinEnabled().first()
                    }

                if (isAutoJoinEnabled && !meetingUrl.isNullOrEmpty()) {
                    logcat { "Auto-Join: Opening meeting URL directly for '$eventTitle'" }
                    analytics.logEvent(
                        Analytics.EVENT_ALARM_STOP,
                        mapOf(
                            Analytics.PARAM_SOURCE to "AUTO_JOIN",
                            "action" to "join_meeting",
                        ),
                    )
                    analytics.logEvent(Analytics.EVENT_JOIN_MEETING)

                    try {
                        val meetIntent =
                            Intent(Intent.ACTION_VIEW, meetingUrl.toUri()).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                        context.startActivity(meetIntent)
                    } catch (e: Exception) {
                        logcat { "Auto-Join: Failed to open meeting URL: ${e.message}" }
                    }
                    // On Android 10+ (API 29+), background startActivity is silently blocked by BAL;
                    // always fall through to startNormalAlarm so the alarm still rings.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                        return@launch
                    }
                }

                // ── Normal alarm flow ───────────────────────────────────────────────
                startNormalAlarm(
                    context = context,
                    eventTitle = eventTitle,
                    uniqueId = uniqueId,
                    eventId = eventId,
                    startTime = startTime,
                    meetingUrl = meetingUrl,
                    eventLocation = eventLocation,
                    endTime = endTime,
                    ruleVibrateOnly = ruleVibrateOnly,
                    ruleForceRing = ruleForceRing,
                    challengeType = challengeType,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun enableAutoFocusMode(
        context: Context,
        endTime: Long,
        uniqueId: Int,
    ) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                val prefs = context.getSharedPreferences(FOCUS_DND_PREFS, Context.MODE_PRIVATE)
                val currentActiveEnd = prefs.getLong(KEY_ACTIVE_FOCUS_END, -1L)
                val editor = prefs.edit()
                if (!prefs.contains(KEY_PREVIOUS_FILTER)) {
                    editor.putInt(KEY_PREVIOUS_FILTER, nm.currentInterruptionFilter)
                }
                editor.putLong(KEY_ACTIVE_FOCUS_END, maxOf(currentActiveEnd, endTime))
                editor.apply()

                nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                logcat { "Auto Focus Mode: DND enabled (meeting started)" }

                // Schedule DND disable at meeting end
                val alarmManager = context.getSystemService(android.app.AlarmManager::class.java)
                val focusEndIntent =
                    Intent(context, AlarmReceiver::class.java).apply {
                        action = ACTION_FOCUS_END
                    }
                val pendingIntent =
                    android.app.PendingIntent.getBroadcast(
                        context,
                        uniqueId + 0x0F0C05,
                        focusEndIntent,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                    )

                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                            android.app.AlarmManager.RTC_WAKEUP,
                            endTime,
                            pendingIntent,
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            android.app.AlarmManager.RTC_WAKEUP,
                            endTime,
                            pendingIntent,
                        )
                    }
                    logcat { "Auto Focus Mode: Scheduled DND disable at $endTime" }
                } catch (e: SecurityException) {
                    logcat { "Auto Focus Mode: Cannot schedule focus-end alarm: ${e.message}" }
                }
            } else {
                logcat { "Auto Focus Mode: No notification policy access" }
            }
        } catch (e: Exception) {
            logcat { "Auto Focus Mode: Failed to enable DND: ${e.message}" }
        }
    }

    private fun handleCascadePreAlert(
        context: Context,
        intent: Intent,
    ) {
        val eventTitle =
            intent.getStringExtra(EXTRA_EVENT_TITLE) ?: context.getString(R.string.upcoming_event)
        val uniqueId = intent.getIntExtra(EXTRA_UNIQUE_ID, System.currentTimeMillis().toInt())
        val stageMinutes = intent.getLongExtra(EXTRA_STAGE_MINUTES, 0L)
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val isGloballyEnabled =
                    crashReporter.runOrReport("AlarmReceiver: pre-alert global switch", fallback = true) {
                        appStatusRepository.isGlobalAlarmEnabled().first()
                    }
                val pauseUntil =
                    crashReporter.runOrReport("AlarmReceiver: pre-alert pause", fallback = null) {
                        appStatusRepository.getPauseUntilEpochMillis().first()
                    }
                if (!isGloballyEnabled || isAlarmPausedAt(pauseUntil, System.currentTimeMillis())) {
                    return@launch
                }
                val nm =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                val channel =
                    android.app.NotificationChannel(
                        PRE_ALERT_CHANNEL_ID,
                        context.getString(R.string.cascade_pre_alert_channel),
                        android.app.NotificationManager.IMPORTANCE_HIGH,
                    )
                nm.createNotificationChannel(channel)
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                val contentIntent =
                    launchIntent?.let {
                        android.app.PendingIntent.getActivity(
                            context,
                            uniqueId,
                            it,
                            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                                android.app.PendingIntent.FLAG_IMMUTABLE,
                        )
                    }
                val notification =
                    androidx.core.app.NotificationCompat.Builder(context, PRE_ALERT_CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_k_monochrome)
                        .setContentTitle(context.getString(R.string.cascade_pre_alert_title, stageMinutes.toInt()))
                        .setContentText(eventTitle)
                        .setAutoCancel(true)
                        .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                        .apply { if (contentIntent != null) setContentIntent(contentIntent) }
                        .build()
                nm.notify((uniqueId xor stageMinutes.toInt()), notification)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleMeetingEndGuard(
        context: Context,
        intent: Intent,
    ) {
        val eventTitle =
            intent.getStringExtra(EXTRA_EVENT_TITLE) ?: context.getString(R.string.upcoming_event)
        val uniqueId = intent.getIntExtra(EXTRA_UNIQUE_ID, System.currentTimeMillis().toInt())
        val minutesLeft = intent.getLongExtra(EXTRA_STAGE_MINUTES, 5L)
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val isGloballyEnabled =
                    crashReporter.runOrReport("AlarmReceiver: end-guard global switch", fallback = true) {
                        appStatusRepository.isGlobalAlarmEnabled().first()
                    }
                val pauseUntil =
                    crashReporter.runOrReport("AlarmReceiver: end-guard pause", fallback = null) {
                        appStatusRepository.getPauseUntilEpochMillis().first()
                    }
                if (!isGloballyEnabled || isAlarmPausedAt(pauseUntil, System.currentTimeMillis())) {
                    return@launch
                }
                val nm =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                val channel =
                    android.app.NotificationChannel(
                        PRE_ALERT_CHANNEL_ID,
                        context.getString(R.string.cascade_pre_alert_channel),
                        android.app.NotificationManager.IMPORTANCE_HIGH,
                    )
                nm.createNotificationChannel(channel)
                val notification =
                    androidx.core.app.NotificationCompat.Builder(context, PRE_ALERT_CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_k_monochrome)
                        .setContentTitle(
                            context.getString(R.string.meeting_end_guard_notification_title, minutesLeft.toInt()),
                        )
                        .setContentText(eventTitle)
                        .setAutoCancel(true)
                        .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                        .build()
                nm.notify((uniqueId xor 0x4E44), notification)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun startNormalAlarm(
        context: Context,
        eventTitle: String,
        uniqueId: Int,
        eventId: Long,
        startTime: Long,
        meetingUrl: String?,
        eventLocation: String?,
        endTime: Long,
        ruleVibrateOnly: Boolean = false,
        ruleForceRing: Boolean = false,
        challengeType: String? = null,
    ) {
        val isWatch = context.packageManager.hasSystemFeature("android.hardware.type.watch")

        if (isWatch) {
            try {
                val activityClass = Class.forName("digital.tonima.kairos.wear.WearAlarmActivity")
                val activityIntent =
                    Intent(context, activityClass).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        putExtra(EXTRA_EVENT_TITLE, eventTitle)
                        putExtra(EXTRA_UNIQUE_ID, uniqueId)
                        putExtra(EXTRA_EVENT_ID, eventId)
                        putExtra(EXTRA_EVENT_START_TIME, startTime)
                        putExtra(EXTRA_MEETING_URL, meetingUrl)
                        putExtra(EXTRA_EVENT_LOCATION, eventLocation)
                        putExtra(EXTRA_EVENT_END_TIME, endTime)
                        putExtra(EXTRA_CHALLENGE_TYPE, challengeType)
                    }
                context.startActivity(activityIntent)
                return
            } catch (e: Exception) {
                logcat(logcat.LogPriority.ERROR) { "Failed to start WearAlarmActivity: ${e.message}" }
            }
        }

        AlarmSoundAndVibrateService.startAlarm(
            context = context,
            eventTitle = eventTitle,
            uniqueId = uniqueId,
            eventId = eventId,
            startTime = startTime,
            meetingUrl = meetingUrl,
            eventLocation = eventLocation,
            eventEndTime = endTime,
            ruleVibrateOnly = ruleVibrateOnly,
            ruleForceRing = ruleForceRing,
            challengeType = challengeType,
        )
    }
}
