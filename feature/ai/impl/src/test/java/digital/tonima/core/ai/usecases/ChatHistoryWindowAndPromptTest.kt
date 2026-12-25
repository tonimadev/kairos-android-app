package digital.tonima.core.ai.usecases

import digital.tonima.core.ai.model.ChatMessage
import digital.tonima.kairos.core.model.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class ChatHistoryWindowAndPromptTest {
    @Test
    fun `ChatHistoryWindow keeps short history untouched and starts trimmed tail on USER Text`() {
        val short = listOf(ChatMessage.Text(ChatMessage.Role.USER, "hi"))
        assertEquals(short, ChatHistoryWindow.apply(short, max = 5))

        val long =
            listOf(
                ChatMessage.Text(ChatMessage.Role.USER, "q1"),
                ChatMessage.FunctionCall("search_events", emptyMap()),
                ChatMessage.FunctionResponse("search_events", emptyMap()),
                ChatMessage.Text(ChatMessage.Role.ASSISTANT, "a1"),
                ChatMessage.Text(ChatMessage.Role.USER, "q2"),
                ChatMessage.Text(ChatMessage.Role.ASSISTANT, "a2"),
            )
        // takeLast(4) would start at FunctionResponse; window must advance to USER Text("q2")
        val trimmed = ChatHistoryWindow.apply(long, max = 4)
        assertEquals(
            listOf(
                ChatMessage.Text(ChatMessage.Role.USER, "q2"),
                ChatMessage.Text(ChatMessage.Role.ASSISTANT, "a2"),
            ),
            trimmed,
        )
    }

    @Test
    fun `EventPromptFormatter formats endTime, location, category, and untrusted wrapper`() {
        val formatter = DateTimeFormatter.ofPattern("HH:mm")
        val event =
            Event(
                id = 7L,
                title = "Planning",
                startTime = 1_710_000_000_000L, // 16:00 UTC
                endTime = 1_710_003_600_000L, // 17:00 UTC
                location = "Room B",
                category = "Work",
            )

        val line = EventPromptFormatter.line(event, ZoneOffset.UTC, formatter, "All day", id = true)
        assertEquals("- [id=7] 16:00-17:00: Planning @ Room B [Work]", line)

        val wrapped = EventPromptFormatter.wrapUntrusted(line)
        assertTrue(wrapped.startsWith("<calendar_events "))
        assertTrue(wrapped.endsWith("</calendar_events>"))
    }
}
