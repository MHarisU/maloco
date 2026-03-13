# Phase 3 Summary: Persistence Layer Implementation

## What was implemented

This phase implemented the local database layer for persisting conversations and messages using SQLDelight, providing a clean repository abstraction for the application.

### Key Components

1. **SQLDelight Schema** - Database schema with optimized queries
2. **Database Drivers** - Platform-specific driver implementations
3. **ConversationRepository** - CRUD operations and persistence layer
4. **Repository-Memory Integration** - Loading/saving ConversationMemory from/to database

## Files Created/Modified

### SQLDelight Schema

| File | Description |
|------|-------------|
| `shared/src/commonMain/sqm/database/maloco.sq` | Database schema with tables and queries |

### Database Layer

| File | Description |
|------|-------------|
| `shared/src/commonMain/kotlin/database/DatabaseService.kt` | DatabaseDriverFactory interface |
| `shared/src/androidMain/kotlin/database/AndroidDatabaseDriverFactory.kt` | Android SQLite driver |
| `shared/src/iosMain/kotlin/database/IosDatabaseDriverFactory.kt` | iOS SQLite driver |

### Repository Layer

| File | Description |
|------|-------------|
| `shared/src/commonMain/kotlin/repository/Repository.kt` | ConversationRepository and Factory |

### Tests

| File | Description |
|------|-------------|
| `shared/src/commonTest/kotlin/repository/RepositoryDataMappingTest.kt` | Data mapping unit tests |

## Database Design

### Schema Overview

```sql
-- Conversations table
CREATE TABLE conversations (
    id TEXT PRIMARY KEY NOT NULL,
    title TEXT NOT NULL,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL
);

-- Messages table
CREATE TABLE messages (
    id TEXT PRIMARY KEY NOT NULL,
    conversationId TEXT NOT NULL,
    role TEXT NOT NULL,
    content TEXT NOT NULL,
    timestamp INTEGER NOT NULL,
    isComplete INTEGER NOT NULL DEFAULT 1,
    FOREIGN KEY (conversationId) REFERENCES conversations(id) ON DELETE CASCADE
);
```

### Design Decisions

1. **Timestamps as Integers** - Using epoch milliseconds for cross-platform compatibility and efficient storage

2. **CASCADE DELETE** - Messages are automatically deleted when their parent conversation is deleted

3. **isComplete Flag** - Supports streaming responses where messages can be partially complete

4. **Indexes** - Added indexes on `conversationId` and `timestamp` for optimized query performance:
   ```sql
   CREATE INDEX idx_messages_conversationId ON messages(conversationId);
   CREATE INDEX idx_messages_timestamp ON messages(timestamp);
   ```

## Repository API

### ConversationRepository

```kotlin
class ConversationRepository(database: MalocoDatabase, clock: Clock) {
    // CRUD Operations
    suspend fun createConversation(title: String, systemPrompt: String?): Conversation
    suspend fun getConversationById(id: ConversationId): Conversation?
    fun getConversations(): Flow<List<Conversation>>
    suspend fun deleteConversation(id: ConversationId)

    // Message Operations
    suspend fun getMessages(conversationId: String): List<ConversationMessage>
    suspend fun insertMessage(conversationId: ConversationId, message: ConversationMessage)
    suspend fun updateMessage(messageId: String, content: String, isComplete: Boolean)
    suspend fun deleteMessage(messageId: String)
    suspend fun countMessages(conversationId: ConversationId): Long

    // ConversationMemory Integration
    suspend fun loadConversationMemory(conversationId: ConversationId, maxMessages: Int): ConversationMemory?
    suspend fun saveConversationMemory(conversationId: ConversationId, memory: ConversationMemory)
}
```

### Key Features

1. **Flow-based Observation** - `getConversations()` returns a Flow for reactive UI updates

2. **Timestamp Management** - Automatic timestamp updates when messages are inserted

3. **ConversationMemory Integration** - Direct loading/saving of memory state

## Platform-Specific Drivers

### Android (AndroidDatabaseDriverFactory)

```kotlin
class AndroidDatabaseDriverFactory(context: Context) : DatabaseDriverFactory {
    override fun createDriver(): SqlDriver {
        return AndroidSqliteDriver(
            schema = MalocoDatabase.Schema,
            context = context,
            name = DATABASE_NAME
        )
    }
}
```

### iOS (IosDatabaseDriverFactory)

```kotlin
class IosDatabaseDriverFactory : DatabaseDriverFactory {
    override fun createDriver(): SqlDriver {
        return NativeSqliteDriver(
            schema = MalocoDatabase.Schema,
            name = DATABASE_NAME
        )
    }
}
```

## Supporting Chat History UI

### Reactive Conversation List

The repository provides a `Flow<List<Conversation>>` that automatically emits updates when the database changes. This enables:

```kotlin
// In ViewModel
val conversations: StateFlow<List<Conversation>> = repository
    .getConversations()
    .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

// In UI (Compose)
val conversations by viewModel.conversations.collectAsState()

LazyColumn {
    items(conversations) { conversation ->
        ConversationItem(
            title = conversation.title,
            updatedAt = conversation.updatedAt,
            onClick = { /* navigate to chat */ }
        )
    }
}
```

