package digital.tonima.kairos.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class AlarmRuleAction {
    SKIP_ALARM,
    OVERRIDE_OFFSET,
    VIBRATE_ONLY,
    FORCE_RING,
    REQUIRE_CHALLENGE,
}

@Serializable
data class AlarmRule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val titleContains: String? = null,
    val locationContains: String? = null,
    val calendarId: Long? = null,
    val action: AlarmRuleAction = AlarmRuleAction.OVERRIDE_OFFSET,
    val offsetMinutes: Long? = null,
    val challengeType: AlarmChallengeType? = null,
)

data class RuleEvaluationResult(
    val skipAlarm: Boolean = false,
    val overrideOffsetMinutes: Long? = null,
    val forceVibrateOnly: Boolean = false,
    val forceRing: Boolean = false,
    val requiredChallenge: AlarmChallengeType? = null,
    val matchedRuleIds: List<String> = emptyList(),
)

object AlarmRuleEvaluator {
    fun evaluate(
        event: Event,
        rules: List<AlarmRule>,
        eventCalendarId: Long? = null,
    ): RuleEvaluationResult {
        var skipAlarm = false
        var overrideOffsetMinutes: Long? = null
        var forceVibrateOnly = false
        var forceRing = false
        var requiredChallenge: AlarmChallengeType? = null
        val matchedIds = mutableListOf<String>()

        for (rule in rules) {
            if (!rule.enabled || !matchesRule(event, rule, eventCalendarId)) continue
            matchedIds.add(rule.id)
            when (rule.action) {
                AlarmRuleAction.SKIP_ALARM -> skipAlarm = true
                AlarmRuleAction.OVERRIDE_OFFSET ->
                    if (overrideOffsetMinutes == null && rule.offsetMinutes != null) {
                        overrideOffsetMinutes = rule.offsetMinutes
                    }
                AlarmRuleAction.VIBRATE_ONLY -> {
                    forceVibrateOnly = true
                    forceRing = false
                }
                AlarmRuleAction.FORCE_RING -> {
                    forceRing = true
                    forceVibrateOnly = false
                }
                AlarmRuleAction.REQUIRE_CHALLENGE ->
                    if (requiredChallenge == null && rule.challengeType != null) {
                        requiredChallenge = rule.challengeType
                    }
            }
        }

        return RuleEvaluationResult(
            skipAlarm = skipAlarm,
            overrideOffsetMinutes = overrideOffsetMinutes,
            forceVibrateOnly = forceVibrateOnly,
            forceRing = forceRing,
            requiredChallenge = requiredChallenge,
            matchedRuleIds = matchedIds,
        )
    }

    private fun matchesRule(
        event: Event,
        rule: AlarmRule,
        eventCalendarId: Long?,
    ): Boolean {
        val hasCondition =
            !rule.titleContains.isNullOrBlank() ||
                !rule.locationContains.isNullOrBlank() ||
                rule.calendarId != null
        if (!hasCondition) return false

        val calendarMatches = rule.calendarId == null || rule.calendarId == eventCalendarId
        val titleMatches = matchesKeywords(event.title, rule.titleContains)
        val locationMatches = matchesKeywords(event.location.orEmpty(), rule.locationContains)

        return calendarMatches && titleMatches && locationMatches
    }

    private fun matchesKeywords(
        text: String,
        keywordsRaw: String?,
    ): Boolean {
        if (keywordsRaw.isNullOrBlank()) return true
        val keywords =
            keywordsRaw
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        if (keywords.isEmpty()) return true
        return keywords.any { keyword -> text.contains(keyword, ignoreCase = true) }
    }
}

object AlarmRuleCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeList(rules: List<AlarmRule>): String = json.encodeToString(rules)

    fun decodeList(raw: String?): List<AlarmRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<AlarmRule>>(raw)
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }

    fun encodeLongList(values: List<Long>): String = json.encodeToString(values)

    fun decodeLongList(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<Long>>(raw)
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }
}
