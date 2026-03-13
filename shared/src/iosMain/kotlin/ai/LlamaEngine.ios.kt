package ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import models.ConversationMessage
import platform.Foundation.NSLog

/**
 * iOS-specific stub implementation of LlamaEngine.
 *
 * Note: llamacpp-kotlin library is Android-only. On iOS, CactusLocalProvider
 * is used for local inference (arm64 devices and simulators).
 *
 * This implementation returns unavailable status to allow graceful fallback.
 */
class IosLlamaEngine(
    private val modelPath: String,
    private val contextSize: Int,
    private val threads: Int
) : LlamaEngine {

    companion object {
        private const val TAG = "IosLlamaEngine"
    }

    override suspend fun initialize(): InitializationResult {
        return withContext(Dispatchers.IO) {
            NSLog("[$TAG] llama.cpp provider not available on iOS. Use CactusLocalProvider instead.")
            InitializationResult(
                success = false,
                error = "llama.cpp provider not available on iOS. llamacpp-kotlin is an Android-only library."
            )
        }
    }

    override suspend fun generateCompletion(
        messages: List<ConversationMessage>,
        onToken: (String) -> Unit
    ): String {
        throw UnsupportedOperationException("llama.cpp provider not available on iOS")
    }

    override fun unload() {
        // No-op for stub implementation
    }
}

/**
 * Platform-specific factory function for iOS.
 * Returns a stub implementation that indicates unavailability.
 */
actual fun createLlamaEngine(
    modelPath: String,
    contextSize: Int,
    threads: Int
): LlamaEngine {
    return IosLlamaEngine(modelPath, contextSize, threads)
}