package digital.tonima.kairos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmRuleEvaluatorTest {
    private val sampleEvent =
        Event(
            id = 1L,
            title = "Daily Standup Meeting",
            startTime = 1_000_000L,
            location = "Room 42 / Zoom",
        )

    @Test
    fun `disabled rules are ignored`() {
        val rules =
            listOf(
                AlarmRule(
                    id = "1",
                    name = "Skip standup",
                    enabled = false,
                    titleContains = "standup",
                    action = AlarmRuleAction.SKIP_ALARM,
                ),
            )
        val result = AlarmRuleEvaluator.evaluate(sampleEvent, rules)
        assertFalse(result.skipAlarm)
        assertTrue(result.matchedRuleIds.isEmpty())
    }

    @Test
    fun `comma-separated keywords match case-insensitively`() {
        val rules =
            listOf(
                AlarmRule(
                    id = "r1",
                    name = "Commute offset",
                    titleContains = "flight, standup",
                    action = AlarmRuleAction.OVERRIDE_OFFSET,
                    offsetMinutes = 30L,
                ),
                AlarmRule(
                    id = "r2",
                    name = "Room vibrate",
                    locationContains = "zoom",
                    action = AlarmRuleAction.VIBRATE_ONLY,
                ),
            )
        val result = AlarmRuleEvaluator.evaluate(sampleEvent, rules)
        assertEquals(30L, result.overrideOffsetMinutes)
        assertTrue(result.forceVibrateOnly)
        assertFalse(result.forceRing)
        assertEquals(listOf("r1", "r2"), result.matchedRuleIds)
    }

    @Test
    fun `rule without any condition never matches`() {
        val rules =
            listOf(
                AlarmRule(
                    id = "empty",
                    name = "Empty",
                    action = AlarmRuleAction.SKIP_ALARM,
                ),
            )
        val result = AlarmRuleEvaluator.evaluate(sampleEvent, rules)
        assertFalse(result.skipAlarm)
    }

    @Test
    fun `calendarId filter requires matching calendar`() {
        val rules =
            listOf(
                AlarmRule(
                    id = "cal",
                    name = "Work calendar",
                    calendarId = 5L,
                    action = AlarmRuleAction.REQUIRE_CHALLENGE,
                    challengeType = AlarmChallengeType.MATH,
                ),
            )
        assertNull(AlarmRuleEvaluator.evaluate(sampleEvent, rules, eventCalendarId = 2L).requiredChallenge)
        assertEquals(
            AlarmChallengeType.MATH,
            AlarmRuleEvaluator.evaluate(sampleEvent, rules, eventCalendarId = 5L).requiredChallenge,
        )
    }

    @Test
    fun `AlarmRuleCodec round-trips rules and long lists safely`() {
        val rules =
            listOf(
                AlarmRule(
                    id = "a",
                    name = "Focus",
                    titleContains = "deep",
                    action = AlarmRuleAction.SKIP_ALARM,
                ),
            )
        assertEquals(rules, AlarmRuleCodec.decodeList(AlarmRuleCodec.encodeList(rules)))
        assertEquals(emptyList<AlarmRule>(), AlarmRuleCodec.decodeList("{invalid"))
        assertEquals(listOf(60L, 15L), AlarmRuleCodec.decodeLongList(AlarmRuleCodec.encodeLongList(listOf(60L, 15L))))
        assertEquals(emptyList<Long>(), AlarmRuleCodec.decodeLongList("not-json"))
    }
}
