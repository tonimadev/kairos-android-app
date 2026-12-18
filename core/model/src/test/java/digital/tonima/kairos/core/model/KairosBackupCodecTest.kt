package digital.tonima.kairos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KairosBackupCodecTest {
    @Test
    fun `encode and decode round-trips payload and rejects invalid inputs`() {
        val payload =
            KairosBackupPayload(
                exportedAtEpochMillis = 1_700_000_000_000L,
                alarmOffsetMinutes = 15L,
                isLiveCountdownEnabled = true,
                isMeetingEndGuardEnabled = true,
                meetingEndGuardMinutes = 5,
                alarmRules =
                    listOf(
                        AlarmRule(
                            id = "r1",
                            name = "Skip",
                            titleContains = "standup",
                            action = AlarmRuleAction.SKIP_ALARM,
                        ),
                    ),
                checklists = listOf(ChecklistItem(id = 1L, eventId = 10L, text = "Passport", isChecked = true)),
            )

        val encoded = KairosBackupCodec.encode(payload)
        val decoded = KairosBackupCodec.decode(encoded)

        assertTrue(decoded.isSuccess)
        assertEquals(payload, decoded.getOrThrow())
        assertTrue(KairosBackupCodec.decode("").isFailure)
        assertTrue(KairosBackupCodec.decode("not json").isFailure)
        assertTrue(
            KairosBackupCodec.decode("""{"schemaVersion":99,"exportedAtEpochMillis":1}""").isFailure,
        )
    }
}
