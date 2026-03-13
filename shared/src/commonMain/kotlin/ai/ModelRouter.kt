package ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import models.ConversationMessage
import models.InferenceConfig
import network.NetworkMonitor
import network.NetworkStatus

/**
 * Routing mode for LLM provider selection
 */
enum class RoutingMode {
    /**
     * Always use local (on-device) provider
     */
    LOCAL,

    /**
     * Always use cloud provider
     */
    CLOUD,

    /**
     * Automatically select provider based on conditions:
     * - If network available → cloud
     * - If network unavailable → local (if available)
     */
    AUTO
}

/**
 * Result of provider selection
 */
sealed class ProviderSelection {
    data class Selected(val provider: LLMProvider, val mode: RoutingMode) : ProviderSelection()
    data class Unavailable(val reason: String, val fallbackMode: RoutingMode? = null) : ProviderSelection()
}

/**
 * Routes LLM requests to appropriate providers based on routing mode.
 *
 * Supports LOCAL, CLOUD, and AUTO routing modes with automatic fallback
 * when the preferred provider is unavailable.
 *
 * @property localProvider On-device LLM provider (CactusLocalProvider)
 * @property cloudProvider Cloud LLM provider (OllamaCloudProvider)
 * @property networkMonitor Network connectivity monitor
 */
