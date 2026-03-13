package ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import models.ConversationMessage
import models.UserMessage
import models.AssistantMessage
import models.SystemMessage

/**
 * Android-specific implementation of LlamaEngine using llamacpp-kotlin library.
 *
 * This implementation wraps the llamacpp-kotlin bindings to provide
 * cross-architecture LLM inference on Android devices, supporting both
 * ARM (arm64-v8a) and x86/x86_64 architectures.
 */
class AndroidLlamaEngine(
    private val modelPath: String,
    private val contextSize: Int,
    private val threads: Int
) : LlamaEngine {

    private var llamaContext: Any? = null
    private var isInitialized = false

    companion object {
        private const val TAG = "AndroidLlamaEngine"
    }

    override suspend fun initialize(): InitializationResult {
        return withContext(Dispatchers.IO) {
            try {
                // Try to load the llamacpp-kotlin classes
                val llamaContextClass = Class.forName("io.github.ljcamargo.llamacpp.LlamaContext")
                val llamaConfigClass = Class.forName("io.github.ljcamargo.llamacpp.LlamaConfig")

                // Create config using reflection
                // LlamaConfig(modelPath = "...", contextSize = ..., threads = ...)
                val configConstructor = llamaConfigClass.getConstructor(
                    String::class.java,  // modelPath
                    Int::class.java,     // contextSize
                    Int::class.java      // threads
                )
                val config = configConstructor.newInstance(modelPath, contextSize, threads)

                // Create LlamaContext
                val contextConstructor = llamaContextClass.getConstructor()
                val context = contextConstructor.newInstance()

                // Load model: context.loadModel(config)
                val loadModelMethod = llamaContextClass.getMethod("loadModel", llamaConfigClass)
                @Suppress("UNCHECKED_CAST")
                val loadResult = loadModelMethod.invoke(context, config) as? Boolean ?: false

                if (loadResult) {
                    llamaContext = context
                    isInitialized = true
                    Log.i(TAG, "llama.cpp engine initialized successfully for model: $modelPath")
                    InitializationResult(success = true)
                } else {
                    Log.e(TAG, "Failed to load model: $modelPath")
                    InitializationResult(success = false, error = "Model loading returned false")
                }
            } catch (e: ClassNotFoundException) {
                Log.e(TAG, "llamacpp-kotlin library not found", e)
                InitializationResult(
                    success = false,
                    error = "llamacpp-kotlin library not found. Ensure dependency is added."
                )
            } catch (e: UnsatisfiedLinkError) {
                Log.e(TAG, "Native library not available for this architecture", e)
                InitializationResult(
                    success = false,
                    error = "Native library not available: ${e.message}"
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize llama.cpp engine", e)
                InitializationResult(success = false, error = e.message)
            }
        }
    }

    override suspend fun generateCompletion(
        messages: List<ConversationMessage>,
        onToken: (String) -> Unit
    ): String {
        if (!isInitialized || llamaContext == null) {
            throw IllegalStateException("LlamaEngine not initialized")
        }

        return withContext(Dispatchers.IO) {
            try {
                val context = llamaContext!!
                val llamaContextClass = Class.forName("io.github.ljcamargo.llamacpp.LlamaContext")

                // Convert messages to llama.cpp format
                // LlamaMessage(role = "...", content = "...")
                val messageClass = Class.forName("io.github.ljcamargo.llamacpp.LlamaMessage")
                val messageConstructor = messageClass.getConstructor(String::class.java, String::class.java)

                @Suppress("UNCHECKED_CAST")
                val llamaMessages = messages.map { msg ->
                    val role = when (msg) {
                        is UserMessage -> "user"
                        is AssistantMessage -> "assistant"
                        is SystemMessage -> "system"
                        else -> "user"
                    }
                    messageConstructor.newInstance(role, msg.content)
                } as List<Any>

                // Generate completion with streaming callback
                // generateCompletion(messages, onToken: (String) -> Unit)
                val fullResponse = StringBuilder()

                // Use reflection to call generateCompletion
                // The method signature varies by llamacpp-kotlin version
                // Try to find the appropriate method
                val methods = llamaContextClass.methods
                var generateMethod: java.lang.reflect.Method? = null
                for (method in methods) {
                    if (method.name == "generateCompletion" || method.name == "generate") {
                        generateMethod = method
                        break
                    }
                }

                if (generateMethod != null) {
                    // Try to invoke with callback
                    try {
                        // Create a callback that captures tokens
                        val callback = object : (String) -> Unit {
                            override fun invoke(token: String) {
                                if (token.isNotEmpty()) {
                                    fullResponse.append(token)
                                    onToken(token)
                                }
                            }
                        }

                        // Invoke the method
                        // The exact parameters depend on llamacpp-kotlin API
                        @Suppress("UNCHECKED_CAST")
                        when (generateMethod.parameterCount) {
                            2 -> {
                                // generateCompletion(messages, callback)
                                generateMethod.invoke(context, llamaMessages, callback)
                            }
                            1 -> {
                                // generateCompletion(messages) - returns full response
                                val result = generateMethod.invoke(context, llamaMessages) as? String ?: ""
                                // Emit the full response as a single token
                                if (result.isNotEmpty()) {
                                    fullResponse.append(result)
                                    onToken(result)
                                }
                            }
                            else -> {
                                // Fallback: try with varargs or other signatures
                                Log.w(TAG, "Unexpected generateCompletion signature, trying fallback")
                                generateMethod.invoke(context, llamaMessages)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error during generation", e)
                        throw e
                    }
                } else {
                    // Method not found, try alternative approach
                    Log.e(TAG, "generateCompletion method not found on LlamaContext")
                    throw IllegalStateException("generateCompletion method not found")
                }

                fullResponse.toString()
            } catch (e: Exception) {
                Log.e(TAG, "Generation failed", e)
                throw e
            }
        }
    }

    override fun unload() {
        try {
            llamaContext?.let { context ->
                val llamaContextClass = Class.forName("io.github.ljcamargo.llamacpp.LlamaContext")
                val unloadMethod = llamaContextClass.getMethod("unload")
                unloadMethod.invoke(context)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during unload", e)
        } finally {
            llamaContext = null
            isInitialized = false
        }
    }
}

/**
 * Platform-specific factory function for Android.
 * Creates an Android-specific LlamaEngine using llamacpp-kotlin.
 */
actual fun createLlamaEngine(
    modelPath: String,
    contextSize: Int,
    threads: Int
): LlamaEngine {
    return AndroidLlamaEngine(modelPath, contextSize, threads)
}