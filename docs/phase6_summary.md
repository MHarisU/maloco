# Phase 6 Summary: ModelRouter with Network-Aware Provider Selection

## What was implemented

This phase implemented a ModelRouter that intelligently selects between local (CactusLocalProvider) and cloud (OllamaCloudProvider) LLM providers based on network availability and user preferences.

### Key Components

1. **NetworkMonitor** - Platform-specific network connectivity monitoring
2. **ModelRouter** - Provider selection with LOCAL, CLOUD, and AUTO routing modes
3. **ChatViewModel** - UI state management for chat interactions
4. **Koin DI Integration** - Dependency injection setup for all components

## Files Created

| File | Description |
|------|-------------|
| `shared/src/commonMain/kotlin/network/NetworkMonitor.kt` | Network status interface and base implementation |
| `shared/src/commonMain/kotlin/network/NetworkMonitorFactory.kt` | Platform-specific factory (expect/actual) |
| `shared/src/commonMain/kotlin/ai/ModelRouter.kt` | Provider routing logic |
| `shared/src/commonMain/kotlin/presentation/ChatViewModel.kt` | Chat UI state management |
| `shared/src/commonMain/kotlin/di/AppModule.kt` | Koin module definitions |
| `shared/src/androidMain/kotlin/network/AndroidNetworkMonitor.kt` | Android network monitoring |
| `shared/src/androidMain/kotlin/network/NetworkMonitorFactory.kt` | Android factory implementation |
| `shared/src/androidMain/kotlin/di/AndroidKoinModule.kt` | Android Koin module |
| `shared/src/iosMain/kotlin/network/IosNetworkMonitor.kt` | iOS network monitoring |
| `shared/src/iosMain/kotlin/network/NetworkMonitorFactory.kt` | iOS factory implementation |
| `shared/src/iosMain/kotlin/di/IosKoinModule.kt` | iOS Koin module |
| `shared/src/commonTest/kotlin/ai/ModelRouterTest.kt` | ModelRouter unit tests (14 tests) |
| `shared/src/commonTest/kotlin/presentation/ChatViewModelTest.kt` | ChatViewModel unit tests (15 tests) |
| `shared/src/commonTest/kotlin/network/NetworkMonitorTest.kt` | NetworkMonitor unit tests (8 tests) |

## Dependencies Added

| Library | Version | Purpose |
|---------|---------|---------|
| kotlinx-coroutines-test | 1.9.0 | Testing utilities for coroutines |

## NetworkMonitor Implementation

### Interface

```kotlin
enum class NetworkStatus {
    AVAILABLE,    // Network is connected
    UNAVAILABLE,  // Network is disconnected
    UNKNOWN       // Status is being determined
}

interface NetworkMonitor {
    val networkStatus: StateFlow<NetworkStatus>
    suspend fun isNetworkAvailable(): Boolean
    fun startMonitoring()
    fun stopMonitoring()
}
```

### Android Implementation

```kotlin
class AndroidNetworkMonitor(
    private val context: Context
) : BaseNetworkMonitor() {

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun startMonitoring() {
        connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as ConnectivityManager

        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _networkStatus.value = NetworkStatus.AVAILABLE
            }

            override fun onLost(network: Network) {
                _networkStatus.value = NetworkStatus.UNAVAILABLE
            }
        }

        connectivityManager?.registerNetworkCallback(networkRequest, networkCallback!!)
    }
}
```

### iOS Implementation

```kotlin
class IosNetworkMonitor : BaseNetworkMonitor() {

    private var pathMonitor: NWPathMonitor? = null

    override fun startMonitoring() {
        pathMonitor = nw_path_monitor_create()

        pathMonitor?.let { monitor ->
            nw_path_monitor_set_update_handler(monitor) { path ->
                val status = nw_path_get_status(path)

                _networkStatus.value = when (status) {
                    nw_path_status_satisfied -> NetworkStatus.AVAILABLE
                    nw_path_status_unsatisfied -> NetworkStatus.UNAVAILABLE
                    else -> NetworkStatus.UNKNOWN
                }
            }

            nw_path_monitor_set_queue(monitor, NSOperationQueue.mainQueue)
            nw_path_monitor_start(monitor)
        }
    }
}
```

## ModelRouter Implementation

### Routing Modes

```kotlin
enum class RoutingMode {
    LOCAL,  // Always use local provider
    CLOUD,  // Always use cloud provider
    AUTO    // Network-aware selection
}
```

### Selection Logic

