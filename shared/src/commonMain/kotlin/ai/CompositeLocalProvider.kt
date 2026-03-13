package ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import models.ConversationMessage
import models.InferenceConfig
import models.ModelCapabilities

/**
 * Composite local provider that delegates to the first available local provider.
 *
 * This provider implements a fallback strategy for local LLM inference:
 * 1. CactusLocalProvider (preferred for arm64-v8a devices - optimized)
 * 2. LlamaCppProvider (fallback for x86/x86_64 emulators and other architectures)
 *
 * The provider selection happens at initialization and remains consistent
 * until unload() is called.
 *
 * @param providers List of local providers in priority order
 * @param providerPriority Map of provider IDs to priority (lower = higher priority)
 */
class CompositeLocalProvider(
    private val providers: List<LLMProvider>,
    private val providerPriority: Map<String, Int> = DEFAULT_PRIORITY
) : LLMProvider {

    /**
     * Currently active provider (selected from available providers)
     */
    private var activeProvider: LLMProvider? = null

    /**
     * Current state of the composite provider
     */
    private var _state: ProviderState = ProviderState.UNINITIALIZED

    /**
     * Mutex for thread-safe provider selection
     */
    private val mutex = Mutex()

    /**
     * Cache for which providers are available
     */
    private val availabilityCache = mutableMapOf<String, Boolean>()

    override val providerId: String = PROVIDER_ID

    override val state: ProviderState
        get() = _state

    companion object {
        /**
         * Provider identifier
         */
        const val PROVIDER_ID = "composite-local"

        /**
         * Default provider priority (lower = higher priority)
         */
        val DEFAULT_PRIORITY: Map<String, Int> = mapOf(
            CactusLocalProvider.PROVIDER_ID to 0,      // Highest priority
            LlamaCppProvider.PROVIDER_ID to 1          // Fallback
        )
    }

    /**
     * Select the best available provider from the list.
     *
     * @return The selected provider, or null if none available
     */
    private suspend fun selectProvider(): LLMProvider? {
        // Sort providers by priority (lower priority value = higher preference)
        val sortedProviders = providers.sortedBy { provider ->
            providerPriority[provider.providerId] ?: Int.MAX_VALUE
        }

        // Try each provider in priority order
        for (provider in sortedProviders) {
            // Check cache first
            val cachedAvailability = availabilityCache[provider.providerId]
            if (cachedAvailability == false) {
                println("[CompositeLocalProvider] Skipping ${provider.providerId} (cached as unavailable)")
                continue
            }

            // Check availability
            val isAvailable = try {
                provider.isAvailable()
            } catch (e: Exception) {
                println("[CompositeLocalProvider] Provider ${provider.providerId} availability check failed: ${e.message}")
                false
            }

            // Cache the result
            availabilityCache[provider.providerId] = isAvailable

            if (isAvailable) {
                println("[CompositeLocalProvider] Selected provider: ${provider.providerId}")
                return provider
            } else {
                println("[CompositeLocalProvider] Provider ${provider.providerId} is not available")
            }
        }

        println("[CompositeLocalProvider] No local providers available")
        return null
    }

    override suspend fun loadModel(config: InferenceConfig): LoadResult {
        return mutex.withLock {
            try {
                _state = ProviderState.LOADING

                // Select the best available provider
                val provider = selectProvider()

                if (provider == null) {
                    _state = ProviderState.ERROR
                    return@withLock LoadResult.Error(
                        message = "No local providers available. " +
                            "Cactus SDK requires arm64-v8a architecture, " +
                            "llama.cpp requires llamacpp-kotlin dependency.",
                        cause = null
                    )
                }

                // Load the model using the selected provider
                val result = provider.loadModel(config)

                when (result) {
                    is LoadResult.Success -> {
                        activeProvider = provider
                        _state = ProviderState.READY
                        println("[CompositeLocalProvider] Model loaded successfully using ${provider.providerId}")
                        LoadResult.Success(
                            ModelInfo(
                                name = result.modelInfo.name,
                                provider = providerId,  // Report as composite provider
                                capabilities = ModelCapabilities(
                                    supportsStreaming = result.modelInfo.capabilities.supportsStreaming,
                                    supportsSystemPrompt = result.modelInfo.capabilities.supportsSystemPrompt,
                                    supportsVision = result.modelInfo.capabilities.supportsVision,
                                    supportsFunctionCalling = result.modelInfo.capabilities.supportsFunctionCalling
                                ),
                                contextWindowSize = result.modelInfo.contextWindowSize
                            )
                        )
                    }
                    is LoadResult.Error -> {
                        _state = ProviderState.ERROR
                        // Cache this provider as unavailable
                        availabilityCache[provider.providerId] = false
                        println("[CompositeLocalProvider] Failed to load model with ${provider.providerId}: ${result.message}")
                        result
                    }
                }
            } catch (e: Exception) {
                _state = ProviderState.ERROR
                println("[CompositeLocalProvider] Error during model loading: ${e.message}")
                LoadResult.Error(
                    message = "Failed to load model: ${e.message}",
                    cause = e
                )
            }
        }
    }

    override fun generateStream(messages: List<ConversationMessage>): Flow<String> {
        val provider = activeProvider
            ?: throw LLMException(LLMError.ModelNotLoaded(providerId))

        return provider.generateStream(messages)
    }

    override suspend fun unload() {
        mutex.withLock {
            activeProvider?.unload()
            activeProvider = null
            _state = ProviderState.UNLOADED
            // Don't clear availability cache - providers may still be available for next load
        }
    }

    override suspend fun isAvailable(): Boolean {
        // Check if any provider is available
        return mutex.withLock {
            // If we already have an active provider, it's available
            if (activeProvider != null && _state == ProviderState.READY) {
                return@withLock true
            }

            // Check if any provider is available
            val provider = selectProvider()
            provider != null
        }
    }

    override fun getLastTokensPerSecond(): Double? {
        return activeProvider?.getLastTokensPerSecond()
    }

    override fun getPerformanceStats(): PerformanceStats? {
        return activeProvider?.getPerformanceStats()
    }

    /**
     * Get the currently active provider's ID.
     *
     * @return Provider ID if a provider is active, null otherwise
     */
    fun getActiveProviderId(): String? {
        return activeProvider?.providerId
    }

    /**
     * Get information about all configured providers.
     *
     * @return List of provider IDs in priority order
     */
    fun getConfiguredProviders(): List<String> {
        return providers.sortedBy { providerPriority[it.providerId] ?: Int.MAX_VALUE }
            .map { it.providerId }
    }

    /**
     * Clear the availability cache.
     * Call this when provider availability might have changed (e.g., after model download).
     */
    fun clearAvailabilityCache() {
        availabilityCache.clear()
    }
}