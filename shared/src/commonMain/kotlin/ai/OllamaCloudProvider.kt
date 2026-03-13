package ai

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import models.ConversationMessage
import models.InferenceConfig
import models.ModelCapabilities
import network.OllamaChatRequest
import network.OllamaMessage
import network.OllamaOptions

/**
 * Cloud-based LLM provider using the Ollama API.
 *
 * Supports streaming responses via Kotlin Flow for real-time token generation.
 * Compatible with both Android and iOS platforms via Ktor HTTP client.
 *
 * @param baseUrl The base URL of the Ollama server (default: localhost)
 * @param apiKey Optional API key for authentication (stored securely)
 * @param modelName The model to use for inference
 */
class OllamaCloudProvider(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val apiKey: String? = null,
    private val modelName: String = DEFAULT_MODEL
) : LLMProvider {

    /**
     * HTTP client configured for Ollama API communication
     */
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
                logger = object : Logger {
                    override fun log(message: String) {
                        println("[OllamaCloudProvider] $message")
                    }
                }
            }
            defaultRequest {
                contentType(ContentType.Application.Json)
                apiKey?.let { header("Authorization", "Bearer $it") }
            }
        }
    }

    /**
     * Current provider state
     */
    private var _state: ProviderState = ProviderState.UNINITIALIZED

    override val providerId: String = PROVIDER_ID

    override val state: ProviderState
        get() = _state

    /**
     * Current inference configuration
     */
    private var currentConfig: InferenceConfig? = null

    /**
     * Performance metrics from last generation
     */
    private var lastTokensPerSecond: Double? = null
    private var lastTotalTokens: Int = 0
    private var lastTotalDurationMs: Long = 0L
    private var timeToFirstTokenMs: Long? = null

    /**
     * Cache for converted message formats to avoid repeated map operations
     */
    private val messageCache = MessageFormatCache<OllamaMessage> { message ->
        OllamaMessage(
            role = when (message) {
                is models.UserMessage -> "user"
                is models.AssistantMessage -> "assistant"
                is models.SystemMessage -> "system"
            },
            content = message.content
        )
    }

    companion object {
        /**
         * Provider identifier
         */
        const val PROVIDER_ID = "ollama-cloud"

        /**
         * Default Ollama server URL
         */
        const val DEFAULT_BASE_URL = "http://localhost:11434"

        /**
         * Default model to use
         */
        const val DEFAULT_MODEL = "glm-5:cloud"

        /**
         * API endpoint for chat completions
         */
        const val CHAT_ENDPOINT = "/api/chat"
    }

    override suspend fun loadModel(config: InferenceConfig): LoadResult {
        return try {
            withContext(Dispatchers.IO) {
                _state = ProviderState.LOADING

                // Verify the model is available on the server
                val isAvailable = checkModelAvailability()

                if (!isAvailable) {
                    _state = ProviderState.ERROR
                    return@withContext LoadResult.Error(
                        message = "Model '$modelName' is not available on the Ollama server at $baseUrl",
                        cause = null
                    )
                }

                currentConfig = config
                _state = ProviderState.READY

                LoadResult.Success(
                    ModelInfo(
                        name = modelName,
                        provider = providerId,
                        capabilities = ModelCapabilities(
                            supportsStreaming = true,
                            supportsSystemPrompt = true,
                            supportsVision = false,
                            supportsFunctionCalling = false
                        ),
                        contextWindowSize = 8192 // Default context window for most models
                    )
                )
            }
        } catch (e: Exception) {
            _state = ProviderState.ERROR
            logError("Failed to load model", e)
            LoadResult.Error(
                message = "Failed to load model: ${e.message}",
                cause = e
            )
        }
    }

    override fun generateStream(messages: List<ConversationMessage>): Flow<String> = flow {
        if (_state != ProviderState.READY) {
            throw LLMException(LLMError.ModelNotLoaded(providerId))
        }

        val config = currentConfig ?: InferenceConfig()

        // Convert messages to Ollama format (using cache)
        val ollamaMessages = messageCache.convertBatch(messages)

        val request = OllamaChatRequest(
            model = modelName,
            messages = ollamaMessages,
            stream = true,
            options = OllamaOptions(
                temperature = config.temperature,
                numPredict = config.maxTokens,
                topP = config.topP,
                topK = config.topK,
                stop = config.stopSequences.takeIf { it.isNotEmpty() }
            )
        )

        // Track performance metrics
        val generationStartTime = System.currentTimeMillis()
        var tokenCount = 0
        var firstTokenTime: Long? = null

        try {
            val response: HttpResponse = httpClient.post("$baseUrl$CHAT_ENDPOINT") {
                setBody(request)
            }

            // Process the streaming response
            val channel: ByteReadChannel = response.bodyAsChannel()
            val accumulatedContent = StringBuilder()

            while (!channel.isClosedForRead) {
                val line = channel.readUTF8Line() ?: break

                if (line.isBlank()) continue

                // Parse the JSON chunk
                val jsonLine = line.trim()
                if (jsonLine.startsWith("{") && jsonLine.endsWith("}")) {
                    try {
                        val responseObj = Json.parseToJsonElement(jsonLine).jsonObject
                        val messageObj = responseObj["message"]?.jsonObject
                        val contentElement = messageObj?.get("content")

                        val content = contentElement?.jsonPrimitive?.content

                        if (content != null && content.isNotEmpty()) {
                            accumulatedContent.append(content)
                            tokenCount++
                            // Track time to first token
                            if (firstTokenTime == null) {
                                firstTokenTime = System.currentTimeMillis()
                            }
                            emit(content)
                        }

                        // Check if done
                        val doneElement = responseObj["done"]
                        val done = doneElement?.jsonPrimitive?.content?.toBoolean() ?: false
                        if (done) {
                            // Calculate performance metrics
                            val elapsedMs = System.currentTimeMillis() - generationStartTime
                            if (tokenCount > 0 && elapsedMs > 0) {
                                lastTokensPerSecond = (tokenCount * 1000.0) / elapsedMs
                                lastTotalTokens = tokenCount
                                lastTotalDurationMs = elapsedMs
                                timeToFirstTokenMs = firstTokenTime?.let { it - generationStartTime }
                            }
                            break
                        }
                    } catch (e: Exception) {
                        logError("Failed to parse streaming response: $jsonLine", e)
                    }
                }
            }
        } catch (e: Exception) {
            logError("Network error during generation", e)
            throw LLMException(LLMError.GenerationFailed(
                message = "Network error during generation: ${e.message}",
                cause = e
            ))
        }
    }

    override suspend fun unload() {
        _state = ProviderState.UNLOADED
        currentConfig = null
        lastTokensPerSecond = null
        lastTotalTokens = 0
        lastTotalDurationMs = 0
        timeToFirstTokenMs = null
        messageCache.clear()
        httpClient.close()
    }

    /**
     * Get tokens per second from the last generation.
     *
     * @return Tokens per second, or null if no generation has occurred
     */
    override fun getLastTokensPerSecond(): Double? {
        return lastTokensPerSecond
    }

    /**
     * Get performance statistics from the last generation.
     *
     * @return PerformanceStats or null if no generation occurred
     */
    override fun getPerformanceStats(): PerformanceStats? {
        val tps = lastTokensPerSecond ?: return null
        return PerformanceStats(
            tokensPerSecond = tps,
            totalTokens = lastTotalTokens,
            totalDurationMs = lastTotalDurationMs,
            timeToFirstTokenMs = timeToFirstTokenMs
        )
    }

    override suspend fun isAvailable(): Boolean {
        return try {
            withContext(Dispatchers.IO) {
                checkModelAvailability()
            }
        } catch (e: Exception) {
            logError("Provider availability check failed", e)
            false
        }
    }

    /**
     * Check if the configured model is available on the Ollama server.
     */
    private suspend fun checkModelAvailability(): Boolean {
        return try {
            // Ollama doesn't have a simple availability endpoint,
            // so we attempt a minimal request to verify connectivity
            val testRequest = OllamaChatRequest(
                model = modelName,
                messages = listOf(OllamaMessage(role = "user", content = "test")),
                stream = false
            )

            val response: HttpResponse = httpClient.post("$baseUrl$CHAT_ENDPOINT") {
                setBody(testRequest)
            }

            response.status.value in 200..299
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Log an error message with optional exception details.
     */
    private fun logError(message: String, cause: Throwable?) {
        val causeMessage = cause?.message ?: "Unknown cause"
        println("[OllamaCloudProvider] ERROR: $message - $causeMessage")
        cause?.printStackTrace()
    }
}