```kotlin
class ModelRouter(
    private val localProvider: LLMProvider,
    private val cloudProvider: LLMProvider,
    private val networkMonitor: NetworkMonitor
) {
    suspend fun selectProvider(): ProviderSelection {
        return when (_routingMode) {
            RoutingMode.LOCAL -> selectLocalProvider()
            RoutingMode.CLOUD -> selectCloudProvider()
            RoutingMode.AUTO -> selectAutoProvider()
        }
    }

    private suspend fun selectAutoProvider(): ProviderSelection {
        val networkAvailable = networkMonitor.isNetworkAvailable()

        return if (networkAvailable) {
            // Network available - use cloud provider
            ProviderSelection.Selected(cloudProvider, RoutingMode.CLOUD)
        } else {
            // Network unavailable - try local provider
            if (localProvider.isAvailable()) {
                ProviderSelection.Selected(localProvider, RoutingMode.LOCAL)
            } else {
                ProviderSelection.Unavailable(
                    reason = "No providers available"
                )
            }
        }
    }
}
```

### AUTO Mode Behavior

| Network | Local Available | Selected Provider |
|---------|----------------|-------------------|
| ✅ Available | ✅ Yes | Cloud |
| ✅ Available | ❌ No | Cloud |
| ❌ Unavailable | ✅ Yes | Local |
| ❌ Unavailable | ❌ No | None (Error) |

## ChatViewModel Implementation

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
    val statusMessage: String = ""
)
```

### Message Flow

```kotlin
fun sendMessage() {
    val text = _uiState.value.inputText.trim()
    if (text.isEmpty() || _uiState.value.isGenerating) return

    // Add user message
    conversationMemory.addUserMessage(text)

    // Clear input and start generation
    _uiState.value = _uiState.value.copy(
        inputText = "",
        isGenerating = true
    )

    // Generate response
    generationJob = coroutineScope.launch {
        modelRouter.generateStream(conversationMemory.contextMessages)
            .catch { error -> handleError(error) }
            .collect { token -> handleToken(token) }

        handleGenerationComplete()
    }
}
```

## Koin Dependency Injection

### Common Module

```kotlin
val appModule: Module = module {
    // Local provider for on-device inference
    single<LLMProvider>(named("local")) {
        CactusLocalProvider(
            modelPath = getProperty("model_path", DEFAULT_MODEL_PATH),
            contextSize = getProperty("context_size", DEFAULT_CONTEXT_SIZE)
        )
    }

    // Cloud provider for remote inference
    single<LLMProvider>(named("cloud")) {
        OllamaCloudProvider(
            baseUrl = getProperty("base_url", DEFAULT_BASE_URL),
            apiKey = getPropertyOrNull("api_key"),
            modelName = getProperty("model_name", DEFAULT_MODEL_NAME)
        )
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
            networkMonitor = get()
        )
    }
}
```

### Android Module

```kotlin
object AndroidKoinModule {
    fun create(context: android.content.Context): Module {
        val networkMonitor = NetworkMonitorFactory.withContext(context)

        return module {
            single<NetworkMonitor> { networkMonitor }
        }
    }
}
```

### iOS Module

```kotlin
object IosKoinModule {
    fun create(): Module {
        val networkMonitor = NetworkMonitorFactory().create()

        return module {
            single<NetworkMonitor> { networkMonitor }
        }
    }
}
```

## Provider Selection Flow

```
User sends message
        │
        ▼
ChatViewModel.sendMessage()
        │
        ▼
ModelRouter.selectProvider()
        │
        ├─── LOCAL ────► selectLocalProvider()
        │                      │
        │                      ▼
        │                 isAvailable()?
        │                      │
        │                 ┌────┴────┐
        │                 ▼         ▼
        │              Yes         No
        │               │          │
        │               ▼          ▼
        │         Selected     Unavailable
        │
        ├─── CLOUD ────► selectCloudProvider()
        │                      │
        │                      ▼
        │                 isNetworkAvailable()?
        │                      │
        │                 ┌────┴────┐
        │                 ▼         ▼
        │              Yes         No
        │               │          │
        │               ▼          ▼
        │         Selected     Unavailable
        │                    (fallback: LOCAL)
        │
        └─── AUTO ────► selectAutoProvider()
                              │
                              ▼
                       isNetworkAvailable()?
                              │
                         ┌────┴────┐
                         ▼         ▼
                      Yes         No
                       │          │
                       ▼          ▼
                   Cloud      Local (if available)
