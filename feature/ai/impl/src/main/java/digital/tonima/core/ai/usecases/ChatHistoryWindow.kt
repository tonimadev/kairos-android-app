package digital.tonima.core.ai.usecases

import digital.tonima.core.ai.model.ChatMessage

/**
 * Caps how much of a conversation is sent to the model on each turn, so latency and token cost
 * stay flat in long chats. The window always starts at a user text turn: cutting in the middle of
 * a tool round-trip would leave a FunctionResponse without its FunctionCall, which Gemini rejects.
 */
internal object ChatHistoryWindow {
    const val MAX_MESSAGES = 30

    fun apply(
        history: List<ChatMessage>,
        max: Int = MAX_MESSAGES,
    ): List<ChatMessage> {
        if (history.size <= max) return history
        val tail = history.takeLast(max)
        val firstUserTurn = tail.indexOfFirst { it is ChatMessage.Text && it.role == ChatMessage.Role.USER }
        return if (firstUserTurn == -1) tail else tail.drop(firstUserTurn)
    }
}