### Message Loading

Messages are loaded on-demand when a conversation is opened:

```kotlin
suspend fun loadChatScreen(conversationId: ConversationId) {
    // Load conversation with messages
    val conversation = repository.getConversationById(conversationId)

    // Or load as ConversationMemory for AI context
    val memory = repository.loadConversationMemory(conversationId)

    // Display in UI
    conversation?.messages?.forEach { message ->
        when (message) {
            is UserMessage -> addUserMessageToUI(message)
            is AssistantMessage -> addAssistantMessageToUI(message)
            is SystemMessage -> { /* handled internally */ }
        }
    }
}
```

### Streaming Response Persistence

When AI generates streaming responses, each token update is persisted:

```kotlin
// During streaming
val messageId = generateNewId()

// Insert incomplete message
repository.insertMessage(
    conversationId,
    AssistantMessage(id = messageId, content = "", isComplete = false)
)

// Update as tokens arrive
tokens.collect { token ->
    currentContent += token
    repository.updateMessage(messageId, currentContent, isComplete = false)
}

// Mark complete when done
repository.updateMessage(messageId, fullContent, isComplete = true)
```

## Dependency Injection Setup

```kotlin
// In AppModule.kt
val databaseModule = module {
    // Platform-specific driver factory (provided by platform modules)
    single<DatabaseDriverFactory> { getPlatformDriverFactory() }

    // Database instance
    single { MalocoDatabase(get<DatabaseDriverFactory>().createDriver()) }

    // Repository
    single { ConversationRepository(get(), Clock.System) }
}

// Android-specific module
val androidModule = module {
    single<DatabaseDriverFactory> { AndroidDatabaseDriverFactory(androidContext()) }
}

// iOS-specific module (in iosMain)
val iosModule = module {
    single<DatabaseDriverFactory> { IosDatabaseDriverFactory() }
}
```

## Build Status

- ✅ `shared:compileDebugKotlinAndroid` - Successful
- ✅ `shared:testDebugUnitTest` - All tests pass
- ✅ `assembleDebug` - APK builds successfully

## Dependencies Added

| Library | Version | Purpose |
|---------|---------|---------|
| sqlDelight-coroutines | 1.5.3 | Flow extensions for reactive queries |
| sqlDelight-runtime | 1.5.3 | Core database runtime |
| sqlDelight-android | 1.5.3 | Android SQLite driver |
| sqlDelight-ios | 1.5.3 | iOS SQLite driver |

## Test Coverage

| Test | Description |
|------|-------------|
| testMessageRoleValues | Verifies enum string values |
| testConversationIdEquality | Tests ID equality and access |
| testUserMessageCreation | UserMessage model creation |
| testAssistantMessageCreation | AssistantMessage model creation |
| testAssistantMessageStreamingState | Tests incomplete message state |
| testSystemMessageCreation | SystemMessage model creation |
| testConversationModel | Full Conversation model test |
| testConversationMessageSealedClass | Sealed class exhaustiveness |

## Integration Points for Next Phases

### Phase 4: Network Layer

The repository is ready for cloud sync:

```kotlin
// Future: Sync conversations with cloud
suspend fun syncWithCloud(apiClient: ApiClient) {
    val localConversations = repository.getConversations().first()
    val remoteChanges = apiClient.getChangesSince(lastSyncTime)

    // Merge local and remote changes
    // Update local database
    // Update last sync time
}
```

### Phase 5: UI Integration

ViewModel pattern with repository:

```kotlin
class ChatViewModel(
    private val repository: ConversationRepository,
    private val conversationId: ConversationId
) : ViewModel() {
    private val _messages = MutableStateFlow<List<ConversationMessage>>(emptyList())
    val messages: StateFlow<List<ConversationMessage>> = _messages

    init {
        viewModelScope.launch {
            val conversation = repository.getConversationById(conversationId)
            _messages.value = conversation?.messages ?: emptyList()
        }
    }

    suspend fun sendMessage(content: String) {
        val message = UserMessage(generateId(), content, Clock.System.now())
        repository.insertMessage(conversationId, message)
        // Trigger AI response...
    }
}
```

### Phase 6: Local AI Integration

For local AI models, streaming updates are persisted incrementally:

```kotlin
class LocalAIRepository(
    private val llmProvider: LLMProvider,
    private val conversationRepository: ConversationRepository
) {
    suspend fun generateResponse(
        conversationId: ConversationId,
        memory: ConversationMemory
    ) {
        llmProvider.generateStream(memory.contextMessages)
            .collect { token ->
                // Update in-memory state
                // Persist to database
            }
    }
}
```

## Notes

- The `isComplete` flag in messages supports streaming AI responses
- Conversation timestamps are automatically updated when messages are inserted
- The repository uses `Flow` for reactive updates, enabling real-time UI synchronization
- Platform-specific driver factories allow dependency injection to work across Android and iOS