package digital.tonima.core.ai.tools

import digital.tonima.core.ai.AITool
import digital.tonima.core.ai.RiskLevel
import digital.tonima.core.viewmodel.AiIntent
import digital.tonima.kairos.core.navigation.BaseIntent
import javax.inject.Inject

/** **MODERATE** tool — adds an item to the offline pre-event checklist of an event. */
class AddChecklistItemTool
    @Inject
    constructor() : AITool {
        override val name: String = "add_checklist_item"

        override val description: String =
            "Adds an item to the pre-event checklist of an event (things to bring or do before it). " +
                "Use it when the user asks to remember to take or prepare something for an event."

        override val riskLevel: RiskLevel = RiskLevel.MODERATE

        override val parametersSchema: Map<String, Any> =
            mapOf(
                "type" to "object",
                "properties" to
                    mapOf(
                        "event_id" to
                            mapOf(
                                "type" to "string",
                                "description" to "The unique ID of the event (the number in [id=...])",
                            ),
                        "text" to
                            mapOf(
                                "type" to "string",
                                "description" to "The checklist item, e.g. 'Bring the signed contract'",
                            ),
                    ),
                "required" to listOf("event_id", "text"),
            )

        override fun parseArguments(args: Map<String, Any?>): BaseIntent? {
            val eventId = args["event_id"]?.toString()?.trim()?.takeIf { it.toLongOrNull() != null } ?: return null
            val text = args["text"]?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return AiIntent.AddChecklistItem(eventId, text)
        }
    }
