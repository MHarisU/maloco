package ai

import models.ConversationMessage

/**
 * Caches converted message formats to avoid repeated map operations.
 *
 * During conversation generation, messages are repeatedly converted from
 * ConversationMessage to provider-specific formats (ChatMessage, OllamaMessage).
 * This cache avoids redundant conversion for messages that haven't changed.
 *
 * @param T The target message format type (e.g., ChatMessage, OllamaMessage)
 * @param converter Function to convert from ConversationMessage to target format
 */
class MessageFormatCache<T>(
    private val converter: (ConversationMessage) -> T
) {
    /**
     * Cache of converted messages by ID
     */
    private val cache = mutableMapOf<String, T>()

    /**
     * Set of message IDs from the last conversion
     */
    private var lastMessageIds: Set<String> = emptySet()

    /**
     * Convert a batch of messages, using cached conversions where possible.
     *
     * Messages are cached by ID. If the message list has changed significantly
     * (e.g., new conversation), the cache is cleared to avoid stale data.
     *
     * @param messages Messages to convert
     * @return List of converted messages in the same order
     */
    fun convertBatch(messages: List<ConversationMessage>): List<T> {
        val currentIds = messages.map { it.id }.toSet()

        // Clear cache if messages have changed significantly (new conversation context)
        // This happens when we see completely new message IDs
        if (lastMessageIds.isNotEmpty() && !currentIds.containsAll(lastMessageIds)) {
            cache.clear()
        }

        // Convert and cache each message
        messages.forEach { msg ->
            cache.getOrPut(msg.id) { converter(msg) }
        }
        lastMessageIds = currentIds

        return messages.map { cache[it.id]!! }
    }

    /**
     * Clear the cache.
     *
     * Call this when starting a new conversation or when message content
     * has been updated outside of the cache.
     */
    fun clear() {
        cache.clear()
        lastMessageIds = emptySet()
    }

    /**
     * Get the current cache size.
     */
    fun size(): Int = cache.size
}