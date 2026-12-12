package com.acctnaveen.familyaccounting.feature.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiConversationCompactorTest {
    @Test fun retainsRecentMessagesAndMovesOlderTurnsIntoHandover() {
        val input = (1..30).map { index ->
            AiAgentMessage(if (index % 2 == 0) "assistant" else "user", "turn-$index")
        }
        val result = AiConversationCompactor.compact("previous decision", input)
        assertEquals(12, result.recentMessages.size)
        assertEquals("turn-19", result.recentMessages.first().content)
        assertEquals("turn-30", result.recentMessages.last().content)
        assertTrue(result.summary.contains("previous decision"))
        assertTrue(result.summary.contains("turn-1"))
        assertTrue(!result.summary.contains("turn-30"))
    }

    @Test fun keepsSmallConversationWithoutChangingItsOrder() {
        val input = listOf(AiAgentMessage("user", "hello"), AiAgentMessage("assistant", "hi"))
        val result = AiConversationCompactor.compact("context", input)
        assertEquals(input, result.recentMessages)
        assertEquals("context", result.summary)
    }

    @Test fun boundsSummaryLength() {
        val input = (1..40).map { AiAgentMessage("user", "x".repeat(500)) }
        val result = AiConversationCompactor.compact("y".repeat(9_000), input, maxSummaryChars = 2_000)
        assertEquals(2_000, result.summary.length)
    }
}
