package ai

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import models.AssistantMessage
import models.ConversationMessage
import models.SystemMessage
import models.UserMessage
import kotlin.test.Test
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Unit tests for ConversationMemory class
 */
class ConversationMemoryTest {

    private lateinit var memory: ConversationMemory
    private val testClock = TestClock()

    @BeforeTest
    fun setup() {
        memory = ConversationMemory(
            maxMessages = 5,
            systemPrompt = "You are a helpful assistant.",
            clock = testClock
        )
    }

    @Test
    fun testInitialState() {
        assertEquals(0, memory.messageCount)
        assertTrue(memory.messages.isEmpty())
        assertNull(memory.lastMessage())
        assertFalse(memory.hasUserMessages())
        assertFalse(memory.hasAssistantMessages())
    }

    @Test
    fun testSystemMessageIncluded() {
        val contextMessages = memory.contextMessages
        assertEquals(1, contextMessages.size)
        assertIs<SystemMessage>(contextMessages[0])
        assertEquals("You are a helpful assistant.", contextMessages[0].content)
    }

    @Test
    fun testAddUserMessage() {
        memory.addUserMessage("Hello!")

        assertEquals(1, memory.messageCount)
        assertTrue(memory.hasUserMessages())
        assertFalse(memory.hasAssistantMessages())

        val lastMessage = memory.lastMessage()
        assertIs<UserMessage>(lastMessage)
        assertEquals("Hello!", lastMessage?.content)
    }

    @Test
    fun testAddAssistantMessage() {
        memory.addAssistantMessage("Hi there!")

        assertEquals(1, memory.messageCount)
        assertFalse(memory.hasUserMessages())
        assertTrue(memory.hasAssistantMessages())

        val lastMessage = memory.lastMessage()
        assertIs<AssistantMessage>(lastMessage)
        assertEquals("Hi there!", lastMessage?.content)
        assertTrue((lastMessage as? AssistantMessage)?.isComplete == true)
    }

    @Test
    fun testAddMessageEnforcesLimit() {
        // Add 7 messages with limit of 5
        repeat(7) { index ->
            memory.addUserMessage("Message $index")
        }

        // Should only keep last 5
        assertEquals(5, memory.messageCount)
        assertEquals("Message 2", memory.messages.first().content)
        assertEquals("Message 6", memory.messages.last().content)
    }

    @Test
    fun testConversationFlow() {
        // Simulate a typical conversation
        memory.addUserMessage("What is Kotlin?")
        memory.addAssistantMessage("Kotlin is a modern programming language.")

        assertEquals(2, memory.messageCount)

        val contextMessages = memory.contextMessages
        assertEquals(3, contextMessages.size) // system + 2 messages

        // Verify order
        assertIs<SystemMessage>(contextMessages[0])
        assertIs<UserMessage>(contextMessages[1])
        assertIs<AssistantMessage>(contextMessages[2])
    }

    @Test
    fun testUpdateAssistantMessage() {
        memory.addAssistantMessage("Initial content", isComplete = false)

        val message = memory.messages.first() as AssistantMessage
        assertFalse(message.isComplete)

        // Update the message
        val updated = memory.updateAssistantMessage(
            id = message.id,
            content = "Updated content",
            isComplete = true
        )

        assertTrue(updated)
        val updatedMessage = memory.messages.first() as AssistantMessage
        assertEquals("Updated content", updatedMessage.content)
        assertTrue(updatedMessage.isComplete)
    }

    @Test
    fun testUpdateNonExistentMessage() {
        memory.addUserMessage("Hello")

        val updated = memory.updateAssistantMessage(
            id = "non-existent-id",
            content = "New content",
            isComplete = true
        )

        assertFalse(updated)
    }

    @Test
    fun testRemoveMessage() {
        memory.addUserMessage("Message 1")
        memory.addUserMessage("Message 2")
        memory.addUserMessage("Message 3")

        val toRemove = memory.messages[1]
        val removed = memory.removeMessage(toRemove.id)

        assertTrue(removed)
        assertEquals(2, memory.messageCount)
        assertFalse(memory.messages.any { it.id == toRemove.id })
    }

    @Test
    fun testRemoveNonExistentMessage() {
        memory.addUserMessage("Hello")

        val removed = memory.removeMessage("non-existent-id")

        assertFalse(removed)
        assertEquals(1, memory.messageCount)
    }

    @Test
    fun testClear() {
        memory.addUserMessage("Message 1")
        memory.addAssistantMessage("Message 2")
        memory.addUserMessage("Message 3")

        memory.clear()

        assertEquals(0, memory.messageCount)
        assertTrue(memory.messages.isEmpty())
        // System message should still be in context
        assertEquals(1, memory.contextMessages.size)
    }

    @Test
    fun testGetLastMessages() {
        repeat(10) { index ->
            memory.addUserMessage("Message $index")
        }

        val last3 = memory.getLastMessages(3)
        assertEquals(3, last3.size)
        assertEquals("Message 7", last3[0].content)
        assertEquals("Message 9", last3[2].content)
    }

    @Test
    fun testGetMessageById() {
        val msg1 = memory.addUserMessage("First")
        memory.addUserMessage("Second")

        val found = memory.getMessageById(msg1.id)
        assertEquals("First", found?.content)
        assertIs<UserMessage>(found)
    }

    @Test
    fun testGetMessageByIdNotFound() {
        memory.addUserMessage("Hello")

        val found = memory.getMessageById("non-existent-id")
        assertNull(found)
    }

    @Test
    fun testNoSystemPrompt() {
        val noSystemMemory = ConversationMemory(
            maxMessages = 10,
            systemPrompt = null,
            clock = testClock
        )

        assertNull(noSystemMemory.systemMessage)
        assertTrue(noSystemMemory.contextMessages.isEmpty())
    }

    @Test
    fun testTimestampOrdering() {
        testClock.setCurrentTime(Instant.parse("2024-01-01T10:00:00Z"))
        memory.addUserMessage("First")

        testClock.setCurrentTime(Instant.parse("2024-01-01T10:00:01Z"))
        memory.addAssistantMessage("Second")

        testClock.setCurrentTime(Instant.parse("2024-01-01T10:00:02Z"))
        memory.addUserMessage("Third")

        val messages = memory.messages
        assertEquals(3, messages.size)
        assertTrue(messages[0].timestamp < messages[1].timestamp)
        assertTrue(messages[1].timestamp < messages[2].timestamp)
    }
}

/**
 * Test clock implementation for controlling timestamps in tests
 */
class TestClock : Clock {
    private var currentTime: Instant = Instant.DISTANT_PAST

    fun setCurrentTime(time: Instant) {
        currentTime = time
    }

    override fun now(): Instant = currentTime
}