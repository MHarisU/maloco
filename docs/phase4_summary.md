# Phase 4 Summary: Cloud AI Inference with Ollama API

## What was implemented

This phase implemented a cloud-based LLM provider using the Ollama API, enabling streaming AI responses over HTTP. The implementation supports both Android and iOS platforms via Kotlin Multiplatform.

### Key Components

1. **OllamaCloudProvider** - LLMProvider implementation for Ollama API
2. **Ollama API DTOs** - Request/response data transfer objects
3. **Streaming Support** - Kotlin Flow-based token streaming
4. **Error Handling** - Graceful error handling with logging

## Files Created

### Network Layer

| File | Description |
|------|-------------|
| `shared/src/commonMain/kotlin/network/OllamaApi.kt` | Ollama API DTOs (request/response models) |
| `shared/src/commonMain/kotlin/ai/OllamaCloudProvider.kt` | Cloud LLM provider implementation |

### Tests

| File | Description |
|------|-------------|
| `shared/src/commonTest/kotlin/ai/OllamaCloudProviderTest.kt` | Unit tests for provider |

## Ollama API Integration

### API DTOs

```kotlin
// Request format
@Serializable
data class OllamaChatRequest(
    val model: String,
    val messages: List<OllamaMessage>,
    val stream: Boolean = true,
    val options: OllamaOptions? = null
)

// Message format
@Serializable
data class OllamaMessage(
    val role: String,  // "user", "assistant", "system"
    val content: String
)

// Streaming response
@Serializable
data class OllamaChatResponse(
    val model: String,
    @SerialName("created_at")
    val createdAt: String,
    val message: OllamaMessage? = null,
    val done: Boolean = false
)
```

### Inference Options

```kotlin
@Serializable
data class OllamaOptions(
    val temperature: Double? = null,
    @SerialName("num_predict")
    val numPredict: Int? = null,  // maxTokens
    @SerialName("top_p")
    val topP: Double? = null,
    @SerialName("top_k")
    val topK: Int? = null,
    val stop: List<String>? = null
)
```

## OllamaCloudProvider Implementation

### Class Overview

```kotlin
class OllamaCloudProvider(
    private val baseUrl: String = DEFAULT_BASE_URL,  // "http://localhost:11434"
    private val apiKey: String? = null,               // Secure constant in code
    private val modelName: String = DEFAULT_MODEL     // "glm-5:cloud"
) : LLMProvider
```

### Key Features

1. **Streaming Responses**
   ```kotlin
   override fun generateStream(messages: List<ConversationMessage>): Flow<String>
   ```
   - Emits individual tokens as they arrive
   - Real-time UI updates possible
   - Uses Ktor's `bodyAsChannel()` for streaming

2. **HTTP Client Configuration**
   ```kotlin
   private val httpClient: HttpClient by lazy {
       HttpClient {
           install(ContentNegotiation) {
               json(Json {
                   ignoreUnknownKeys = true
                   isLenient = true
                   encodeDefaults = true
               })
           }
           install(Logging) {
               level = LogLevel.INFO
           }
       }
   }
   ```

3. **State Management**
   ```kotlin
   enum class ProviderState {
       UNINITIALIZED,  // Provider not yet loaded
       LOADING,        // Model loading in progress
       READY,          // Ready for inference
       ERROR,          // Error occurred
       UNLOADED        // Resources released
   }
   ```

4. **API Key Handling**
   - API key stored as secure constant in code
   - Passed via `Authorization: Bearer <key>` header
   - Not fetched from server

5. **Error Handling**
   - Network failures logged with `println`
   - `LLMException` thrown for generation errors
   - Graceful degradation for model unavailability

### Usage Example

```kotlin
// Create provider
val provider = OllamaCloudProvider(
    baseUrl = "http://192.168.1.100:11434",
    apiKey = "your-api-key",  // Stored securely in code
    modelName = "glm-5:cloud"
)

// Load model
val loadResult = provider.loadModel(InferenceConfig(
    temperature = 0.7,
    maxTokens = 2048
))

when (loadResult) {
    is LoadResult.Success -> {
        val modelInfo = loadResult.modelInfo
        println("Model loaded: ${modelInfo.name}")
    }
    is LoadResult.Error -> {
        println("Failed to load: ${loadResult.message}")
    }
}

// Generate streaming response
val memory = ConversationMemory(systemPrompt = "You are a helpful assistant.")
memory.addUserMessage("Hello!")

provider.generateStream(memory.contextMessages)
    .collect { token ->
        print(token)  // Real-time token output
    }

// Cleanup
provider.unload()
```

