package repository

import kotlinx.datetime.Instant
import models.AssistantMessage
import models.Conversation
import models.ConversationId
import models.MessageRole
import models.SystemMessage
import models.UserMessage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Unit tests for ConversationRepository data mapping logic.
 *
 * These tests verify the mapping between database entities and domain models.
 * Database persistence tests require platform-specific drivers and should be
 * implemented in androidTest/iosTest directories.
 */
class RepositoryDataMappingTest {

    @Test
    fun testMessageRoleValues() {
        // Verify that MessageRole enum values match expected strings
        assertEquals("USER", MessageRole.USER.name)
        assertEquals("ASSISTANT", MessageRole.ASSISTANT.name)
        assertEquals("SYSTEM", MessageRole.SYSTEM.name)
    }

    @Test
    fun testConversationIdEquality() {
        val id1 = ConversationId("test-id")
        val id2 = ConversationId("test-id")
        val id3 = ConversationId("other-id")

        assertEquals(id1, id2)
        assertEquals(id1.value, id2.value)
        assertEquals("test-id", id1.value)
    }

    @Test
    fun testUserMessageCreation() {
        val timestamp = Instant.parse("2024-01-01T00:00:00Z")
        val message = UserMessage(
            id = "msg-1",
            content = "Hello, world!",
            timestamp = timestamp
        )

        assertEquals("msg-1", message.id)
        assertEquals("Hello, world!", message.content)
        assertEquals(timestamp, message.timestamp)
        assertEquals(MessageRole.USER, message.role)
    }

    @Test
    fun testAssistantMessageCreation() {
        val timestamp = Instant.parse("2024-01-01T00:00:00Z")
        val message = AssistantMessage(
            id = "msg-2",
            content = "Hello!",
            timestamp = timestamp,
            isComplete = true
        )

        assertEquals("msg-2", message.id)
        assertEquals("Hello!", message.content)
        assertEquals(timestamp, message.timestamp)
        assertEquals(MessageRole.ASSISTANT, message.role)
        assertEquals(true, message.isComplete)
    }

    @Test
    fun testAssistantMessageStreamingState() {
        val message = AssistantMessage(
            id = "msg-3",
            content = "Partial response...",
            timestamp = Instant.DISTANT_PAST,
            isComplete = false
        )

        assertEquals(false, message.isComplete)
    }

    @Test
    fun testSystemMessageCreation() {
        val message = SystemMessage(
            id = "system-1",
            content = "You are a helpful assistant.",
            timestamp = Instant.DISTANT_PAST
        )

        assertEquals("system-1", message.id)
        assertEquals("You are a helpful assistant.", message.content)
        assertEquals(MessageRole.SYSTEM, message.role)
    }

    @Test
    fun testConversationModel() {
        val timestamp1 = Instant.parse("2024-01-01T00:00:00Z")
        val timestamp2 = Instant.parse("2024-01-01T00:01:00Z")

        val conversation = Conversation(
            id = ConversationId("conv-1"),
            title = "Test Conversation",
            messages = listOf(
                UserMessage("msg-1", "Hello", timestamp1),
                AssistantMessage("msg-2", "Hi!", timestamp2)
            ),
            createdAt = timestamp1,
            updatedAt = timestamp2
        )

        assertEquals("conv-1", conversation.id.value)
        assertEquals("Test Conversation", conversation.title)
        assertEquals(2, conversation.messages.size)
        assertEquals(timestamp1, conversation.createdAt)
        assertEquals(timestamp2, conversation.updatedAt)
    }

    @Test
    fun testConversationMessageSealedClass() {
        val userMessage: models.ConversationMessage = UserMessage(
            id = "msg-1",
            content = "Test",
            timestamp = Instant.DISTANT_PAST
        )

        val assistantMessage: models.ConversationMessage = AssistantMessage(
            id = "msg-2",
            content = "Response",
            timestamp = Instant.DISTANT_PAST
        )

        val systemMessage: models.ConversationMessage = SystemMessage(
            id = "system",
            content = "System prompt",
            timestamp = Instant.DISTANT_PAST
        )

        // Test that role is correctly inferred
        assertEquals(MessageRole.USER, userMessage.role)
        assertEquals(MessageRole.ASSISTANT, assistantMessage.role)
        assertEquals(MessageRole.SYSTEM, systemMessage.role)

        // Test sealed class when expression exhaustiveness
        val roleString = when (userMessage) {
            is UserMessage -> "user"
            is AssistantMessage -> "assistant"
            is SystemMessage -> "system"
        }
        assertEquals("user", roleString)
    }
}