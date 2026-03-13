# Phase 7 Summary: ChatViewModel with Database Integration

## What was implemented

This phase enhanced the ChatViewModel to integrate with the database layer for conversation persistence, supporting streaming responses, conversation management, and state management.

### Key Components

1. **Enhanced ChatViewModel** - Full integration with ConversationRepository
2. **IConversationRepository Interface** - Abstraction for database operations
3. **Conversation List Management** - Create, load, delete conversations
4. **Streaming with Database Persistence** - Messages saved during streaming
5. **Koin DI Integration** - Repository and database bindings

## Files Created/Modified

| File | Description |
|------|-------------|
| `shared/src/commonMain/kotlin/presentation/ChatViewModel.kt` | Enhanced with database integration |
| `shared/src/commonMain/kotlin/repository/Repository.kt` | Added IConversationRepository interface |
| `shared/src/commonMain/kotlin/di/AppModule.kt` | Added repository and database bindings |
| `shared/src/androidMain/kotlin/di/AndroidKoinModule.kt` | Added database creation |
| `shared/src/iosMain/kotlin/di/IosKoinModule.kt` | Added database creation |
| `shared/src/commonTest/kotlin/presentation/ChatViewModelTest.kt` | Updated tests with FakeConversationRepository |

## ChatViewModel Enhancements

### UI State

```kotlin
data class ChatUiState(
    val messages: List<ConversationMessage> = emptyList(),
    val inputText: String = "",
    val isGenerating: Boolean = false,
    val streamingResponse: String = "",
    val errorMessage: String? = null,
    val routingMode: RoutingMode = RoutingMode.AUTO,
    val networkStatus: NetworkStatus = NetworkStatus.UNKNOWN,
    val isModelReady: Boolean = false,
    val statusMessage: String = "",
    val activeConversationId: ConversationId? = null,
    val conversations: List<Conversation> = emptyList(),
    val isLoadingConversations: Boolean = false,
    val conversationTitle: String = "New Chat"
)
```

### Conversation Management

```kotlin
// Create a new conversation
fun createNewConversation(
    title: String? = null,
    systemPrompt: String? = DEFAULT_SYSTEM_PROMPT
)

// Load an existing conversation
fun loadConversation(conversationId: ConversationId)

// Delete a conversation
fun deleteConversation(conversationId: ConversationId)

// Refresh conversations list
fun refreshConversations()
```

### Message Flow with Database Persistence

```
User sends message
        │
        ▼
Check active conversation
        │
        ├─── No active conversation ────► Create new conversation
        │                                       │
        └───────────────────────────────────────┘
        │
        ▼
Add user message to memory
        │
        ▼
Persist user message to database
        │
        ▼
Generate AI response (streaming)
        │
        ├─── Each token ────► Update streamingResponse UI
        │
        ▼
Generation complete
        │
        ▼
Add assistant message to memory
        │
        ▼
Persist assistant message to database
        │
        ▼
Update conversation timestamp
        │
        ▼
Refresh conversations list
```

## IConversationRepository Interface

```kotlin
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
```

## Streaming Response Handling

```kotlin
fun sendMessage() {
    val text = _uiState.value.inputText.trim()
    if (text.isEmpty() || _uiState.value.isGenerating) return

    // Ensure we have an active conversation
    val activeId = _uiState.value.activeConversationId
    if (activeId == null) {
        createNewConversationAndSend(text)
        return
    }

    sendUserMessage(text, activeId)
}

private fun sendUserMessage(text: String, conversationId: ConversationId) {
    val memory = conversationMemory ?: ConversationMemory(...).also { conversationMemory = it }

    // Add user message to memory
    val userMessage = memory.addUserMessage(text)

    // Persist user message to database
    coroutineScope.launch {
        repository.insertMessage(conversationId, userMessage)
    }

    // Start generation
    generationJob = coroutineScope.launch {
        modelRouter.generateStream(memory.contextMessages)
            .catch { error -> handleError(error) }
            .collect { token -> handleToken(token, conversationId) }

        handleGenerationComplete(conversationId)
    }
}
```

## Koin Dependency Injection

### Common Module

```kotlin
val appModule: Module = module {
    // Database binding (provided by platform module)
    single<ConversationRepository> {
        ConversationRepository(get())
    }

    // Bind interface to implementation
    single<IConversationRepository> { get<ConversationRepository>() }

    // Local provider for on-device inference
    single<LLMProvider>(named("local")) {
        CactusLocalProvider(...)
    }

    // Cloud provider for remote inference
    single<LLMProvider>(named("cloud")) {
        OllamaCloudProvider(...)
    }

    // ModelRouter for provider selection
    single {
        ModelRouter(
            localProvider = get(named("local")),
            cloudProvider = get(named("cloud")),
            networkMonitor = get()
        )
    }

    // ChatViewModel for managing chat UI state
    single {
        ChatViewModel(
            modelRouter = get(),
            networkMonitor = get(),
            repository = get()
        )
    }
}
```

### Android Module

