package digital.tonima.core.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.core.net.toUri
import com.paulrybitskyi.hiltbinder.BindType
import dagger.hilt.android.qualifiers.ApplicationContext
import digital.tonima.core.receiver.AlarmReceiver
import digital.tonima.core.receiver.AlarmReceiver.Companion.ACTION_ALARM_TRIGGERED
import digital.tonima.core.receiver.AlarmReceiver.Companion.ACTION_CASCADE_PRE_ALERT
import digital.tonima.core.receiver.AlarmReceiver.Companion.ACTION_MEETING_END_GUARD
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_CHALLENGE_TYPE
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_EVENT_ID
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_EVENT_START_TIME
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_EVENT_TITLE
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_MEETING_URL
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_RULE_FORCE_RING
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_RULE_VIBRATE_ONLY
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_STAGE_MINUTES
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_UNIQUE_ID
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.repository.RawAppPreferences
import digital.tonima.core.utils.WeekendDaysProvider
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmOffset
import digital.tonima.kairos.core.model.AlarmRuleEvaluator
import digital.tonima.kairos.core.model.Event
import digital.tonima.kairos.core.model.isAlarmPausedAt
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import logcat.logcat
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

@BindType(installIn = BindType.Component.SINGLETON, to = EventAlarmScheduler::class)
class EventAlarmSchedulerImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val preferencesRepository: AppPreferencesRepository,
        private val weekendDaysProvider: WeekendDaysProvider,
    ) : EventAlarmScheduler {
        @VisibleForTesting
        internal var clock: Clock = Clock.systemDefaultZone()

        private val alarmManager = context.getSystemService(AlarmManager::class.java)

        // Event id + start of every alarm scheduled here, so alarms of events that were later
        // deleted or moved can be found and cancelled (see cancelAlarmsNotIn).
        private val scheduledAlarms = context.getSharedPreferences(SCHEDULED_ALARMS_PREFS, Context.MODE_PRIVATE)

        override fun schedule(
            event: Event,
            triggerTime: Long?,
        ) {
            val prefs =
                runBlocking {
                    preferencesRepository.observeAllPreferences().firstOrNull()
                }
            val skipWeekends = prefs?.skipWeekendsEnabled ?: false

            if (skipWeekends) {
                val eventDayOfWeek =
                    if (event.isAllDay) {
                        Instant.ofEpochMilli(event.startTime).atZone(ZoneId.of("UTC")).dayOfWeek
                    } else {
                        Instant.ofEpochMilli(event.startTime).atZone(ZoneId.systemDefault()).dayOfWeek
                    }
                if (eventDayOfWeek in weekendDaysProvider.weekendDays()) {
                    logcat { "Skipping alarm for event on weekend: ${event.title}" }
                    cancel(event)
                    return
                }
            }

            val ruleResult = AlarmRuleEvaluator.evaluate(event, prefs?.alarmRules.orEmpty())
            if (ruleResult.skipAlarm) {
                logcat { "Skipping alarm for event '${event.title}' due to smart alarm rule." }
                cancel(event)
                return
            }

            val effectiveOffsetMinutes =
                if (!event.isAllDay && triggerTime == null && ruleResult.overrideOffsetMinutes != null) {
                    ruleResult.overrideOffsetMinutes ?: 0L
                } else {
                    prefs?.alarmOffsetMinutes ?: 0L
                }

            val alarmTime =
                computeAlarmTime(
                    event = event,
                    triggerTime = triggerTime,
                    prefs = prefs,
                    effectiveOffsetMinutes = effectiveOffsetMinutes,
                    hasRuleOverride = ruleResult.overrideOffsetMinutes != null,
                )
            val skipReason =
                when {
                    alarmTime == null -> null
                    isAlarmPausedAt(prefs?.pauseUntilEpochMillis, alarmTime) ->
                        "Skipping alarm for '${event.title}': paused until ${prefs?.pauseUntilEpochMillis}."
                    alarmTime <= clock.millis() ->
                        "Skipping alarm for '${event.title}': alarm time ($alarmTime) is in the past."
                    else -> null
                }
            if (alarmTime == null || skipReason != null) {
                skipReason?.let { logcat { it } }
                cancel(event)
                return
            }

            val canScheduleExact =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alarmManager.canScheduleExactAlarms()
                } else {
                    true
                }

            val effectiveChallenge =
                ruleResult.requiredChallenge ?: prefs?.alarmChallengeType ?: AlarmChallengeType.NONE

            val intent =
                Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_ALARM_TRIGGERED
                    data = "kairos://alarm/${event.uniqueIntentId}".toUri()

                    putExtra(EXTRA_EVENT_TITLE, event.title)
                    putExtra(EXTRA_UNIQUE_ID, event.uniqueIntentId)
                    putExtra(EXTRA_EVENT_ID, event.id)
                    putExtra(EXTRA_EVENT_START_TIME, event.startTime)
                    putExtra(EXTRA_MEETING_URL, event.meetingUrl)
                    putExtra(AlarmReceiver.EXTRA_EVENT_LOCATION, event.location)
                    putExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, event.endTime)
                    putExtra(EXTRA_RULE_VIBRATE_ONLY, ruleResult.forceVibrateOnly)
                    putExtra(EXTRA_RULE_FORCE_RING, ruleResult.forceRing)
                    putExtra(EXTRA_CHALLENGE_TYPE, effectiveChallenge.name)
                }
            val pendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    event.uniqueIntentId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

            try {
                if (canScheduleExact) {
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    val showIntent =
                        launchIntent?.let {
                            PendingIntent.getActivity(
                                context,
                                0,
                                it,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            )
                        }
                    alarmManager.setAlarmClock(
                        AlarmManager.AlarmClockInfo(alarmTime, showIntent),
                        pendingIntent,
                    )
                    logcat {
                        "Alarm scheduled EXACT for event: ${event.title}"
                    }
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        alarmTime,
                        pendingIntent,
                    )
                    logcat {
                        "FALLBACK: Alarm scheduled INEXACT (exact alarms not permitted) for event: ${event.title}"
                    }
                }
                rememberScheduled(event)
                scheduleCascadePreAlerts(
                    event = event,
                    effectiveOffsetMinutes = effectiveOffsetMinutes,
                    cascadeOffsets = prefs?.cascadeOffsetsMinutes.orEmpty(),
                    pauseUntilEpochMillis = prefs?.pauseUntilEpochMillis,
                )
                scheduleMeetingEndGuard(
                    event = event,
                    enabled = prefs?.isMeetingEndGuardEnabled == true,
                    guardMinutes = prefs?.meetingEndGuardMinutes ?: DEFAULT_END_GUARD_MINUTES,
                    pauseUntilEpochMillis = prefs?.pauseUntilEpochMillis,
                )
            } catch (e: SecurityException) {
                logcat {
                    "ERROR: Could not schedule alarm for event ${event.title}: ${e.message}"
                }
            }
        }

        private fun computeAlarmTime(
            event: Event,
            triggerTime: Long?,
            prefs: RawAppPreferences?,
            effectiveOffsetMinutes: Long,
            hasRuleOverride: Boolean,
        ): Long? =
            when {
                triggerTime != null -> triggerTime
                event.isAllDay -> {
                    val allDayAlarmsEnabled = prefs?.allDayAlarmsEnabled ?: true
                    if (!allDayAlarmsEnabled) {
                        logcat {
                            "Skipping alarm for all-day event (disabled in settings): ${event.title}"
                        }
                        null
                    } else {
                        val alarmHour = prefs?.allDayAlarmHour ?: 9
                        val localDate =
                            Instant.ofEpochMilli(event.startTime).atZone(ZoneId.of("UTC")).toLocalDate()
                        localDate
                            .atTime(LocalTime.of(alarmHour, 0))
                            .atZone(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                    }
                }
                else -> {
                    val offsetMinutes =
                        if (hasRuleOverride) {
                            effectiveOffsetMinutes.coerceAtLeast(0L)
                        } else {
                            AlarmOffset.fromMinutes(effectiveOffsetMinutes).minutes
                        }
                    event.startTime - java.util.concurrent.TimeUnit.MINUTES.toMillis(offsetMinutes)
                }
            }

        override fun scheduleSnooze(
            eventTitle: String,
            uniqueId: Int,
            eventId: Long,
            startTime: Long,
            meetingUrl: String?,
            eventLocation: String?,
            eventEndTime: Long,
        ) {
            val snoozeMinutes =
                runBlocking {
                    preferencesRepository.getSnoozeTimeMinutes().firstOrNull() ?: 10
                }
            val alarmTime = clock.millis() + java.util.concurrent.TimeUnit.MINUTES.toMillis(snoozeMinutes.toLong())

            logcat {
                "Scheduling SNOOZE for event: $eventTitle at $alarmTime with ID: $uniqueId"
            }

            val intent =
                Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_ALARM_TRIGGERED
                    data = snoozeUri(uniqueId)

                    putExtra(EXTRA_EVENT_TITLE, eventTitle)
                    putExtra(EXTRA_UNIQUE_ID, uniqueId)
                    putExtra(EXTRA_EVENT_ID, eventId)
                    putExtra(EXTRA_EVENT_START_TIME, startTime)
                    putExtra(EXTRA_MEETING_URL, meetingUrl)
                    putExtra(AlarmReceiver.EXTRA_EVENT_LOCATION, eventLocation)
                    putExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, eventEndTime)
                }

            val pendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    uniqueId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

            val canScheduleExact =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alarmManager.canScheduleExactAlarms()
                } else {
                    true
                }

            try {
                if (canScheduleExact) {
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    val showIntent =
                        launchIntent?.let {
                            PendingIntent.getActivity(
                                context,
                                0,
                                it,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            )
                        }
                    alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(alarmTime, showIntent), pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmTime, pendingIntent)
                }
            } catch (e: SecurityException) {
                logcat { "ERROR: Could not schedule snooze for $eventTitle: ${e.message}" }
            }
        }

        override fun cancel(event: Event) {
            logcat {
                "Cancelling alarm for event ID: ${event.uniqueIntentId}"
            }
            val intent =
                Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_ALARM_TRIGGERED
                    data = "kairos://alarm/${event.uniqueIntentId}".toUri()
                }
            val pendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    event.uniqueIntentId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            alarmManager.cancel(pendingIntent)

            // A pending snooze is a separate alarm; cancel it too so a disabled or deleted event
            // does not ring again later.
            val snoozeIntent =
                Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_ALARM_TRIGGERED
                    data = snoozeUri(event.uniqueIntentId)
                }
            val snoozePendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    event.uniqueIntentId,
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            alarmManager.cancel(snoozePendingIntent)
            cancelCascadePreAlerts(event)
            cancelMeetingEndGuard(event)
            forgetScheduled(event)
        }

        private fun scheduleMeetingEndGuard(
            event: Event,
            enabled: Boolean,
            guardMinutes: Int,
            pauseUntilEpochMillis: Long?,
        ) {
            cancelMeetingEndGuard(event)
            if (!enabled || event.isAllDay || event.endTime <= event.startTime) return
            val guardTime = event.endTime - java.util.concurrent.TimeUnit.MINUTES.toMillis(guardMinutes.toLong())
            if (guardTime <= event.startTime ||
                guardTime <= clock.millis() ||
                isAlarmPausedAt(pauseUntilEpochMillis, guardTime)
            ) {
                return
            }
            val intent =
                Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_MEETING_END_GUARD
                    data = endGuardUri(event.uniqueIntentId)
                    putExtra(EXTRA_EVENT_TITLE, event.title)
                    putExtra(EXTRA_UNIQUE_ID, event.uniqueIntentId)
                    putExtra(EXTRA_STAGE_MINUTES, guardMinutes.toLong())
                }
            val pendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    event.uniqueIntentId xor END_GUARD_REQUEST_MASK,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, guardTime, pendingIntent)
            } catch (e: SecurityException) {
                logcat { "Cannot schedule meeting end guard for ${event.title}: ${e.message}" }
            }
        }

        private fun cancelMeetingEndGuard(event: Event) {
            val intent =
                Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_MEETING_END_GUARD
                    data = endGuardUri(event.uniqueIntentId)
                }
            val pendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    event.uniqueIntentId xor END_GUARD_REQUEST_MASK,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            alarmManager.cancel(pendingIntent)
        }

        private fun endGuardUri(uniqueId: Int) = "kairos://endguard/$uniqueId".toUri()

        private fun scheduleCascadePreAlerts(
            event: Event,
            effectiveOffsetMinutes: Long,
            cascadeOffsets: List<Long>,
            pauseUntilEpochMillis: Long?,
        ) {
            cancelCascadePreAlerts(event)
            if (event.isAllDay || cascadeOffsets.isEmpty()) return

            val scheduledStages = mutableSetOf<String>()
            for (stageMinutes in cascadeOffsets) {
                if (stageMinutes <= effectiveOffsetMinutes) continue
                val preAlertTime =
                    event.startTime - java.util.concurrent.TimeUnit.MINUTES.toMillis(stageMinutes)
                if (preAlertTime <= clock.millis() || isAlarmPausedAt(pauseUntilEpochMillis, preAlertTime)) {
                    continue
                }
                val preAlertIntent =
                    Intent(context, AlarmReceiver::class.java).apply {
                        action = ACTION_CASCADE_PRE_ALERT
                        data = cascadeUri(event.uniqueIntentId, stageMinutes)
                        putExtra(EXTRA_EVENT_TITLE, event.title)
                        putExtra(EXTRA_UNIQUE_ID, event.uniqueIntentId)
                        putExtra(EXTRA_STAGE_MINUTES, stageMinutes)
                    }
                val pendingIntent =
                    PendingIntent.getBroadcast(
                        context,
                        cascadeRequestCode(event.uniqueIntentId, stageMinutes),
                        preAlertIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                try {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, preAlertTime, pendingIntent)
                    scheduledStages.add(stageMinutes.toString())
                } catch (e: SecurityException) {
                    logcat { "Cannot schedule cascade pre-alert for ${event.title}: ${e.message}" }
                }
            }
            if (scheduledStages.isNotEmpty()) {
                synchronized(scheduledAlarms) {
                    scheduledAlarms.edit()
                        .putStringSet(cascadePrefKey(event), scheduledStages)
                        .apply()
                }
            }
        }

        private fun cancelCascadePreAlerts(event: Event) {
            val stages =
                synchronized(scheduledAlarms) {
                    val key = cascadePrefKey(event)
                    val saved = scheduledAlarms.getStringSet(key, emptySet()).orEmpty()
                    if (saved.isNotEmpty()) {
                        scheduledAlarms.edit().remove(key).apply()
                    }
                    saved
                }
            for (stageStr in stages) {
                val stageMinutes = stageStr.toLongOrNull() ?: continue
                val preAlertIntent =
                    Intent(context, AlarmReceiver::class.java).apply {
                        action = ACTION_CASCADE_PRE_ALERT
                        data = cascadeUri(event.uniqueIntentId, stageMinutes)
                    }
                val pendingIntent =
                    PendingIntent.getBroadcast(
                        context,
                        cascadeRequestCode(event.uniqueIntentId, stageMinutes),
                        preAlertIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                alarmManager.cancel(pendingIntent)
            }
        }

        private fun cascadePrefKey(event: Event) = "$KEY_CASCADE_PREFIX${alarmKey(event.id, event.startTime)}"

        private fun cascadeUri(
            uniqueId: Int,
            stageMinutes: Long,
        ) = "kairos://cascade/$uniqueId/$stageMinutes".toUri()

        private fun cascadeRequestCode(
            uniqueId: Int,
            stageMinutes: Long,
        ) = uniqueId * 31 + stageMinutes.toInt()

        override fun cancelAlarmsNotIn(currentEvents: Collection<Event>) {
            val now = clock.millis()
            val current = currentEvents.map { alarmKey(it.id, it.startTime) }.toSet()
            val stale =
                synchronized(scheduledAlarms) {
                    scheduledAlarms
                        .getStringSet(KEY_SCHEDULED, emptySet())
                        .orEmpty()
                        .filter { it !in current }
                        .mapNotNull(::eventFromKey)
                        // Started events drop out of the calendar window but may have a snooze pending.
                        .filter { it.startTime > now }
                }
            stale.forEach { event ->
                logcat { "Cancelling alarm of event ${event.id} at ${event.startTime}: no longer in the calendar." }
                cancel(event)
            }
            pruneStarted(now)
        }

        private fun rememberScheduled(event: Event) = updateScheduled { it + alarmKey(event.id, event.startTime) }

        private fun forgetScheduled(event: Event) = updateScheduled { it - alarmKey(event.id, event.startTime) }

        private fun pruneStarted(now: Long) =
            updateScheduled { keys -> keys.filterTo(mutableSetOf()) { (eventFromKey(it)?.startTime ?: 0L) > now } }

        private fun updateScheduled(transform: (Set<String>) -> Set<String>) {
            synchronized(scheduledAlarms) {
                val keys = scheduledAlarms.getStringSet(KEY_SCHEDULED, emptySet()).orEmpty()
                scheduledAlarms.edit().putStringSet(KEY_SCHEDULED, transform(keys)).apply()
            }
        }

        private fun alarmKey(
            eventId: Long,
            startTime: Long,
        ) = "$eventId:$startTime"

        private fun eventFromKey(key: String): Event? {
            val id = key.substringBefore(':').toLongOrNull() ?: return null
            val start = key.substringAfter(':').toLongOrNull() ?: return null
            return Event(id = id, title = "", startTime = start)
        }

        private fun snoozeUri(uniqueId: Int) = "kairos://alarm/$uniqueId/snooze".toUri()

        private companion object {
            const val SCHEDULED_ALARMS_PREFS = "scheduled_event_alarms"
            const val KEY_SCHEDULED = "scheduled"
            const val KEY_CASCADE_PREFIX = "cascade_"
            const val END_GUARD_REQUEST_MASK = 0x4E44
            const val DEFAULT_END_GUARD_MINUTES = 5
        }
    }
