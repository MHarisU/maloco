package ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import models.ConversationMessage
import models.InferenceConfig
import models.ModelCapabilities

/**
 * Local LLM provider using llama.cpp for cross-architecture on-device inference.
 *
 * Supports GGUF models running locally on Android devices with both ARM and x86
 * architectures. This provides broader emulator support compared to Cactus SDK
 * which only supports arm64-v8a.
 *
 * @param modelPath Path to the GGUF model file on device storage
 * @param contextSize Context window size (default: 2048 tokens)
 * @param threads Number of threads for inference (default: 4)
 */
class LlamaCppProvider(
    private val modelPath: String,
    private val contextSize: Int = DEFAULT_CONTEXT_SIZE,
    private val threads: Int = DEFAULT_THREADS
) : LLMProvider {

    /**
     * Platform-specific llama.cpp implementation
     */
    private var llamaEngine: LlamaEngine? = null

    /**
     * Current provider state
     */
    private var _state: ProviderState = ProviderState.UNINITIALIZED

    /**
     * Current inference configuration
     */
    private var currentConfig: InferenceConfig? = null

    /**
     * Performance metrics from last generation
     */
    private var lastTokensPerSecond: Double? = null
    private var generationStartTime: Long = 0L
    private var lastTokenCount: Int = 0

    override val providerId: String = PROVIDER_ID

    override val state: ProviderState
        get() = _state

    companion object {
        /**
         * Provider identifier
         */
        const val PROVIDER_ID = "llamacpp-local"

        /**
         * Default context window size in tokens
         */
        const val DEFAULT_CONTEXT_SIZE = 2048

        /**
         * Default number of threads for inference
         */
        const val DEFAULT_THREADS = 4

        /**
         * Default model name when using downloaded models
         */
        const val DEFAULT_MODEL_NAME = "Qwen3.5-0.8B"
    }

    override suspend fun loadModel(config: InferenceConfig): LoadResult {
        return try {
            withContext(Dispatchers.IO) {
                _state = ProviderState.LOADING

                // Create platform-specific engine
                val engine = createLlamaEngine(
                    modelPath = modelPath,
                    contextSize = contextSize,
                    threads = threads
                )

                // Initialize the model
                val initResult = engine.initialize()
                if (!initResult.success) {
                    _state = ProviderState.ERROR
                    return@withContext LoadResult.Error(
                        message = initResult.error ?: "Failed to initialize llama.cpp engine",
                        cause = null
                    )
                }

                llamaEngine = engine
                currentConfig = config
                _state = ProviderState.READY

                LoadResult.Success(
                    ModelInfo(
                        name = modelPath.substringAfterLast("/").removeSuffix(".gguf"),
                        provider = providerId,
                        capabilities = ModelCapabilities(
                            supportsStreaming = true,
                            supportsSystemPrompt = true,
                            supportsVision = false,
                            supportsFunctionCalling = false
                        ),
                        contextWindowSize = contextSize
                    )
                )
            }
        } catch (e: UnsatisfiedLinkError) {
            _state = ProviderState.ERROR
            logError("Native library not available for this architecture", e)
            LoadResult.Error(
                message = "llama.cpp not supported on this device: ${e.message}",
                cause = e
            )
        } catch (e: ClassNotFoundException) {
            _state = ProviderState.ERROR
            logError("llama.cpp library not found", e)
            LoadResult.Error(
                message = "llama.cpp library not found. This provider requires llamacpp-kotlin dependency.",
                cause = e
            )
        } catch (e: Exception) {
            _state = ProviderState.ERROR
            logError("Failed to load model from $modelPath", e)
            LoadResult.Error(
                message = "Failed to load model: ${e.message}",
                cause = e
            )
        }
    }

    override fun generateStream(messages: List<ConversationMessage>): Flow<String> = callbackFlow {
        if (_state != ProviderState.READY) {
            close(LLMException(LLMError.ModelNotLoaded(providerId)))
            return@callbackFlow
        }

        val engine = llamaEngine
        if (engine == null) {
            close(LLMException(LLMError.ModelNotLoaded(providerId)))
            return@callbackFlow
        }

        // Track generation start time
        generationStartTime = System.currentTimeMillis()
        lastTokenCount = 0

        try {
            // Use platform-specific streaming implementation
            engine.generateCompletion(
                messages = messages,
                onToken = { token ->
                    lastTokenCount++
                    trySend(token)
                }
            )

            // Calculate tokens per second
            val elapsedMs = System.currentTimeMillis() - generationStartTime
            if (elapsedMs > 0 && lastTokenCount > 0) {
                lastTokensPerSecond = (lastTokenCount * 1000.0) / elapsedMs
            }
        } catch (e: Exception) {
            logError("Generation failed", e)
            close(LLMException(LLMError.GenerationFailed(
                message = "Generation failed: ${e.message}",
                cause = e
            )))
        }

        close()
    }

    override suspend fun unload() {
        withContext(Dispatchers.IO) {
            llamaEngine?.unload()
            llamaEngine = null
            _state = ProviderState.UNLOADED
            currentConfig = null
            lastTokensPerSecond = null
            lastTokenCount = 0
        }
    }

    override suspend fun isAvailable(): Boolean {
        return try {
            // Check if the llama.cpp library is available
            val isLibraryLoaded = try {
                Class.forName("io.github.ljcamargo.llamacpp.LlamaLibrary")
                true
            } catch (e: ClassNotFoundException) {
                println("[LlamaCppProvider] llamacpp-kotlin library not found")
                false
            } catch (e: Error) {
                println("[LlamaCppProvider] Error loading llamacpp library: ${e.message}")
                false
            }

            if (!isLibraryLoaded) return false

            // Check if model file exists or if already loaded
            _state == ProviderState.READY || modelPath.isNotEmpty()
        } catch (e: Exception) {
            println("[LlamaCppProvider] isAvailable check failed: ${e.message}")
            false
        } catch (e: Error) {
            println("[LlamaCppProvider] isAvailable check failed with error: ${e.message}")
            false
        }
    }

    override fun getLastTokensPerSecond(): Double? {
        return lastTokensPerSecond
    }

    override fun getPerformanceStats(): PerformanceStats? {
        val tps = lastTokensPerSecond ?: return null
        return PerformanceStats(
            tokensPerSecond = tps,
            totalTokens = lastTokenCount,
            totalDurationMs = System.currentTimeMillis() - generationStartTime,
            timeToFirstTokenMs = null
        )
    }

    /**
     * Log an error message with optional exception details.
     */
    private fun logError(message: String, cause: Throwable?) {
        val causeMessage = cause?.message ?: "Unknown cause"
        println("[LlamaCppProvider] ERROR: $message - $causeMessage")
        cause?.printStackTrace()
    }
}

/**
 * Platform-specific llama.cpp engine interface.
 * Implemented differently on each platform (Android uses llamacpp-kotlin).
 */
interface LlamaEngine {
    /**
     * Initialize the llama.cpp engine with the configured model.
     *
     * @return InitializationResult indicating success or failure
     */
    suspend fun initialize(): InitializationResult

    /**
     * Generate a completion with streaming tokens.
     *
     * @param messages The conversation history
     * @param onToken Callback for each generated token
     * @return The complete response text
     */
    suspend fun generateCompletion(
        messages: List<ConversationMessage>,
        onToken: (String) -> Unit
    ): String

    /**
     * Unload the model and release resources.
     */
    fun unload()
}

/**
 * Result of engine initialization
 */
data class InitializationResult(
    val success: Boolean,
    val error: String? = null
)

/**
 * Platform-specific factory function to create a LlamaEngine.
 * Each platform provides its own implementation using available libraries.
 */
expect fun createLlamaEngine(
    modelPath: String,
    contextSize: Int,
    threads: Int
): LlamaEngine