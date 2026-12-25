package digital.tonima.core.ai.tools

import digital.tonima.core.ai.RiskLevel
import digital.tonima.core.viewmodel.AiIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhaseAiNewToolsTest {
    private val pauseTool = PauseAlarmsTool()
    private val checklistTool = AddChecklistItemTool()

    @Test
    fun `PauseAlarmsTool validates bounds and returns PauseAlarms intent`() {
        assertEquals(RiskLevel.MODERATE, pauseTool.riskLevel)
        assertEquals(AiIntent.PauseAlarms(0), pauseTool.parseArguments(mapOf("hours" to 0)))
        assertEquals(AiIntent.PauseAlarms(48), pauseTool.parseArguments(mapOf("hours" to 48L)))
        assertNull(pauseTool.parseArguments(mapOf("hours" to -1)))
        assertNull(pauseTool.parseArguments(mapOf("hours" to PauseAlarmsTool.MAX_PAUSE_HOURS + 1)))
        assertNull(pauseTool.parseArguments(emptyMap()))
    }

    @Test
    fun `AddChecklistItemTool validates numeric event_id and non-blank text`() {
        assertEquals(RiskLevel.MODERATE, checklistTool.riskLevel)
        assertEquals(
            AiIntent.AddChecklistItem("42", "Bring charger"),
            checklistTool.parseArguments(mapOf("event_id" to " 42 ", "text" to " Bring charger ")),
        )
        assertNull(checklistTool.parseArguments(mapOf("event_id" to "abc", "text" to "Passport")))
        assertNull(checklistTool.parseArguments(mapOf("event_id" to "42", "text" to "   ")))
    }
}