class ModelRouter(
    private val localProvider: LLMProvider,
    private val cloudProvider: LLMProvider,
    private val networkMonitor: NetworkMonitor,
    initialRoutingMode: RoutingMode = RoutingMode.AUTO
) {
    /**
     * Current routing mode
     */
    private var _routingMode: RoutingMode = initialRoutingMode
    val routingMode: RoutingMode get() = _routingMode

    /**
     * Currently selected provider (cached for performance)
     */
    private var _selectedProvider: LLMProvider? = null

    /**
     * Whether the router has been initialized
     */
    private var _isInitialized: Boolean = false
    val isInitialized: Boolean get() = _isInitialized

    companion object {
        /**
         * Default routing mode
         */
        val DEFAULT_ROUTING_MODE: RoutingMode = RoutingMode.AUTO
    }

    /**
     * Set the routing mode.
     *
     * @param mode The routing mode to use
     */
    fun setRoutingMode(mode: RoutingMode) {
        _routingMode = mode
        _selectedProvider = null // Clear cached selection
    }

    /**
     * Select the appropriate provider based on current routing mode.
     *
     * @return ProviderSelection indicating which provider to use
     */
    suspend fun selectProvider(): ProviderSelection {
        return when (_routingMode) {
            RoutingMode.LOCAL -> selectLocalProvider()
            RoutingMode.CLOUD -> selectCloudProvider()
            RoutingMode.AUTO -> selectAutoProvider()
        }
    }

    /**
     * Load the selected provider with configuration.
     *
     * @param config Inference configuration
     * @return LoadResult from the loaded provider
     */
    suspend fun loadProvider(config: InferenceConfig = InferenceConfig()): LoadResult {
        val selection = selectProvider()

        return when (selection) {
            is ProviderSelection.Selected -> {
                _selectedProvider = selection.provider
                _isInitialized = true
                selection.provider.loadModel(config)
            }
            is ProviderSelection.Unavailable -> {
                LoadResult.Error(
                    message = "No provider available: ${selection.reason}",
                    cause = null
                )
            }
        }
    }

    /**
     * Generate a streaming response using the selected provider.
     *
     * @param messages Conversation history
     * @return Flow of generated tokens
     * @throws LLMException if no provider is loaded
     */
    fun generateStream(messages: List<ConversationMessage>): Flow<String> {
        val provider = _selectedProvider
            ?: throw LLMException(LLMError.ModelNotLoaded("ModelRouter"))

        return provider.generateStream(messages)
            .onCompletion { error ->
                if (error != null) {
                    println("[ModelRouter] Generation completed with error: ${error.message}")
                }
            }
    }

    /**
     * Unload the current provider and release resources.
     */
    suspend fun unload() {
        _selectedProvider?.unload()
        _selectedProvider = null
        _isInitialized = false
    }

    /**
     * Get the current provider info.
     *
     * @return ModelInfo if a provider is loaded, null otherwise
     */
    fun getCurrentProviderInfo(): ModelInfo? {
        return when (val provider = _selectedProvider) {
            is CactusLocalProvider -> ModelInfo(
                name = "Qwen3.5-0.8B",
                provider = provider.providerId,
                capabilities = models.ModelCapabilities(
                    supportsStreaming = true,
                    supportsSystemPrompt = true,
                    supportsVision = false,
                    supportsFunctionCalling = true
                ),
                contextWindowSize = CactusLocalProvider.DEFAULT_CONTEXT_SIZE
            )
            is LlamaCppProvider -> ModelInfo(
                name = "Qwen3.5-0.8B",
                provider = provider.providerId,
                capabilities = models.ModelCapabilities(
                    supportsStreaming = true,
                    supportsSystemPrompt = true,
                    supportsVision = false,
                    supportsFunctionCalling = false
                ),
                contextWindowSize = LlamaCppProvider.DEFAULT_CONTEXT_SIZE
            )
            is CompositeLocalProvider -> ModelInfo(
                name = "Qwen3.5-0.8B",
                provider = provider.providerId,
                capabilities = models.ModelCapabilities(
                    supportsStreaming = true,
                    supportsSystemPrompt = true,
                    supportsVision = false,
                    supportsFunctionCalling = true // Assume best-case for composite
                ),
                contextWindowSize = CactusLocalProvider.DEFAULT_CONTEXT_SIZE
            )
            is OllamaCloudProvider -> ModelInfo(
                name = OllamaCloudProvider.DEFAULT_MODEL,
                provider = provider.providerId,
                capabilities = models.ModelCapabilities(
                    supportsStreaming = true,
                    supportsSystemPrompt = true,
                    supportsVision = false,
                    supportsFunctionCalling = false
                ),
                contextWindowSize = 4096
            )
            else -> null
        }
    }

    /**
     * Get tokens per second from the last generation.
     *
     * @return Tokens per second, or null if no generation occurred
     */
    fun getLastTokensPerSecond(): Double? {
        return _selectedProvider?.getLastTokensPerSecond()
    }

    /**
     * Get performance statistics from the last generation.
     *
     * @return PerformanceStats or null if no generation occurred
     */
    fun getPerformanceStats(): PerformanceStats? {
        return _selectedProvider?.getPerformanceStats()
    }

    // Private helper methods

    private suspend fun selectLocalProvider(): ProviderSelection {
        return if (localProvider.isAvailable()) {
            ProviderSelection.Selected(localProvider, RoutingMode.LOCAL)
        } else {
            ProviderSelection.Unavailable(
                reason = "Local provider is not available. Model may not be downloaded.",
                fallbackMode = null
            )
        }
    }

    private suspend fun selectCloudProvider(): ProviderSelection {
        return if (networkMonitor.isNetworkAvailable()) {
            ProviderSelection.Selected(cloudProvider, RoutingMode.CLOUD)
        } else {
            ProviderSelection.Unavailable(
                reason = "Network unavailable for cloud provider",
                fallbackMode = RoutingMode.LOCAL
            )
        }
    }

    private suspend fun selectAutoProvider(): ProviderSelection {
        // AUTO mode: prefer cloud when network is available, fallback to local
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
                    reason = "No providers available: network unavailable and local model not loaded",
                    fallbackMode = null
                )
            }
        }
    }

    /**
     * Get a description of the current routing state.
     */
    fun getStatusDescription(): String {
        val networkStatus = networkMonitor.networkStatus.value
        val networkStr = when (networkStatus) {
            NetworkStatus.AVAILABLE -> "Network: Connected"
            NetworkStatus.UNAVAILABLE -> "Network: Disconnected"
            NetworkStatus.UNKNOWN -> "Network: Unknown"
        }

        val providerStr = when (val provider = _selectedProvider) {
            null -> "Provider: None selected"
            else -> "Provider: ${provider.providerId}"
        }

        return "$networkStr | $providerStr | Mode: ${_routingMode.name}"
    }
}