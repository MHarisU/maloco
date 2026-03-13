package network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Ollama API request/response DTOs.
 * Based on the Ollama REST API specification.
 */

/**
 * Request to generate a chat completion
 */
@Serializable
data class OllamaChatRequest(
    val model: String,
    val messages: List<OllamaMessage>,
    val stream: Boolean = true,
    val options: OllamaOptions? = null
)

/**
 * Chat message in Ollama format
 */
@Serializable
data class OllamaMessage(
    val role: String,
    val content: String
)

/**
 * Model generation options
 */
@Serializable
data class OllamaOptions(
    val temperature: Double? = null,
    @SerialName("num_predict")
    val numPredict: Int? = null,
    @SerialName("top_p")
    val topP: Double? = null,
    @SerialName("top_k")
    val topK: Int? = null,
    val stop: List<String>? = null
)

/**
 * Streaming response chunk from Ollama
 */
@Serializable
data class OllamaChatResponse(
    val model: String,
    @SerialName("created_at")
    val createdAt: String,
    val message: OllamaMessage? = null,
    val done: Boolean = false,
    @SerialName("total_duration")
    val totalDuration: Long? = null,
    @SerialName("eval_count")
    val evalCount: Int? = null,
    @SerialName("prompt_eval_count")
    val promptEvalCount: Int? = null
)

/**
 * Error response from Ollama
 */
@Serializable
data class OllamaError(
    val error: String
)

/**
 * Model information response
 */
@Serializable
data class OllamaModelInfo(
    val name: String,
    val size: Long? = null,
    val digest: String? = null,
    @SerialName("modified_at")
    val modifiedAt: String? = null
)