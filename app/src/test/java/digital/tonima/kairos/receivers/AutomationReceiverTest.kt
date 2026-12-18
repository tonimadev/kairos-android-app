package digital.tonima.kairos.receivers

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import digital.tonima.core.repository.AppPreferencesRepository
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutomationReceiverTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val automationEnabled = MutableStateFlow(false)
    private val prefsRepo: AppPreferencesRepository =
        mockk(relaxed = true) {
            every { isAutomationIntentsEnabled() } returns automationEnabled
        }

    @Test
    fun `broadcasts are ignored when external automation is disabled`() =
        runTest {
            val receiver = AutomationReceiver().apply { appPreferencesRepository = prefsRepo }

            receiver.handleAutomationIntent(
                app,
                Intent(AutomationReceiver.ACTION_SET_ALARMS).putExtra(AutomationReceiver.EXTRA_ENABLED, false),
            )

            coVerify(exactly = 0) { prefsRepo.setGlobalAlarmEnabled(any()) }
        }

    @Test
    fun `SET_ALARMS and PAUSE_ALARMS update preferences when automation is enabled`() =
        runTest {
            automationEnabled.value = true
            val receiver = AutomationReceiver().apply { appPreferencesRepository = prefsRepo }

            receiver.handleAutomationIntent(
                app,
                Intent(AutomationReceiver.ACTION_SET_ALARMS).putExtra(AutomationReceiver.EXTRA_ENABLED, false),
            )
            receiver.handleAutomationIntent(
                app,
                Intent(AutomationReceiver.ACTION_PAUSE_ALARMS).putExtra(AutomationReceiver.EXTRA_HOURS, 0),
            )

            coVerify { prefsRepo.setGlobalAlarmEnabled(false) }
            coVerify { prefsRepo.setPauseUntilEpochMillis(null) }
        }
}