```

## Usage Examples

### Initialize with Koin

```kotlin
// Android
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

// iOS
fun initKoin() {
    startKoin {
        modules(IosKoinModule.create())
        modules(AppModule.appModule)
    }
}
```

### Use ChatViewModel

```kotlin
class ChatScreen(viewModel: ChatViewModel) {
    val uiState by viewModel.uiState.collectAsState()

    Column {
        // Message list
        LazyColumn {
            items(uiState.messages) { message ->
                when (message) {
                    is UserMessage -> UserMessageBubble(message.content)
                    is AssistantMessage -> AssistantMessageBubble(message.content)
                }
            }
        }

        // Streaming response
        if (uiState.streamingResponse.isNotEmpty()) {
            Text(uiState.streamingResponse)
        }

        // Input field
        TextField(
            value = uiState.inputText,
            onValueChange = { viewModel.updateInputText(it) }
        )

        // Send button
        Button(
            onClick = { viewModel.sendMessage() },
            enabled = !uiState.isGenerating && uiState.isModelReady
        ) {
            Text("Send")
        }

        // Routing mode selector
        Row {
            RoutingMode.values().forEach { mode ->
                RadioButton(
                    selected = uiState.routingMode == mode,
                    onClick = { viewModel.setRoutingMode(mode) }
                )
                Text(mode.name)
            }
        }
    }
}
```

### Direct ModelRouter Usage

```kotlin
// Get ModelRouter from Koin
val modelRouter: ModelRouter = get()

// Initialize with config
modelRouter.loadProvider(InferenceConfig(
    temperature = 0.7,
    maxTokens = 2048
))

// Generate response
modelRouter.generateStream(messages)
    .collect { token ->
        println("Token: $token")
    }

// Get status
println(modelRouter.getStatusDescription())
// Output: "Network: Connected | Provider: cloud | Mode: AUTO"
```

## Build Status

- ✅ `shared:compileDebugKotlinAndroid` - Successful
- ✅ `shared:testDebugUnitTest` - All tests pass (37 tests total)

## Test Coverage

### ModelRouterTest (14 tests)

| Test | Description |
|------|-------------|
| testDefaultRoutingMode | Verifies AUTO is default mode |
| testSetRoutingMode | Tests mode switching |
| testSelectLocalProvider | LOCAL mode selection |
| testSelectCloudProvider | CLOUD mode selection |
| testAutoModeSelectsCloudWhenNetworkAvailable | AUTO → Cloud with network |
| testAutoModeSelectsLocalWhenNetworkUnavailable | AUTO → Local without network |
| testLocalUnavailableWhenNotLoaded | Error when local unavailable |
| testCloudUnavailableWhenNoNetwork | Error with fallback when no network |
| testAutoModeBothUnavailable | Error when all providers unavailable |
| testLoadProvider | Provider initialization |
| testGetStatusDescription | Status string generation |
| testProviderSelectionDataClass | Selection data class |
| testProviderSelectionUnavailable | Unavailable selection |
| testRoutingModeEnumValues | Enum values verification |

### ChatViewModelTest (15 tests)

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

### NetworkMonitorTest (8 tests)

| Test | Description |
|------|-------------|
| testNetworkStatusValues | Enum values verification |
| testNetworkStatusAvailable | AVAILABLE status |
| testNetworkStatusUnavailable | UNAVAILABLE status |
| testNetworkStatusUnknown | UNKNOWN status |
| testBaseNetworkMonitorInitialState | Initial status is UNKNOWN |
| testBaseNetworkMonitorSetStatus | Status updates |
| testBaseNetworkMonitorIsAvailable | Availability check |
| testBaseNetworkMonitorStartStop | Start/stop lifecycle |

## Notes

- NetworkMonitor uses `ConnectivityManager.NetworkCallback` on Android for real-time updates
- NetworkMonitor uses `NWPathMonitor` on iOS for efficient network status tracking
- ChatViewModel manages conversation memory internally with configurable system prompt
- ModelRouter caches selected provider for performance
- All platform-specific code uses expect/actual pattern for KMP compatibility
- Koin DI supports both Android Context injection and iOS direct instantiation

## Sources

- [Android ConnectivityManager](https://developer.android.com/reference/android/net/ConnectivityManager)
- [Apple Network Framework](https://developer.apple.com/documentation/network)
- [Koin Dependency Injection](https://insert-koin.io/)
- [Kotlin Flow](https://kotlinlang.org/docs/flow.html)