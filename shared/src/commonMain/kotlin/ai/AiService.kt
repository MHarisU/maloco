package ai

import kotlinx.coroutines.flow.Flow
import models.ConversationMessage
import models.InferenceConfig
import models.ModelCapabilities

/**
 * Mode of inference for the LLM provider
 */
enum class InferenceMode {
    /**
     * Run inference locally on device
     */
    LOCAL,

    /**
     * Run inference via cloud API
     */
    CLOUD,

    /**
     * Automatically select best available mode
     * (prefers LOCAL, falls back to CLOUD)
     */
    AUTO
}

/**
 * Result of a model loading operation
 */
sealed class LoadResult {
    data class Success(val modelInfo: ModelInfo) : LoadResult()
    data class Error(val message: String, val cause: Throwable? = null) : LoadResult()
}

/**
 * Information about a loaded model
 */
data class ModelInfo(
    val name: String,
    val provider: String,
    val capabilities: ModelCapabilities,
    val contextWindowSize: Int
)

/**
 * Provider state for lifecycle management
 */
enum class ProviderState {
    UNINITIALIZED,
    LOADING,
    READY,
    ERROR,
    UNLOADED
}

/**
 * Core interface for LLM providers.
 * Abstracts over local and cloud-based AI models.
 *
 * All implementations must be thread-safe and support
 * concurrent generation requests.
 */
interface LLMProvider {
    /**
     * Unique identifier for this provider
     */
    val providerId: String

    /**
     * Current state of the provider
     */
    val state: ProviderState

    /**
     * Load the model into memory.
     * Must be called before generateStream().
     *
     * @param config Optional inference configuration
     * @return LoadResult indicating success or failure
     */
    suspend fun loadModel(config: InferenceConfig = InferenceConfig()): LoadResult

    /**
     * Generate a streaming response from the LLM.
     *
     * Yields tokens as they are generated, allowing for
     * real-time UI updates. The flow completes when the
     * response is finished.
     *
     * @param messages The conversation history to use as context
     * @return Flow of token strings as they are generated
     * @throws IllegalStateException if model is not loaded
     */
    fun generateStream(messages: List<ConversationMessage>): Flow<String>

    /**
     * Unload the model and release resources.
     * Safe to call multiple times.
     */
    suspend fun unload()

    /**
     * Check if this provider is available on the current platform.
     * Useful for LOCAL mode providers that require specific hardware.
     */
    suspend fun isAvailable(): Boolean

    /**
     * Get tokens per second from last generation.
     * Returns null if no generation occurred or metric unavailable.
     */
    fun getLastTokensPerSecond(): Double? = null

    /**
     * Get performance statistics from the last generation.
     * Returns null if no generation occurred or metrics unavailable.
     */
    fun getPerformanceStats(): PerformanceStats? = null
}

/**
 * Performance statistics from a generation.
 */
data class PerformanceStats(
    val tokensPerSecond: Double,
    val totalTokens: Int,
    val totalDurationMs: Long,
    val timeToFirstTokenMs: Long? = null
)

/**
 * Sealed class for LLM-related errors
 */
sealed class LLMError {
    abstract val message: String
    abstract val cause: Throwable?

    /**
     * Model not loaded error
     */
    data class ModelNotLoaded(
        val providerId: String
    ) : LLMError() {
        override val message: String = "Model not loaded for provider: $providerId"
        override val cause: Throwable? = null
    }

    /**
     * Generation failure error
     */
    data class GenerationFailed(
        override val message: String,
        override val cause: Throwable? = null
    ) : LLMError()

    /**
     * Provider unavailable error
     */
    data class ProviderUnavailable(
        val providerId: String,
        val reason: String
    ) : LLMError() {
        override val message: String = "Provider $providerId unavailable: $reason"
        override val cause: Throwable? = null
    }

    /**
     * Generic LLM error
     */
    data class Generic(
        override val message: String,
        override val cause: Throwable? = null
    ) : LLMError()
}

/**
 * Exception wrapper for LLM errors (for throwing)
 */
class LLMException(
    val error: LLMError
) : Exception(error.message, error.cause) {
    constructor(message: String, cause: Throwable? = null) : this(LLMError.Generic(message, cause))
}