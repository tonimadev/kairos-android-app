package digital.tonima.kairos.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseModeUtilsTest {
    @Test
    fun `isAlarmPausedAt returns true only before pauseUntilEpochMillis`() {
        assertFalse(isAlarmPausedAt(null, 1_000L))
        assertTrue(isAlarmPausedAt(2_000L, 1_999L))
        assertFalse(isAlarmPausedAt(2_000L, 2_000L))
        assertFalse(isAlarmPausedAt(2_000L, 2_500L))
    }
}
