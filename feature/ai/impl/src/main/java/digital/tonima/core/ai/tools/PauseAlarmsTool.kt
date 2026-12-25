package digital.tonima.core.ai.tools

import digital.tonima.core.ai.AITool
import digital.tonima.core.ai.RiskLevel
import digital.tonima.core.viewmodel.AiIntent
import digital.tonima.kairos.core.navigation.BaseIntent
import javax.inject.Inject

/** **MODERATE** tool — pauses every alarm for a number of hours (vacation / sick day / focus). */
class PauseAlarmsTool
    @Inject
    constructor() : AITool {
        override val name: String = "pause_alarms"

        override val description: String =
            "Pauses all event alarms for a number of hours, then they resume by themselves. " +
                "Use it when the user is on vacation, sick or says 'don't wake me for X hours'. " +
                "Pass hours = 0 to resume the alarms right away."

        override val riskLevel: RiskLevel = RiskLevel.MODERATE

        override val parametersSchema: Map<String, Any> =
            mapOf(
                "type" to "object",
                "properties" to
                    mapOf(
                        "hours" to
                            mapOf(
                                "type" to "integer",
                                "description" to "How many hours to pause the alarms; 0 resumes them",
                            ),
                    ),
                "required" to listOf("hours"),
            )

        override fun parseArguments(args: Map<String, Any?>): BaseIntent? {
            val hours = (args["hours"] as? Number)?.toInt() ?: return null
            return if (hours in 0..MAX_PAUSE_HOURS) AiIntent.PauseAlarms(hours) else null
        }

        companion object {
            const val MAX_PAUSE_HOURS = 24 * 30
        }
    }