```kotlin
object AndroidKoinModule {
    fun create(context: Context): Module {
        val networkMonitor = NetworkMonitorFactory.withContext(context)
        val database = createDatabase(context)

        return module {
            single<NetworkMonitor> { networkMonitor }
            single<MalocoDatabase> { database }
        }
    }

    private fun createDatabase(context: Context): MalocoDatabase {
        val driverFactory = AndroidDatabaseDriverFactory(context)
        return MalocoDatabase(driverFactory.createDriver())
    }
}
```

### iOS Module

```kotlin
object IosKoinModule {
    fun create(): Module {
        val networkMonitor = NetworkMonitorFactory().create()
        val database = createDatabase()

        return module {
            single<NetworkMonitor> { networkMonitor }
            single<MalocoDatabase> { database }
        }
    }

    private fun createDatabase(): MalocoDatabase {
        val driverFactory = IosDatabaseDriverFactory()
        return MalocoDatabase(driverFactory.createDriver())
    }
}
```

## Usage Examples

### Initialize with Koin (Android)

```kotlin
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidContext(this@MyApplication)
            modules(AndroidKoinModule.create(this@MyApplication))
            modules(AppModule.appModule)
        }
    }
}
```

### Initialize with Koin (iOS)

```kotlin
fun initKoin() {
    startKoin {
        modules(IosKoinModule.create())
        modules(AppModule.appModule)
    }
}
```

### Use ChatViewModel in Compose

```kotlin
@Composable
fun ChatScreen(viewModel: ChatViewModel = get()) {
    val uiState by viewModel.uiState.collectAsState()

    Column {
        // Conversation list
        LazyColumn {
            items(uiState.conversations) { conversation ->
                ConversationItem(
                    conversation = conversation,
                    isActive = conversation.id == uiState.activeConversationId,
                    onClick = { viewModel.loadConversation(conversation.id) }
                )
            }
        }

        // Message list
        LazyColumn {
            items(uiState.messages) { message ->
                when (message) {
                    is UserMessage -> UserMessageBubble(message.content)
                    is AssistantMessage -> AssistantMessageBubble(
                        content = message.content,
                        isStreaming = !message.isComplete
                    )
                }
            }
        }

        // Streaming response
        if (uiState.streamingResponse.isNotEmpty()) {
            AssistantMessageBubble(
                content = uiState.streamingResponse,
                isStreaming = true
            )
        }

        // Input field
        TextField(
            value = uiState.inputText,
            onValueChange = { viewModel.updateInputText(it) },
            enabled = !uiState.isGenerating && uiState.isModelReady
        )

        // Send button
        Button(
            onClick = { viewModel.sendMessage() },
            enabled = !uiState.isGenerating && uiState.isModelReady
        ) {
            Text("Send")
        }

        // Error display
        uiState.errorMessage?.let { error ->
            Text(error, color = Color.Red)
        }

        // Status bar
        Text(uiState.statusMessage)
    }
}
```

### Conversation Actions

```kotlin
// Create new conversation
viewModel.createNewConversation("My Chat")

// Send message (creates conversation if needed)
viewModel.updateInputText("Hello, AI!")
viewModel.sendMessage()

// Load existing conversation
viewModel.loadConversation(ConversationId("conv-123"))

// Delete conversation
viewModel.deleteConversation(ConversationId("conv-123"))

// Cancel generation
viewModel.cancelGeneration()

// Clear current conversation
viewModel.clearConversation()
```

## Build Status

- ✅ `shared:compileDebugKotlinAndroid` - Successful
- ✅ `shared:testDebugUnitTest` - All tests pass
- ✅ `shared:assembleDebug` - Successful

## Test Coverage

### ChatViewModelTest (18 tests)

| Test | Description |
|------|-------------|
| testInitialState | Initial UI state verification |
| testUpdateInputText | Input text updates |
| testSetRoutingMode | Routing mode changes |
| testClearConversation | Conversation clearing |
| testClearError | Error clearing |
| testNetworkStatusUpdates | Network status observation |
| testDefaultSystemPrompt | System prompt constant |
| testDefaultMaxTokens | Max tokens constant |
| testDefaultTemperature | Temperature constant |
| testRoutingModeEnumValues | Enum values verification |
| testChatUiStateDefaults | State default values |
| testChatUiStateCopy | State copying |
| testCreateNewConversation | Create conversation |
| testDeleteConversation | Delete conversation |
| testMaxContextMessages | Context limit constant |

## Integration with Previous Phases

- **Phase 4**: OllamaCloudProvider for cloud inference
- **Phase 5**: CactusLocalProvider for local inference
- **Phase 6**: ModelRouter for provider selection, NetworkMonitor
- **Phase 7**: ChatViewModel with database persistence

## Notes

- ChatViewModel manages conversation memory internally for context management
- Messages are persisted to database after each user/assistant interaction
- Streaming responses update UI in real-time via StateFlow
- Conversation list is automatically refreshed after modifications
- Platform-specific database drivers handle SQLite access (Android/iOS)
- IConversationRepository interface allows easy testing with fake implementations