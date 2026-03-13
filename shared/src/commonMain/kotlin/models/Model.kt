package models

import kotlinx.datetime.Instant

/**
 * Sealed class representing different types of conversation messages.
 * Used to maintain type-safe chat history with clear role distinctions.
 */
sealed class ConversationMessage {
    abstract val id: String
    abstract val content: String
    abstract val timestamp: Instant

    /**
     * Role of the message sender in the conversation
     */
    val role: MessageRole
        get() = when (this) {
            is UserMessage -> MessageRole.USER
            is AssistantMessage -> MessageRole.ASSISTANT
            is SystemMessage -> MessageRole.SYSTEM
        }
}

/**
 * Message from the user/human in the conversation
 */
data class UserMessage(
    override val id: String,
    override val content: String,
    override val timestamp: Instant
) : ConversationMessage()

/**
 * Message from the AI assistant in the conversation
 */
data class AssistantMessage(
    override val id: String,
    override val content: String,
    override val timestamp: Instant,
    /**
     * Whether the response is complete or still being streamed
     */
    val isComplete: Boolean = true
) : ConversationMessage()

/**
 * System message to configure AI behavior
 */
data class SystemMessage(
    override val id: String,
    override val content: String,
    override val timestamp: Instant = Instant.DISTANT_PAST
) : ConversationMessage()

/**
 * Enumeration of possible message roles in a conversation
 */
enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

/**
 * Unique identifier for a conversation
 */
data class ConversationId(val value: String)

/**
 * Represents a complete conversation with metadata
 */
data class Conversation(
    val id: ConversationId,
    val title: String,
    val messages: List<ConversationMessage>,
    val createdAt: Instant,
    val updatedAt: Instant
)

/**
 * Configuration for model inference
 */
data class InferenceConfig(
    val temperature: Double = 0.7,
    val maxTokens: Int = 2048,
    val topP: Double = 0.9,
    val topK: Int = 40,
    val stopSequences: List<String> = emptyList()
)

/**
 * Model capability flags for provider detection
 */
data class ModelCapabilities(
    val supportsStreaming: Boolean = true,
    val supportsSystemPrompt: Boolean = true,
    val supportsVision: Boolean = false,
    val supportsFunctionCalling: Boolean = false
)