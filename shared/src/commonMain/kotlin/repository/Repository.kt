package repository

import ai.ConversationMemory
import com.squareup.sqldelight.runtime.coroutines.asFlow
import com.squareup.sqldelight.runtime.coroutines.mapToList
import database.Conversations
import database.MalocoDatabase
import database.Messages
import database.DatabaseDriverFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import models.AssistantMessage
import models.Conversation
import models.ConversationId
import models.ConversationMessage
import models.MessageRole
import models.SystemMessage
import models.UserMessage
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Interface for conversation repository operations.
 *
 * Allows for easier testing and alternative implementations.
 */
interface IConversationRepository {
    suspend fun createConversation(title: String, systemPrompt: String?): Conversation
    fun getConversations(): Flow<List<Conversation>>
    suspend fun getConversationById(id: ConversationId): Conversation?
    suspend fun getMessages(conversationId: String): List<ConversationMessage>
    suspend fun insertMessage(conversationId: ConversationId, message: ConversationMessage)
    suspend fun updateMessage(messageId: String, content: String, isComplete: Boolean)
    suspend fun deleteConversation(id: ConversationId)
    suspend fun deleteMessage(messageId: String)
    suspend fun loadConversationMemory(conversationId: ConversationId, maxMessages: Int): ConversationMemory?
    suspend fun saveConversationMemory(conversationId: ConversationId, memory: ConversationMemory)
    suspend fun countMessages(conversationId: ConversationId): Long
}

/**
 * Repository for managing conversation persistence.
 *
 * Provides CRUD operations for conversations and messages,
 * integrating with ConversationMemory for runtime chat management.
 */
