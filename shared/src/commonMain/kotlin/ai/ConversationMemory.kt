package ai

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import models.AssistantMessage
import models.ConversationMessage
import models.SystemMessage
import models.UserMessage
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Manages conversation history with configurable limits and system prompts.
 *
 * Thread-safe for concurrent read access. Write operations should be
 * synchronized externally if used from multiple coroutines.
 */
class ConversationMemory(
    /**
     * Maximum number of messages to retain in history.
     * Older messages are truncated when limit is exceeded.
     */
    private val maxMessages: Int = DEFAULT_MAX_MESSAGES,

    /**
     * System prompt to prepend to all conversations.
     * Used to configure AI behavior and personality.
     */
    private val systemPrompt: String? = null,

    /**
     * Clock instance for timestamp generation (injectable for testing)
     */
    private val clock: Clock = Clock.System
) {
    /**
     * Internal message storage
     */
    private val _messages: MutableList<ConversationMessage> = mutableListOf()

    /**
     * Cached message list (invalidated on modification)
     */
    @Volatile
    private var messagesCache: List<ConversationMessage>? = null

    /**
     * Cached context messages list (invalidated on modification)
     */
    @Volatile
    private var contextCache: List<ConversationMessage>? = null

    /**
     * Read-only view of current message history (excluding system prompt)
     */
    val messages: List<ConversationMessage>
        get() = messagesCache ?: _messages.toList().also { messagesCache = it }

    /**
     * Total message count (excluding system prompt)
     */
    val messageCount: Int
        get() = _messages.size

    /**
     * System message to prepend to conversation context
     */
    val systemMessage: SystemMessage?
        get() = systemPrompt?.let {
            SystemMessage(
                id = SYSTEM_MESSAGE_ID,
                content = it,
                timestamp = Instant.DISTANT_PAST
            )
        }

    /**
     * All messages including system prompt for LLM context
     */
    val contextMessages: List<ConversationMessage>
        get() = contextCache ?: buildContextMessages().also { contextCache = it }

    /**
     * Build the context messages list.
     */
    private fun buildContextMessages(): List<ConversationMessage> {
        return listOfNotNull(systemMessage) + _messages
    }

    /**
     * Invalidate cached lists after modification.
     */
    private fun invalidateCaches() {
        messagesCache = null
        contextCache = null
    }

    companion object {
        /**
         * Default maximum message count
         */
        const val DEFAULT_MAX_MESSAGES = 100

        /**
         * ID for the system message
         */
        const val SYSTEM_MESSAGE_ID = "system-message"
    }

    /**
     * Add a user message to the conversation history.
     *
     * @param content The message content
     * @return The created UserMessage
     */
    @OptIn(ExperimentalUuidApi::class)
    fun addUserMessage(content: String): UserMessage {
        val message = UserMessage(
            id = Uuid.random().toString(),
            content = content,
            timestamp = clock.now()
        )
        addMessage(message)
        return message
    }

    /**
     * Add an assistant message to the conversation history.
     *
     * @param content The message content
     * @param isComplete Whether the response is complete
     * @return The created AssistantMessage
     */
    @OptIn(ExperimentalUuidApi::class)
    fun addAssistantMessage(content: String, isComplete: Boolean = true): AssistantMessage {
        val message = AssistantMessage(
            id = Uuid.random().toString(),
            content = content,
            timestamp = clock.now(),
            isComplete = isComplete
        )
        addMessage(message)
        return message
    }

    /**
     * Add any message to the conversation history.
     * Automatically enforces maxMessages limit by removing oldest messages.
     *
     * @param message The message to add
     */
    fun addMessage(message: ConversationMessage) {
        _messages.add(message)
        enforceMessageLimit()
        invalidateCaches()
    }

    /**
     * Update an existing assistant message (for streaming updates).
     *
     * @param id The message ID to update
     * @param content The new content
     * @param isComplete Whether streaming is complete
     * @return true if message was found and updated
     */
    fun updateAssistantMessage(
        id: String,
        content: String,
        isComplete: Boolean
    ): Boolean {
        val index = _messages.indexOfFirst { it.id == id }
        if (index == -1) return false

        val existing = _messages[index] as? AssistantMessage ?: return false
        _messages[index] = existing.copy(
            content = content,
            isComplete = isComplete
        )
        invalidateCaches()
        return true
    }

    /**
     * Remove a message by ID.
     *
     * @param id The message ID to remove
     * @return true if message was found and removed
     */
    fun removeMessage(id: String): Boolean {
        val removed = _messages.removeAll { it.id == id }
        if (removed) invalidateCaches()
        return removed
    }

    /**
     * Clear all messages from history.
     */
    fun clear() {
        _messages.clear()
        invalidateCaches()
    }

    /**
     * Get the last N messages from history.
     *
     * @param count Maximum number of messages to return
     * @return List of most recent messages
     */
    fun getLastMessages(count: Int): List<ConversationMessage> {
        return _messages.takeLast(count)
    }

    /**
     * Get message by ID.
     *
     * @param id The message ID
     * @return The message or null if not found
     */
    fun getMessageById(id: String): ConversationMessage? {
        return _messages.find { it.id == id }
    }

    /**
     * Check if conversation has any user messages.
     */
    fun hasUserMessages(): Boolean {
        return _messages.any { it is UserMessage }
    }

    /**
     * Check if conversation has any assistant messages.
     */
    fun hasAssistantMessages(): Boolean {
        return _messages.any { it is AssistantMessage }
    }

    /**
     * Get the last message in the conversation.
     */
    fun lastMessage(): ConversationMessage? {
        return _messages.lastOrNull()
    }

    /**
     * Enforce the maximum message limit by removing oldest messages.
     * Preserves system message if present.
     */
    private fun enforceMessageLimit() {
        while (_messages.size > maxMessages) {
            _messages.removeAt(0)
        }
    }
}