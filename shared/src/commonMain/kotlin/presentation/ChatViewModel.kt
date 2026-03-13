package presentation

import ai.ConversationMemory
import ai.LLMError
import ai.LLMException
import ai.ModelRouter
import ai.RoutingMode
import ai.LoadResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import models.AssistantMessage
import models.Conversation
import models.ConversationId
import models.ConversationMessage
import models.InferenceConfig
import models.UserMessage
import network.NetworkMonitor
import network.NetworkStatus
import repository.IConversationRepository
import repository.ISettingsRepository
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * UI state for the chat screen
 */
data class ChatUiState(
    /**
     * List of messages in the current conversation
     */
    val messages: List<ConversationMessage> = emptyList(),

    /**
     * Current user input text
     */
    val inputText: String = "",

    /**
     * Whether a message is being generated
     */
    val isGenerating: Boolean = false,

    /**
     * Currently streaming response (partial)
     */
    val streamingResponse: String = "",

    /**
     * Error message to display, if any
     */
    val errorMessage: String? = null,

    /**
     * Current routing mode
     */
    val routingMode: RoutingMode = RoutingMode.AUTO,

    /**
     * Network status
     */
    val networkStatus: NetworkStatus = NetworkStatus.UNKNOWN,

    /**
     * Whether the model is ready for generation
     */
    val isModelReady: Boolean = false,

    /**
     * Status message for display
     */
    val statusMessage: String = "",

    /**
     * Current active conversation ID
     */
    val activeConversationId: ConversationId? = null,

    /**
     * List of all conversations
     */
    val conversations: List<Conversation> = emptyList(),

    /**
     * Whether conversations are loading
     */
    val isLoadingConversations: Boolean = false,

    /**
     * Title of the current conversation
     */
    val conversationTitle: String = "New Chat",

    /**
     * Tokens per second for current/last generation
     */
    val tokensPerSecond: Double? = null,

    /**
     * Total tokens generated in current session
     */
    val totalTokensGenerated: Int = 0
)

/**
 * ViewModel for managing chat UI state and LLM interactions.
 *
 * Coordinates between the UI, conversation memory, repository, and model router
 * to handle message sending, streaming responses, and provider selection.
 *
 * @property modelRouter Router for selecting LLM providers
 * @property networkMonitor Network connectivity monitor
 * @property repository Conversation persistence repository
 * @property settingsRepository Settings persistence repository
 * @property clock Clock for timestamp generation
 * @param coroutineScope Coroutine scope for launching coroutines
 */
