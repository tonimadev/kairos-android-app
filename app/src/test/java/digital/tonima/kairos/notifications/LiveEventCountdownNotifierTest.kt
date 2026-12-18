package digital.tonima.kairos.notifications

import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import digital.tonima.core.notifications.LiveEventCountdownNotifier
import digital.tonima.kairos.core.model.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LiveEventCountdownNotifierTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val nowMs = 1_700_000_000_000L

    @Test
    fun `updateCountdown posts ongoing notification inside 60 min window and cancels when disabled`() {
        val nm = app.getSystemService(NotificationManager::class.java)
        val upcoming = Event(id = 1L, title = "Demo", startTime = nowMs + 25 * 60_000L)

        LiveEventCountdownNotifier.updateCountdown(app, enabled = true, nextEvent = upcoming, nowMillis = nowMs)
        assertEquals(1, shadowOf(nm).allNotifications.size)

        LiveEventCountdownNotifier.updateCountdown(app, enabled = false, nextEvent = upcoming, nowMillis = nowMs)
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
    }
}
