package digital.tonima.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.Event

object LiveEventCountdownNotifier {
    const val CHANNEL_ID = "live_event_countdown_channel"
    const val NOTIFICATION_ID = 0x4C1FE
    private const val WINDOW_MINUTES = 60
    private const val MILLIS_PER_MINUTE = 60_000L

    fun updateCountdown(
        context: Context,
        enabled: Boolean,
        nextEvent: Event?,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!enabled || nextEvent == null || nextEvent.isAllDay) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        val diffMillis = nextEvent.startTime - nowMillis
        val windowMillis = WINDOW_MINUTES * MILLIS_PER_MINUTE
        if (diffMillis !in 1L..windowMillis) {
            nm.cancel(NOTIFICATION_ID)
            return
        }

        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.live_countdown_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
        nm.createNotificationChannel(channel)

        val minutesLeft =
            ((diffMillis + MILLIS_PER_MINUTE - 1L) / MILLIS_PER_MINUTE)
                .toInt()
                .coerceIn(1, WINDOW_MINUTES)
        val elapsedMinutes = (WINDOW_MINUTES - minutesLeft).coerceIn(0, WINDOW_MINUTES)
        val contentIntent =
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                PendingIntent.getActivity(
                    context,
                    NOTIFICATION_ID,
                    launch,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

        val builder =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_k_monochrome)
                .setContentTitle(nextEvent.title)
                .setContentText(context.getString(R.string.live_countdown_content, minutesLeft))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(nextEvent.startTime)
                .setProgress(WINDOW_MINUTES, elapsedMinutes, false)
                .apply {
                    if (contentIntent != null) setContentIntent(contentIntent)
                }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            builder.setRequestPromotedOngoing(true)
            builder.setShortCriticalText("${minutesLeft}m")
        }

        nm.notify(NOTIFICATION_ID, builder.build())
    }
}