class ChatViewModel(
    private val modelRouter: ModelRouter,
    private val networkMonitor: NetworkMonitor,
    private val repository: IConversationRepository,
    private val settingsRepository: ISettingsRepository,
    private val clock: Clock = Clock.System,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    /**
     * Conversation memory for managing chat history
     */
    private var conversationMemory: ConversationMemory? = null

    /**
     * Current UI state
     */
    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    /**
     * Current generation job, if any
     */
    private var generationJob: Job? = null

    /**
     * Current streaming response text
     */
    private val _currentResponse = StringBuilder()

    /**
     * Current assistant message ID being streamed
     */
    private var currentAssistantMessageId: String? = null

    /**
     * Throttling state for UI updates
     */
    private var lastUiUpdateTime: Long = 0L
    private var pendingTokenCount: Int = 0

    /**
     * Performance metrics
     */
    private var tokensPerSecond: Double? = null
    private var totalTokensGenerated: Int = 0

    companion object {
        /**
         * Default system prompt for the AI
         */
        const val DEFAULT_SYSTEM_PROMPT = "You are a helpful, friendly AI assistant. " +
            "Provide clear, accurate, and concise responses."

        /**
         * Maximum tokens for generation
         */
        const val DEFAULT_MAX_TOKENS = 2048

        /**
         * Default temperature for generation
         */
        const val DEFAULT_TEMPERATURE = 0.7

        /**
         * Maximum messages to keep in context
         */
        const val MAX_CONTEXT_MESSAGES = 50

        /**
         * Minimum time between UI updates during streaming (milliseconds)
         */
        const val UI_UPDATE_THROTTLE_MS = 50L

        /**
         * Minimum tokens before forcing UI update
         */
        const val MIN_TOKENS_PER_UPDATE = 2
    }

    init {
        // Start monitoring network status
        networkMonitor.startMonitoring()

        // Observe network status changes
        coroutineScope.launch {
            networkMonitor.networkStatus.collect { status ->
                _uiState.value = _uiState.value.copy(
                    networkStatus = status,
                    statusMessage = modelRouter.getStatusDescription()
                )
            }
        }

        // Load conversations from database
        loadConversations()
    }

    /**
     * Initialize the model for generation.
     *
     * @param config Optional inference configuration
     */
    fun initializeModel(config: InferenceConfig = InferenceConfig(
        temperature = DEFAULT_TEMPERATURE,
        maxTokens = DEFAULT_MAX_TOKENS
    )) {
        coroutineScope.launch {
            _uiState.value = _uiState.value.copy(
                isGenerating = true,
                errorMessage = null,
                statusMessage = "Loading model..."
            )

            val result = modelRouter.loadProvider(config)

            when (result) {
                is LoadResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isGenerating = false,
                        isModelReady = true,
                        statusMessage = "Model ready: ${result.modelInfo.name}"
                    )
                }
                is LoadResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isGenerating = false,
                        isModelReady = false,
                        errorMessage = result.message,
                        statusMessage = "Failed to load model"
                    )
                }
            }
        }
    }

    /**
     * Set the routing mode for provider selection.
     * Persists the setting to the repository.
     *
     * @param mode The routing mode to use
     */
    fun setRoutingMode(mode: RoutingMode) {
        modelRouter.setRoutingMode(mode)
        _uiState.value = _uiState.value.copy(
            routingMode = mode,
            statusMessage = modelRouter.getStatusDescription()
        )
        // Persist the routing mode setting
        coroutineScope.launch {
            settingsRepository.saveRoutingMode(mode)
        }
    }

    /**
     * Update the user input text.
     *
     * @param text The new input text
     */
    fun updateInputText(text: String) {
        _uiState.value = _uiState.value.copy(inputText = text)
    }

    /**
     * Create a new conversation.
     *
     * @param title Optional title for the conversation
     * @param systemPrompt Optional system prompt
     */
    @OptIn(ExperimentalUuidApi::class)
    fun createNewConversation(
        title: String? = null,
        systemPrompt: String? = DEFAULT_SYSTEM_PROMPT
    ) {
        coroutineScope.launch {
            val conversationTitle = title ?: "New Chat"

            val conversation = repository.createConversation(
                title = conversationTitle,
                systemPrompt = systemPrompt
            )

            // Initialize conversation memory
            conversationMemory = ConversationMemory(
                maxMessages = MAX_CONTEXT_MESSAGES,
                systemPrompt = systemPrompt
            )

            _uiState.value = _uiState.value.copy(
                activeConversationId = conversation.id,
                messages = emptyList(),
                conversationTitle = conversation.title,
                errorMessage = null,
                streamingResponse = ""
            )

            // Refresh conversations list
            loadConversations()
        }
    }

    /**
     * Load an existing conversation.
     *
     * @param conversationId The conversation ID to load
     */
    fun loadConversation(conversationId: ConversationId) {
        coroutineScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoadingConversations = true,
                errorMessage = null
            )

            try {
                // Load conversation from database
                val conversation = repository.getConversationById(conversationId)
                if (conversation == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoadingConversations = false,
                        errorMessage = "Conversation not found"
                    )
                    return@launch
                }

                // Load conversation memory
                val memory = repository.loadConversationMemory(conversationId, MAX_CONTEXT_MESSAGES)
                if (memory == null) {
                    conversationMemory = ConversationMemory(
                        maxMessages = MAX_CONTEXT_MESSAGES,
                        systemPrompt = DEFAULT_SYSTEM_PROMPT
                    )
                } else {
                    conversationMemory = memory
                }

                _uiState.value = _uiState.value.copy(
                    activeConversationId = conversationId,
                    messages = conversation.messages,
                    conversationTitle = conversation.title,
                    isLoadingConversations = false
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoadingConversations = false,
                    errorMessage = "Failed to load conversation: ${e.message}"
                )
            }
        }
    }

    /**
     * Load all conversations from the database.
     */
    private fun loadConversations() {
        coroutineScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingConversations = true)

            try {
                val conversationsList = repository.getConversations().first()
                _uiState.value = _uiState.value.copy(
                    conversations = conversationsList,
                    isLoadingConversations = false
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoadingConversations = false,
                    errorMessage = "Failed to load conversations: ${e.message}"
                )
            }
        }
    }

    /**
     * Send the current message and generate a response.
     */
    @OptIn(ExperimentalUuidApi::class)
    fun sendMessage() {
        val text = _uiState.value.inputText.trim()
        if (text.isEmpty() || _uiState.value.isGenerating) return

        // Ensure we have an active conversation
        val activeId = _uiState.value.activeConversationId
        if (activeId == null) {
            // Create a new conversation if none exists
            createNewConversationAndSend(text)
            return
        }

        sendUserMessage(text, activeId)
    }

    /**
     * Create a new conversation and send the first message.
     */
    @OptIn(ExperimentalUuidApi::class)
    private fun createNewConversationAndSend(text: String) {
        coroutineScope.launch {
            // Create conversation with first message as title
            val title = text.take(50) + if (text.length > 50) "..." else ""

            val conversation = repository.createConversation(
                title = title,
                systemPrompt = DEFAULT_SYSTEM_PROMPT
            )

            // Initialize conversation memory
            conversationMemory = ConversationMemory(
                maxMessages = MAX_CONTEXT_MESSAGES,
                systemPrompt = DEFAULT_SYSTEM_PROMPT
            )

            _uiState.value = _uiState.value.copy(
                activeConversationId = conversation.id,
                conversationTitle = conversation.title
            )

            // Now send the message
            sendUserMessage(text, conversation.id)
        }
    }

    /**
     * Send a user message and generate AI response.
     */
    @OptIn(ExperimentalUuidApi::class)
    private fun sendUserMessage(text: String, conversationId: ConversationId) {
        val memory = conversationMemory ?: ConversationMemory(
            maxMessages = MAX_CONTEXT_MESSAGES,
            systemPrompt = DEFAULT_SYSTEM_PROMPT
        ).also { conversationMemory = it }

        // Add user message to memory
        val userMessage = memory.addUserMessage(text)

        // Persist user message to database
        coroutineScope.launch {
            repository.insertMessage(conversationId, userMessage)
        }

        // Clear input and start generation
        _uiState.value = _uiState.value.copy(
            inputText = "",
            isGenerating = true,
            errorMessage = null,
            messages = memory.messages
        )

        // Reset streaming response
        _currentResponse.clear()
        currentAssistantMessageId = null

        // Generate response
        generationJob = coroutineScope.launch {
            try {
                // Ensure model is loaded
                if (!modelRouter.isInitialized) {
                    modelRouter.loadProvider(InferenceConfig(
                        temperature = DEFAULT_TEMPERATURE,
                        maxTokens = DEFAULT_MAX_TOKENS
                    ))
                }

                modelRouter.generateStream(memory.contextMessages)
                    .catch { error ->
                        handleError(error)
                    }
                    .collect { token ->
                        handleToken(token, conversationId)
                    }

                // Generation complete
                handleGenerationComplete(conversationId)
            } catch (e: LLMException) {
                handleError(e)
            } catch (e: Exception) {
                handleError(e)
            }
        }
    }

    /**
     * Cancel the current generation.
     */
    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null

        val conversationId = _uiState.value.activeConversationId

        // Save partial response if any
        if (_currentResponse.isNotEmpty() && conversationId != null) {
            coroutineScope.launch {
                saveAssistantMessage(
                    conversationId = conversationId,
                    content = _currentResponse.toString(),
                    isComplete = false
                )
            }

            conversationMemory?.addAssistantMessage(
                content = _currentResponse.toString(),
                isComplete = false
            )
        }

        _uiState.value = _uiState.value.copy(
            isGenerating = false,
            streamingResponse = "",
            messages = conversationMemory?.messages ?: emptyList()
        )

        _currentResponse.clear()
        currentAssistantMessageId = null
    }

    /**
     * Clear the conversation history.
     */
    fun clearConversation() {
        conversationMemory?.clear()
        _currentResponse.clear()
        _uiState.value = _uiState.value.copy(
            messages = emptyList(),
            streamingResponse = "",
            errorMessage = null
        )
    }

    /**
     * Delete a conversation.
     *
     * @param conversationId The conversation ID to delete
     */
    fun deleteConversation(conversationId: ConversationId) {
        coroutineScope.launch {
            repository.deleteConversation(conversationId)

            // If this was the active conversation, clear it
            if (_uiState.value.activeConversationId == conversationId) {
                conversationMemory = null
                _uiState.value = _uiState.value.copy(
                    activeConversationId = null,
                    messages = emptyList(),
                    conversationTitle = "New Chat"
                )
            }

            // Refresh conversations list
            loadConversations()
        }
    }

    /**
     * Delete the current conversation.
     */
    fun deleteCurrentConversation() {
        val conversationId = _uiState.value.activeConversationId ?: return
        deleteConversation(conversationId)
    }

    /**
     * Clear any error message.
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    /**
     * Refresh conversations list.
     */
    fun refreshConversations() {
        loadConversations()
    }

    // Private helper methods

    @OptIn(ExperimentalUuidApi::class)
    private fun handleToken(token: String, conversationId: ConversationId) {
        _currentResponse.append(token)
        pendingTokenCount++

        // Create assistant message ID on first token
        if (currentAssistantMessageId == null) {
            currentAssistantMessageId = Uuid.random().toString()
        }

        // Throttle UI updates to reduce allocations during streaming
        val now = System.currentTimeMillis()
        if (now - lastUiUpdateTime >= UI_UPDATE_THROTTLE_MS ||
            pendingTokenCount >= MIN_TOKENS_PER_UPDATE) {
            _uiState.value = _uiState.value.copy(
                streamingResponse = _currentResponse.toString()
            )
            lastUiUpdateTime = now
            pendingTokenCount = 0
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private suspend fun handleGenerationComplete(conversationId: ConversationId) {
        val response = _currentResponse.toString()

        // Add assistant message to memory
        if (response.isNotEmpty()) {
            conversationMemory?.addAssistantMessage(response, isComplete = true)

            // Persist to database
            saveAssistantMessage(
                conversationId = conversationId,
                content = response,
                isComplete = true
            )
        }

        // Update UI state
        withContext(Dispatchers.Main) {
            _uiState.value = _uiState.value.copy(
                isGenerating = false,
                streamingResponse = "",
                messages = conversationMemory?.messages ?: emptyList(),
                statusMessage = modelRouter.getStatusDescription(),
                tokensPerSecond = modelRouter.getLastTokensPerSecond(),
                totalTokensGenerated = totalTokensGenerated
            )
        }

        // Reset streaming state
        _currentResponse.clear()
        currentAssistantMessageId = null
        pendingTokenCount = 0
        lastUiUpdateTime = 0L
        generationJob = null

        // Refresh conversations to update timestamps
        loadConversations()
    }

    @OptIn(ExperimentalUuidApi::class)
    private suspend fun saveAssistantMessage(
        conversationId: ConversationId,
        content: String,
        isComplete: Boolean
    ) {
        val messageId = currentAssistantMessageId ?: Uuid.random().toString()
        val timestamp = clock.now()

        val message = AssistantMessage(
            id = messageId,
            content = content,
            timestamp = timestamp,
            isComplete = isComplete
        )

        repository.insertMessage(conversationId, message)
    }

    private fun handleError(error: Throwable) {
        val errorMessage = when (error) {
            is LLMException -> when (val llmError = error.error) {
                is LLMError.ModelNotLoaded -> "Model not loaded. Please initialize the model first."
                is LLMError.GenerationFailed -> "Generation failed: ${llmError.message}"
                is LLMError.ProviderUnavailable -> "Provider unavailable: ${llmError.message}"
                is LLMError.Generic -> "Error: ${llmError.message}"
            }
            else -> "Unexpected error: ${error.message}"
        }

        _uiState.value = _uiState.value.copy(
            isGenerating = false,
            errorMessage = errorMessage
        )
    }

    /**
     * Clean up resources when the ViewModel is no longer needed.
     */
    fun dispose() {
        networkMonitor.stopMonitoring()
        generationJob?.cancel()
        coroutineScope.launch {
            modelRouter.unload()
        }
    }
}