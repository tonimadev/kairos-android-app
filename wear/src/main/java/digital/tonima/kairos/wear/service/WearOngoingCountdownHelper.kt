package digital.tonima.kairos.wear.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.Event

object WearOngoingCountdownHelper {
    private const val CHANNEL_ID = "wear_ongoing_countdown"
    private const val NOTIFICATION_ID = 0x574541
    private const val WINDOW_MS = 60 * 60_000L
    private const val MILLIS_PER_MIN = 60_000L

    fun update(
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
        val diff = nextEvent.startTime - nowMillis
        if (diff !in 1L..WINDOW_MS) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.live_countdown_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
        nm.createNotificationChannel(channel)
        val minutesLeft = ((diff + MILLIS_PER_MIN - 1L) / MILLIS_PER_MIN).toInt().coerceAtLeast(1)
        val notification =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_k_monochrome)
                .setContentTitle(nextEvent.title)
                .setContentText(context.getString(R.string.live_countdown_content, minutesLeft))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(nextEvent.startTime)
                .build()
        nm.notify(NOTIFICATION_ID, notification)
    }
}
