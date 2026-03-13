# Phase 2 Summary: Core AI Abstraction Layer

## What was implemented

This phase implemented the core AI abstraction layer for the Maloco AI chat application. The implementation provides a clean, platform-agnostic foundation for both local and cloud-based LLM providers.

### Key Components

1. **Data Models** - Sealed class hierarchy for conversation messages
2. **LLMProvider Interface** - Core abstraction for LLM operations
3. **InferenceMode Enum** - Configuration for local/cloud/auto inference
4. **ConversationMemory** - Chat history management with limits
5. **Unit Tests** - Comprehensive test coverage for memory logic

## Architecture Decisions

### Sealed Class Message Hierarchy

We chose a sealed class hierarchy for `ConversationMessage` rather than a single class with a role field. This decision provides:

- **Type Safety**: Compile-time guarantees about message types
- **Exhaustive When Expressions**: Kotlin can enforce handling all message types
- **Clean Extensions**: Easy to add new message types without breaking existing code

```kotlin
sealed class ConversationMessage {
    abstract val id: String
    abstract val content: String
    abstract val timestamp: Instant
}

data class UserMessage(...) : ConversationMessage()
data class AssistantMessage(...) : ConversationMessage()
data class SystemMessage(...) : ConversationMessage()
```

### Streaming via Kotlin Flow

The `generateStream()` method returns `Flow<String>` rather than a suspend function returning a complete response. This design enables:

- **Real-time UI Updates**: Token-by-token streaming for responsive UX
- **Cancellation Support**: Users can stop generation mid-stream
- **Backpressure Handling**: Flow naturally handles slow consumers
- **Composability**: Easy to collect, transform, or combine with other flows

```kotlin
interface LLMProvider {
    fun generateStream(messages: List<ConversationMessage>): Flow<String>
}
```

### Provider State Management

The `ProviderState` enum tracks lifecycle states:

```
UNINITIALIZED → LOADING → READY ⇄ ERROR → UNLOADED
```

This enables:
- Clear error handling and recovery
- Proper resource cleanup
- UI state synchronization

### Sealed Error Classes

Rather than inheritance-based exceptions (which Kotlin's `Exception` doesn't support well), we use a sealed class for errors:

```kotlin
sealed class LLMError {
    data class ModelNotLoaded(val providerId: String) : LLMError()
    data class GenerationFailed(val message: String, ...) : LLMError()
    data class ProviderUnavailable(val providerId: String, ...) : LLMError()
}
```

This provides:
- Exhaustive error handling
- Type-safe error information
- No inheritance issues with Kotlin exceptions

### ConversationMemory Design

The memory class uses a configurable approach:

- **Max Messages**: Prevents context window overflow
- **System Prompt**: Consistent AI behavior configuration
- **Injectable Clock**: Enables deterministic testing
- **Immutable Views**: Thread-safe read access

## Files Created

### Data Models (`shared/src/commonMain/kotlin/models/Model.kt`)

| Component | Description |
|-----------|-------------|
| `ConversationMessage` | Sealed base class for all messages |
| `UserMessage` | Human user message |
| `AssistantMessage` | AI response message |
| `SystemMessage` | AI behavior configuration |
| `MessageRole` | Enum for message roles |
| `Conversation` | Complete conversation container |
| `ConversationId` | Type-safe conversation identifier |
| `InferenceConfig` | Model inference parameters |
| `ModelCapabilities` | Feature flags for providers |

### AI Services (`shared/src/commonMain/kotlin/ai/`)

| File | Description |
|------|-------------|
| `AiService.kt` | LLMProvider interface, InferenceMode, error types |
| `ConversationMemory.kt` | Chat history management class |

### Tests (`shared/src/commonTest/kotlin/ai/`)

| File | Description |
|------|-------------|
| `ConversationMemoryTest.kt` | 16 unit tests for memory logic |
| `TestClock.kt` | Test clock implementation for deterministic timestamps |

## Test Results

All 16 tests pass:

