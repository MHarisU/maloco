package presentation

import ai.LLMError
import ai.LLMException
import ai.LLMProvider
import ai.LoadResult
import ai.ModelInfo
import ai.ModelRouter
import ai.ProviderState
import ai.RoutingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import models.AssistantMessage
import models.Conversation
import models.ConversationId
import models.ConversationMessage
import models.InferenceConfig
import models.ModelCapabilities
import models.SystemMessage
import models.UserMessage
import network.NetworkMonitor
import network.NetworkStatus
import repository.IConversationRepository
import repository.ISettingsRepository
import repository.AppSettings
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit tests for ChatViewModel.
 *
 * Tests UI state management, message handling, database integration, and LLM integration.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private lateinit var mockLocalProvider: MockLLMProvider
    private lateinit var mockCloudProvider: MockLLMProvider
    private lateinit var mockNetworkMonitor: MockNetworkMonitor
    private lateinit var mockRepository: IConversationRepository
    private lateinit var mockSettingsRepository: ISettingsRepository
    private lateinit var modelRouter: ModelRouter
    private lateinit var viewModel: ChatViewModel

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        mockLocalProvider = MockLLMProvider("local", isAvailableResult = true)
        mockCloudProvider = MockLLMProvider("cloud", isAvailableResult = true)
        mockNetworkMonitor = MockNetworkMonitor(networkAvailable = true)
        mockRepository = FakeConversationRepository()
        mockSettingsRepository = FakeSettingsRepository()

        modelRouter = ModelRouter(
            localProvider = mockLocalProvider,
            cloudProvider = mockCloudProvider,
            networkMonitor = mockNetworkMonitor,
            initialRoutingMode = RoutingMode.AUTO
        )
        viewModel = ChatViewModel(
            modelRouter = modelRouter,
            networkMonitor = mockNetworkMonitor,
            repository = mockRepository,
            settingsRepository = mockSettingsRepository,
            coroutineScope = testScope
        )
    }

    @AfterTest
    fun tearDown() {
        viewModel.dispose()
    }

    @Test
    fun testInitialState() {
        val state = viewModel.uiState.value

        assertTrue(state.messages.isEmpty())
        assertEquals("", state.inputText)
        assertFalse(state.isGenerating)
        assertEquals("", state.streamingResponse)
        assertEquals(RoutingMode.AUTO, state.routingMode)
        assertFalse(state.isModelReady)
        assertEquals(null, state.activeConversationId)
        assertTrue(state.conversations.isEmpty())
    }

    @Test
    fun testUpdateInputText() {
        viewModel.updateInputText("Hello, world!")
        assertEquals("Hello, world!", viewModel.uiState.value.inputText)
    }

    @Test
    fun testSetRoutingMode() {
        viewModel.setRoutingMode(RoutingMode.LOCAL)
        assertEquals(RoutingMode.LOCAL, viewModel.uiState.value.routingMode)

        viewModel.setRoutingMode(RoutingMode.CLOUD)
        assertEquals(RoutingMode.CLOUD, viewModel.uiState.value.routingMode)

        viewModel.setRoutingMode(RoutingMode.AUTO)
        assertEquals(RoutingMode.AUTO, viewModel.uiState.value.routingMode)
    }

    @Test
    fun testClearConversation() {
        viewModel.clearConversation()
        assertTrue(viewModel.uiState.value.messages.isEmpty())
        assertEquals("", viewModel.uiState.value.streamingResponse)
        assertEquals(null, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun testClearError() {
        viewModel.clearError()
        assertEquals(null, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun testNetworkStatusUpdates() = runTest {
        mockNetworkMonitor.startMonitoring()
        assertEquals(NetworkStatus.AVAILABLE, viewModel.uiState.value.networkStatus)
    }

    @Test
    fun testDefaultSystemPrompt() {
        assertEquals(
            ChatViewModel.DEFAULT_SYSTEM_PROMPT,
            "You are a helpful, friendly AI assistant. " +
                "Provide clear, accurate, and concise responses."
        )
    }

    @Test
    fun testDefaultMaxTokens() {
        assertEquals(2048, ChatViewModel.DEFAULT_MAX_TOKENS)
    }

    @Test
    fun testDefaultTemperature() {
        assertEquals(0.7, ChatViewModel.DEFAULT_TEMPERATURE, 0.001)
    }

    @Test
    fun testRoutingModeEnumValues() {
        val modes = RoutingMode.values()
        assertEquals(3, modes.size)
        assertTrue(modes.contains(RoutingMode.LOCAL))
        assertTrue(modes.contains(RoutingMode.CLOUD))
        assertTrue(modes.contains(RoutingMode.AUTO))
    }

    @Test
    fun testChatUiStateDefaults() {
        val state = ChatUiState()

        assertTrue(state.messages.isEmpty())
        assertEquals("", state.inputText)
        assertFalse(state.isGenerating)
        assertEquals("", state.streamingResponse)
        assertEquals(null, state.errorMessage)
        assertEquals(RoutingMode.AUTO, state.routingMode)
        assertEquals(NetworkStatus.UNKNOWN, state.networkStatus)
        assertFalse(state.isModelReady)
        assertEquals("", state.statusMessage)
        assertEquals(null, state.activeConversationId)
        assertTrue(state.conversations.isEmpty())
        assertEquals("New Chat", state.conversationTitle)
    }

    @Test
    fun testChatUiStateCopy() {
        val original = ChatUiState(
            messages = emptyList(),
            inputText = "test",
            isGenerating = true
        )

        val copied = original.copy(inputText = "modified")

        assertEquals("modified", copied.inputText)
        assertTrue(copied.isGenerating)
        assertEquals("test", original.inputText) // Original unchanged
    }

    @Test
    fun testCreateNewConversation() = runTest {
        viewModel.createNewConversation("Test Chat")

        // Wait for coroutine to complete
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Test Chat", state.conversationTitle)
        assertTrue(state.messages.isEmpty())
    }

    @Test
    fun testDeleteConversation() = runTest {
        // Create a conversation
        viewModel.createNewConversation("Test Chat")
        testDispatcher.scheduler.advanceUntilIdle()

        val conversationId = viewModel.uiState.value.activeConversationId
        assertTrue(conversationId != null)

        // Delete it
        conversationId?.let { viewModel.deleteConversation(it) }
        testDispatcher.scheduler.advanceUntilIdle()

        // Verify it's cleared
        assertEquals(null, viewModel.uiState.value.activeConversationId)
    }

    @Test
    fun testMaxContextMessages() {
        assertEquals(50, ChatViewModel.MAX_CONTEXT_MESSAGES)
    }

    // Mock classes

    private class MockLLMProvider(
        override val providerId: String,
        private val isAvailableResult: Boolean = true
    ) : LLMProvider {

        private var _state: ProviderState = ProviderState.UNINITIALIZED
        private var isLoaded: Boolean = false

        override val state: ProviderState
            get() = _state

        override suspend fun loadModel(config: InferenceConfig): LoadResult {
            _state = ProviderState.READY
            isLoaded = true
            return LoadResult.Success(
                ModelInfo(
                    name = "mock-model",
                    provider = providerId,
                    capabilities = ModelCapabilities(),
                    contextWindowSize = 2048
                )
            )
        }

        override fun generateStream(messages: List<ConversationMessage>): kotlinx.coroutines.flow.Flow<String> {
            if (!isLoaded) {
                throw LLMException(LLMError.ModelNotLoaded(providerId))
            }
            return flow {
                emit("Hello ")
                emit("from ")
                emit(providerId)
            }
        }

        override suspend fun unload() {
            _state = ProviderState.UNLOADED
            isLoaded = false
        }

        override suspend fun isAvailable(): Boolean = isAvailableResult
    }

    private class MockNetworkMonitor(
        private val networkAvailable: Boolean = true
    ) : NetworkMonitor {

        private val _networkStatus = MutableStateFlow(
            if (networkAvailable) NetworkStatus.AVAILABLE else NetworkStatus.UNAVAILABLE
        )

        override val networkStatus: StateFlow<NetworkStatus>
            get() = _networkStatus.asStateFlow()

        override suspend fun isNetworkAvailable(): Boolean = networkAvailable

        override fun startMonitoring() {
            _networkStatus.value = if (networkAvailable) NetworkStatus.AVAILABLE else NetworkStatus.UNAVAILABLE
        }

        override fun stopMonitoring() {
            _networkStatus.value = NetworkStatus.UNKNOWN
        }
    }

    /**
     * Fake ConversationRepository implementation for testing
     */
    private class FakeConversationRepository : IConversationRepository {
        private val conversations = mutableListOf<Conversation>()
        private var idCounter = 0

        override suspend fun createConversation(
            title: String,
            systemPrompt: String?
        ): Conversation {
            val id = ConversationId("conv-${idCounter++}")
            val now = Clock.System.now()
            val messages = systemPrompt?.let {
                listOf(SystemMessage("sys-$id", it, now))
            } ?: emptyList()

            val conversation = Conversation(
                id = id,
                title = title,
                messages = messages,
                createdAt = now,
                updatedAt = now
            )
            conversations.add(conversation)
            return conversation
        }

        override fun getConversations(): kotlinx.coroutines.flow.Flow<List<Conversation>> {
            return MutableStateFlow(conversations.toList()).asStateFlow()
        }

        override suspend fun getConversationById(id: ConversationId): Conversation? {
            return conversations.find { it.id == id }
        }

        override suspend fun getMessages(conversationId: String): List<ConversationMessage> {
            return conversations.find { it.id.value == conversationId }?.messages ?: emptyList()
        }

        override suspend fun insertMessage(
            conversationId: ConversationId,
            message: ConversationMessage
        ) {
            // Fake implementation - store in memory
        }

        override suspend fun updateMessage(
            messageId: String,
            content: String,
            isComplete: Boolean
        ) {
            // Fake implementation
        }

        override suspend fun deleteConversation(id: ConversationId) {
            conversations.removeAll { it.id == id }
        }

        override suspend fun deleteMessage(messageId: String) {
            // Fake implementation
        }

        override suspend fun loadConversationMemory(
            conversationId: ConversationId,
            maxMessages: Int
        ): ai.ConversationMemory? {
            val conversation = getConversationById(conversationId) ?: return null
            val memory = ai.ConversationMemory()
            conversation.messages.forEach { memory.addMessage(it) }
            return memory
        }

        override suspend fun saveConversationMemory(
            conversationId: ConversationId,
            memory: ai.ConversationMemory
        ) {
            // Fake implementation
        }

        override suspend fun countMessages(conversationId: ConversationId): Long {
            return getConversationById(conversationId)?.messages?.size?.toLong() ?: 0L
        }
    }

    /**
     * Fake SettingsRepository implementation for testing
     */
    private class FakeSettingsRepository : ISettingsRepository {
        private var _settings = AppSettings()
        private val _settingsFlow = MutableStateFlow(_settings)

        override suspend fun getSettings(): AppSettings = _settings

        override fun getSettingsFlow(): StateFlow<AppSettings> = _settingsFlow.asStateFlow()

        override suspend fun saveRoutingMode(mode: RoutingMode) {
            _settings = _settings.copy(routingMode = mode)
            _settingsFlow.value = _settings
        }

        override suspend fun saveSelectedModel(modelId: String?) {
            _settings = _settings.copy(selectedModel = modelId)
            _settingsFlow.value = _settings
        }

        override suspend fun saveTemperature(temperature: Float) {
            _settings = _settings.copy(temperature = temperature)
            _settingsFlow.value = _settings
        }

        override suspend fun saveMaxTokens(maxTokens: Int) {
            _settings = _settings.copy(maxTokens = maxTokens)
            _settingsFlow.value = _settings
        }
    }
}