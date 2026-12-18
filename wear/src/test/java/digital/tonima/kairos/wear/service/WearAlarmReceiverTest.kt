package digital.tonima.kairos.wear.service

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import digital.tonima.core.receiver.AlarmReceiver
import digital.tonima.core.service.AlarmSoundAndVibrateService
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WearAlarmReceiverTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        mockkObject(WearOnBodyDetector)
        mockkObject(AlarmSoundAndVibrateService)
        every {
            AlarmSoundAndVibrateService.startAlarm(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
            )
        } returns Unit
    }

    @After
    fun tearDown() {
        unmockkObject(WearOnBodyDetector)
        unmockkObject(AlarmSoundAndVibrateService)
    }

    @Test
    fun `ignores non-alarm actions cleanly`() {
        WearAlarmReceiver().onReceive(app, Intent("other.action"))

        verify(exactly = 0) {
            AlarmSoundAndVibrateService.startAlarm(
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
                any(),
            )
        }
    }

    @Test
    fun `starts alarm when wrist-only is disabled by default`() {
        val intent =
            Intent(AlarmReceiver.ACTION_ALARM_TRIGGERED).apply {
                putExtra(AlarmReceiver.EXTRA_EVENT_TITLE, "Standup")
                putExtra(AlarmReceiver.EXTRA_UNIQUE_ID, 42)
            }
        WearAlarmReceiver().onReceive(app, intent)
        Thread.sleep(200)

        verify {
            AlarmSoundAndVibrateService.startAlarm(
                context = any(),
                eventTitle = "Standup",
                uniqueId = 42,
                eventId = -1L,
                startTime = -1L,
                meetingUrl = null,
                eventLocation = null,
                eventEndTime = -1L,
                ruleVibrateOnly = false,
                ruleForceRing = false,
                challengeType = null,
            )
        }
    }
}