class ConversationRepository(
    private val database: MalocoDatabase,
    private val clock: Clock = Clock.System
) : IConversationRepository {

    /**
     * Create a new conversation with an optional system prompt.
     *
     * @param title The title for the conversation
     * @param systemPrompt Optional system prompt for AI behavior
     * @return The created Conversation entity
     */
    @OptIn(ExperimentalUuidApi::class)
    override suspend fun createConversation(
        title: String,
        systemPrompt: String?
    ): Conversation {
        val id = Uuid.random().toString()
        val now = clock.now()
        val epochMillis = now.toEpochMilliseconds()

        database.malocoQueries.insertConversation(
            id = id,
            title = title,
            createdAt = epochMillis,
            updatedAt = epochMillis
        )

        // Add system message if provided
        if (systemPrompt != null) {
            val systemMessageId = Uuid.random().toString()
            database.malocoQueries.insertMessage(
                id = systemMessageId,
                conversationId = id,
                role = MessageRole.SYSTEM.name,
                content = systemPrompt,
                timestamp = epochMillis,
                isComplete = 1L
            )
        }

        return Conversation(
            id = ConversationId(id),
            title = title,
            messages = if (systemPrompt != null) {
                listOf(SystemMessage(
                    id = "system-$id",
                    content = systemPrompt,
                    timestamp = now
                ))
            } else {
                emptyList()
            },
            createdAt = now,
            updatedAt = now
        )
    }

    /**
     * Get all conversations ordered by last updated.
     *
     * @return Flow of conversation list
     */
    override fun getConversations(): Flow<List<Conversation>> {
        return database.malocoQueries.getAllConversations()
            .asFlow()
            .mapToList()
            .map { conversationList ->
                conversationList.map { mapToConversation(it) }
            }
    }

    /**
     * Get a conversation by ID.
     *
     * @param id The conversation ID
     * @return The conversation or null if not found
     */
    override suspend fun getConversationById(id: ConversationId): Conversation? {
        val conversation = database.malocoQueries
            .getConversationById(id.value)
            .executeAsOneOrNull()
            ?: return null

        val messages = getMessages(id.value)
        return mapToConversation(conversation, messages)
    }

    /**
     * Get all messages for a conversation.
     *
     * @param conversationId The conversation ID
     * @return List of messages ordered by timestamp
     */
    override suspend fun getMessages(conversationId: String): List<ConversationMessage> {
        return database.malocoQueries
            .getMessagesByConversation(conversationId)
            .executeAsList()
            .map { mapToMessage(it) }
    }

    /**
     * Insert a message into a conversation.
     *
     * @param conversationId The conversation ID
     * @param message The message to insert
     */
    override suspend fun insertMessage(
        conversationId: ConversationId,
        message: ConversationMessage
    ) {
        val isComplete = if (message is AssistantMessage) {
            if (message.isComplete) 1L else 0L
        } else {
            1L
        }

        database.malocoQueries.insertMessage(
            id = message.id,
            conversationId = conversationId.value,
            role = message.role.name,
            content = message.content,
            timestamp = message.timestamp.toEpochMilliseconds(),
            isComplete = isComplete
        )

        // Update conversation timestamp
        database.malocoQueries.updateConversationTimestamp(
            updatedAt = clock.now().toEpochMilliseconds(),
            id = conversationId.value
        )
    }

    /**
     * Update an existing message (for streaming updates).
     *
     * @param messageId The message ID
     * @param content The new content
     * @param isComplete Whether the message is complete
     */
    override suspend fun updateMessage(
        messageId: String,
        content: String,
        isComplete: Boolean
    ) {
        database.malocoQueries.updateMessageContent(
            content = content,
            isComplete = if (isComplete) 1L else 0L,
            id = messageId
        )
    }

    /**
     * Delete a conversation and all its messages.
     *
     * @param id The conversation ID
     */
    override suspend fun deleteConversation(id: ConversationId) {
        database.malocoQueries.deleteConversation(id.value)
    }

    /**
     * Delete a specific message from a conversation.
     *
     * @param messageId The message ID
     */
    override suspend fun deleteMessage(messageId: String) {
        database.malocoQueries.deleteMessage(messageId)
    }

    /**
     * Load a ConversationMemory from persisted conversation data.
     *
     * @param conversationId The conversation ID to load
     * @param maxMessages Maximum messages to load (0 for all)
     * @return ConversationMemory instance or null if conversation not found
     */
    override suspend fun loadConversationMemory(
        conversationId: ConversationId,
        maxMessages: Int
    ): ConversationMemory? {
        val conversation = getConversationById(conversationId) ?: return null

        val memory = ConversationMemory(
            maxMessages = if (maxMessages > 0) maxMessages else ConversationMemory.DEFAULT_MAX_MESSAGES,
            systemPrompt = conversation.messages
                .filterIsInstance<SystemMessage>()
                .firstOrNull()?.content
        )

        conversation.messages
            .filter { it !is SystemMessage }
            .forEach { memory.addMessage(it) }

        return memory
    }

    /**
     * Save a ConversationMemory to the database.
     *
     * @param conversationId The conversation ID
     * @param memory The memory to save
     */
    override suspend fun saveConversationMemory(
        conversationId: ConversationId,
        memory: ConversationMemory
    ) {
        // Delete existing messages first
        database.malocoQueries.deleteMessagesByConversation(conversationId.value)

        // Insert all messages
        memory.messages.forEach { message ->
            insertMessage(conversationId, message)
        }
    }

    /**
     * Count messages in a conversation.
     *
     * @param conversationId The conversation ID
     * @return Number of messages
     */
    override suspend fun countMessages(conversationId: ConversationId): Long {
        return database.malocoQueries
            .countMessagesByConversation(conversationId.value)
            .executeAsOne()
    }

    // Mapping functions

    private fun mapToConversation(
        dbConversation: Conversations,
        messages: List<ConversationMessage> = emptyList()
    ): Conversation {
        return Conversation(
            id = ConversationId(dbConversation.id),
            title = dbConversation.title,
            messages = messages,
            createdAt = Instant.fromEpochMilliseconds(dbConversation.createdAt),
            updatedAt = Instant.fromEpochMilliseconds(dbConversation.updatedAt)
        )
    }

    private fun mapToMessage(dbMessage: Messages): ConversationMessage {
        val timestamp = Instant.fromEpochMilliseconds(dbMessage.timestamp)
        val isComplete = dbMessage.isComplete == 1L

        return when (MessageRole.valueOf(dbMessage.role)) {
            MessageRole.USER -> UserMessage(
                id = dbMessage.id,
                content = dbMessage.content,
                timestamp = timestamp
            )
            MessageRole.ASSISTANT -> AssistantMessage(
                id = dbMessage.id,
                content = dbMessage.content,
                timestamp = timestamp,
                isComplete = isComplete
            )
            MessageRole.SYSTEM -> SystemMessage(
                id = dbMessage.id,
                content = dbMessage.content,
                timestamp = timestamp
            )
        }
    }
}

/**
 * Factory for creating ConversationRepository instances.
 *
 * @param driverFactory Platform-specific database driver factory
 */
class ConversationRepositoryFactory(
    private val driverFactory: DatabaseDriverFactory
) {
    private val database: MalocoDatabase by lazy {
        MalocoDatabase(driverFactory.createDriver())
    }

    /**
     * Create a new ConversationRepository instance.
     */
    fun create(): ConversationRepository {
        return ConversationRepository(database)
    }
}