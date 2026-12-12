package com.acctnaveen.familyaccounting.feature.ai

data class AiConversationWindow(
    val summary: String,
    val recentMessages: List<AiAgentMessage>
)

/**
 * Bounds the transcript sent to the gateway. The handover is an extractive
 * continuity note, not a model-generated summary; it never changes accounting data.
 */
object AiConversationCompactor {
    fun compact(
        priorSummary: String,
        messages: List<AiAgentMessage>,
        maxMessages: Int = 24,
        keepRecent: Int = 12,
        maxSummaryChars: Int = 8_000
    ): AiConversationWindow {
        require(maxMessages > 0)
        require(keepRecent in 1..maxMessages)
        require(maxSummaryChars > 0)
        if (messages.size <= maxMessages) {
            return AiConversationWindow(priorSummary.takeLast(maxSummaryChars), messages.toList())
        }
        val splitAt = messages.size - keepRecent
        val older = messages.take(splitAt)
        val extracted = older.joinToString("\n") { item ->
            "${item.role}: ${item.content.replace("\n", " ").take(600)}"
        }
        val combined = listOf(priorSummary, extracted).filter { it.isNotBlank() }.joinToString("\n")
        return AiConversationWindow(
            summary = combined.takeLast(maxSummaryChars),
            recentMessages = messages.takeLast(keepRecent)
        )
    }
}