## Streaming Implementation Details

### Request Flow

```
User Message → ConversationMemory → OllamaCloudProvider.generateStream()
                                              ↓
                              Ktor HTTP POST to /api/chat
                                              ↓
                              Newline-delimited JSON stream
                                              ↓
                              Parse each chunk, extract token
                                              ↓
                              Emit token via Kotlin Flow
                                              ↓
                              UI collects Flow for display
```

### JSON Streaming Format

Ollama returns newline-delimited JSON objects:

```json
{"model":"glm-5:cloud","created_at":"2024-01-01T00:00:00Z","message":{"role":"assistant","content":"Hello"},"done":false}
{"model":"glm-5:cloud","created_at":"2024-01-01T00:00:01Z","message":{"role":"assistant","content":" there"},"done":false}
{"model":"glm-5:cloud","created_at":"2024-01-01T00:00:02Z","done":true,"total_duration":123456789}
```

### Parsing Logic

```kotlin
while (!channel.isClosedForRead) {
    val line = channel.readUTF8Line() ?: break
    if (line.isBlank()) continue

    val responseObj = Json.parseToJsonElement(line.trim()).jsonObject
    val messageObj = responseObj["message"]?.jsonObject
    val content = messageObj?.get("content")?.jsonPrimitive?.content

    if (content != null && content.isNotEmpty()) {
        emit(content)
    }

    val done = responseObj["done"]?.jsonPrimitive?.content?.toBoolean() ?: false
    if (done) break
}
```

## Platform Compatibility

### Android

- Uses Ktor's Android engine (configured via `ktor-client-android`)
- Supports streaming via OkHttp backend
- Works on API 29+ (minSdk)

### iOS

- Uses Ktor's Darwin engine (configured via `ktor-client-darwin`)
- Supports streaming via URLSession
- No additional configuration needed

## Dependencies Added

| Library | Version | Purpose |
|---------|---------|---------|
| ktor-client-content-negotiation | 3.0.1 | JSON serialization |
| ktor-client-logging | 3.0.1 | HTTP request logging |
| ktor-serialization-kotlinx-json | 3.0.1 | JSON content negotiation |

## Build Status

- ✅ `shared:compileDebugKotlinAndroid` - Successful
- ✅ `shared:testDebugUnitTest` - All tests pass
- ✅ `assembleDebug` - APK builds successfully

## Test Coverage

| Test | Description |
|------|-------------|
| testProviderId | Verifies provider identifier |
| testInitialState | Checks UNINITIALIZED state |
| testDefaultModel | Confirms default model name |
| testDefaultBaseUrl | Validates default server URL |
| testCustomModel | Custom model configuration |
| testCustomBaseUrl | Custom server URL |
| testProviderWithApiKey | API key handling |
| testStateTransitions | State management |
| testModelNotLoadedError | Error case handling |
| testLLMErrorTypes | Error type verification |
| testLLMException | Exception wrapping |
| testInferenceConfigDefaults | Config default values |
| testModelCapabilitiesDefaults | Capability defaults |

## Integration Points

### With ConversationMemory

```kotlin
class ChatService(
    private val provider: OllamaCloudProvider,
    private val repository: ConversationRepository
) {
    suspend fun sendMessage(
        conversationId: ConversationId,
        userMessage: String
    ) {
        // Load memory from database
        val memory = repository.loadConversationMemory(conversationId)
            ?: ConversationMemory()

        // Add user message
        val userMsg = memory.addUserMessage(userMessage)

        // Generate response
        val responseBuilder = StringBuilder()
        provider.generateStream(memory.contextMessages)
            .collect { token ->
                responseBuilder.append(token)
                // Emit to UI in real-time
            }

        // Save to database
        repository.insertMessage(conversationId, userMsg)
        memory.addAssistantMessage(responseBuilder.toString())
        repository.saveConversationMemory(conversationId, memory)
    }
}
```

### With Koin DI

```kotlin
val networkModule = module {
    single {
        OllamaCloudProvider(
            baseUrl = get<CloudConfig>().baseUrl,
            apiKey = get<CloudConfig>().apiKey,
            modelName = get<CloudConfig>().modelName
        )
    }

    single<LLMProvider> { get<OllamaCloudProvider>() }
}
```

## Notes

- API key should be stored securely (e.g., encrypted SharedPreferences on Android, Keychain on iOS)
- For production, consider implementing retry logic for transient network failures
- The provider supports cancellation via Flow's cancellation mechanism
- Logging level can be configured for debugging (`LogLevel.HEADERS`, `LogLevel.BODY`, etc.)