| Test | Status |
|------|--------|
| testInitialState | ✅ |
| testSystemMessageIncluded | ✅ |
| testAddUserMessage | ✅ |
| testAddAssistantMessage | ✅ |
| testAddMessageEnforcesLimit | ✅ |
| testConversationFlow | ✅ |
| testUpdateAssistantMessage | ✅ |
| testUpdateNonExistentMessage | ✅ |
| testRemoveMessage | ✅ |
| testRemoveNonExistentMessage | ✅ |
| testClear | ✅ |
| testGetLastMessages | ✅ |
| testGetMessageById | ✅ |
| testGetMessageByIdNotFound | ✅ |
| testNoSystemPrompt | ✅ |
| testTimestampOrdering | ✅ |

## Dependencies Used

No new dependencies were added. The implementation uses:
- `kotlinx-datetime` (0.6.0) - For `Instant` timestamps
- `kotlinx-coroutines-core` (1.9.0) - For `Flow<String>` streaming
- Kotlin standard library - `uuid` for ID generation

## Integration Points for Next Phases

### Phase 3: Network Layer

The `LLMProvider` interface is ready for cloud provider implementations:

```kotlin
// Future implementation in network/CloudLLMProvider.kt
class CloudLLMProvider(
    private val apiClient: ApiClient,
    private val apiKey: String
) : LLMProvider {
    override fun generateStream(messages: List<ConversationMessage>): Flow<String> {
        // Implementation will convert ConversationMessage to API format
        // and use Ktor client to stream tokens
    }
}
```

### Phase 4: Database Layer

`ConversationMemory` persists well to SQLDelight:

```kotlin
// Future repository implementation
class ConversationRepository(
    private val database: MalocoDatabase,
    private val memoryFactory: () -> ConversationMemory
) {
    suspend fun loadConversation(id: ConversationId): ConversationMemory {
        // Load messages from database
        // Reconstruct ConversationMemory instance
    }
}
```

### Phase 5: Local LLM Integration

Local inference providers will implement `LLMProvider`:

```kotlin
// Future implementation for on-device inference
class LocalLLMProvider(
    private val modelPath: String
) : LLMProvider {
    override suspend fun loadModel(config: InferenceConfig): LoadResult {
        // Load model into memory
        // Platform-specific (Android/iOS) implementations
    }
}
```

### Phase 6: UI Integration

`ChatScreen.kt` will consume the Flow:

```kotlin
@Composable
fun ChatScreen(viewModel: ChatViewModel) {
    val messages by viewModel.messages.collectAsState()
    val isStreaming by viewModel.isStreaming.collectAsState()

    // Collect streaming tokens
    LaunchedEffect(viewModel.currentGeneration) {
        viewModel.currentGeneration?.collect { token ->
            // Update UI with each token
        }
    }
}
```

## Provider Abstraction Pattern

The design follows the Strategy pattern:

```
┌─────────────────┐
│   LLMProvider   │ (interface)
└────────┬────────┘
         │
    ┌────┴────┐
    │         │
┌───┴───┐ ┌───┴────┐
│ Cloud │ │ Local  │
│ LLM   │ │ LLM    │
└───────┘ └────────┘
```

Each provider can be swapped via Koin DI:

```kotlin
// Future DI configuration
val appModule = module {
    // Choose provider based on InferenceMode
    single<LLMProvider> {
        when (inferenceMode) {
            InferenceMode.LOCAL -> LocalLLMProvider(get())
            InferenceMode.CLOUD -> CloudLLMProvider(get())
            InferenceMode.AUTO -> AutoSwitchingProvider(get(), get())
        }
    }
}
```

## Build Status

- ✅ `shared:compileDebugKotlinAndroid` - Successful
- ✅ `shared:testDebugUnitTest` - 16 tests passed
- ✅ All dependencies resolved

## Notes

- The `@OptIn(ExperimentalUuidApi::class)` annotation is used for UUID generation. This API may change in future Kotlin versions.
- `ConversationMemory` is designed for single-coroutine writes but thread-safe reads.
- The `TestClock` class enables deterministic timestamp testing without mocking frameworks.