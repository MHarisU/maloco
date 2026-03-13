package ai

import android.os.Build
import android.util.Log
import di.AndroidKoinModule

/**
 * Factory for creating local LLM providers based on device architecture.
 *
 * Android devices support different CPU architectures:
 * - arm64-v8a: Most modern physical devices (preferred for Cactus SDK)
 * - armeabi-v7a: Older 32-bit ARM devices
 * - x86_64: Android emulators on Intel/AMD machines
 * - x86: Older Android emulators
 *
 * Cactus SDK only provides native libraries for arm64-v8a, so this factory
 * creates the appropriate fallback provider for other architectures.
 */
object LocalProviderFactory {

    private const val TAG = "LocalProviderFactory"

    /**
     * Create a list of available local providers in priority order.
     *
     * On arm64-v8a devices, CactusLocalProvider is created first (highest priority).
     * On other architectures, LlamaCppProvider is created as a fallback.
     *
     * @param modelPath Path to the GGUF model file
     * @param contextSize Context window size for inference
     * @param gpuLayers Number of GPU layers (Cactus-specific, ignored for llama.cpp)
     * @return List of providers in priority order (highest priority first)
     */
    fun createProviders(
        modelPath: String,
        contextSize: Int = CactusLocalProvider.DEFAULT_CONTEXT_SIZE,
        gpuLayers: Int = CactusLocalProvider.DEFAULT_GPU_LAYERS
    ): List<LLMProvider> {
        val providers = mutableListOf<LLMProvider>()
        val primaryAbi = getPrimaryAbi()

        Log.i(TAG, "Device primary ABI: $primaryAbi")
        Log.i(TAG, "All supported ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")

        // Check if Cactus is available (arm64-v8a only)
        val cactusAvailable = AndroidKoinModule.isCactusNativeAvailable()
        Log.i(TAG, "Cactus SDK available: $cactusAvailable")

        if (cactusAvailable) {
            Log.i(TAG, "Adding CactusLocalProvider (arm64-v8a optimized)")
            providers.add(
                CactusLocalProvider(
                    modelPath = modelPath,
                    contextSize = contextSize,
                    gpuLayers = gpuLayers
                )
            )
        }

        // Always add LlamaCppProvider as a fallback option
        // It supports all Android architectures
        val llamaCppAvailable = checkLlamaCppSupport()
        Log.i(TAG, "llama.cpp available: $llamaCppAvailable")

        if (llamaCppAvailable) {
            Log.i(TAG, "Adding LlamaCppProvider (cross-architecture fallback)")
            providers.add(
                LlamaCppProvider(
                    modelPath = modelPath,
                    contextSize = contextSize,
                    threads = getOptimalThreadCount()
                )
            )
        }

        // Log warning if no providers available
        if (providers.isEmpty()) {
            Log.w(TAG, "No local providers available! Device will fall back to cloud-only mode.")
            Log.w(TAG, "Architecture: $primaryAbi, Cactus: $cactusAvailable, llama.cpp: $llamaCppAvailable")
        }

        return providers
    }

    /**
     * Create a CompositeLocalProvider with appropriate fallbacks.
     *
     * @param modelPath Path to the GGUF model file
     * @param contextSize Context window size for inference
     * @param gpuLayers Number of GPU layers (Cactus-specific)
     * @return CompositeLocalProvider with available providers
     */
    fun createCompositeProvider(
        modelPath: String,
        contextSize: Int = CactusLocalProvider.DEFAULT_CONTEXT_SIZE,
        gpuLayers: Int = CactusLocalProvider.DEFAULT_GPU_LAYERS
    ): CompositeLocalProvider {
        val providers = createProviders(modelPath, contextSize, gpuLayers)

        // Priority: Cactus (0) > llama.cpp (1)
        val priority = mapOf(
            CactusLocalProvider.PROVIDER_ID to 0,
            LlamaCppProvider.PROVIDER_ID to 1
        )

        return CompositeLocalProvider(
            providers = providers,
            providerPriority = priority
        )
    }

    /**
     * Get the primary ABI for this device.
     *
     * @return The primary ABI string (e.g., "arm64-v8a", "x86_64")
     */
    private fun getPrimaryAbi(): String {
        return Build.CPU_ABI.takeIf { it.isNotEmpty() }
            ?: Build.SUPPORTED_ABIS.firstOrNull()
            ?: "unknown"
    }

    /**
     * Check if llama.cpp is available for this device.
     *
     * llama.cpp supports all Android architectures via llamacpp-kotlin,
     * but we still check for library presence.
     *
     * @return true if llama.cpp can be used on this device
     */
    private fun checkLlamaCppSupport(): Boolean {
        return try {
            // Check if llamacpp-kotlin library is available
            Class.forName("io.github.ljcamargo.llamacpp.LlamaLibrary")
            Log.d(TAG, "llamacpp-kotlin library found")
            true
        } catch (e: ClassNotFoundException) {
            Log.d(TAG, "llamacpp-kotlin library not found: ${e.message}")
            false
        } catch (e: Error) {
            // Catch UnsatisfiedLinkError and other errors
            Log.d(TAG, "llamacpp-kotlin library load error: ${e.message}")
            false
        }
    }

    /**
     * Get optimal thread count for inference.
     *
     * Uses device CPU count to determine optimal threading.
     * llama.cpp benefits from multiple threads for CPU inference.
     *
     * @return Optimal number of threads
     */
    private fun getOptimalThreadCount(): Int {
        val availableProcessors = Runtime.getRuntime().availableProcessors()
        // Use min of available processors and 4 (good default for mobile)
        val threads = minOf(availableProcessors, 4)
        Log.d(TAG, "Using $threads threads for inference (${availableProcessors} processors available)")
        return threads
    }

    /**
     * Get a description of the device's local inference capabilities.
     *
     * @return Human-readable description of available providers
     */
    fun getCapabilitiesDescription(): String {
        val primaryAbi = getPrimaryAbi()
        val cactusAvailable = AndroidKoinModule.isCactusNativeAvailable()
        val llamaCppAvailable = checkLlamaCppSupport()

        return buildString {
            append("Architecture: $primaryAbi\n")
            append("Cactus SDK (arm64): ${if (cactusAvailable) "Available" else "Not Available"}\n")
            append("llama.cpp (all arch): ${if (llamaCppAvailable) "Available" else "Not Available"}\n")

            when {
                cactusAvailable && llamaCppAvailable -> {
                    append("Mode: Hybrid (Cactus preferred, llama.cpp fallback)")
                }
                cactusAvailable -> {
                    append("Mode: Cactus only (arm64 device)")
                }
                llamaCppAvailable -> {
                    append("Mode: llama.cpp only (emulator or unsupported architecture)")
                }
                else -> {
                    append("Mode: Cloud only (no local inference available)")
                }
            }
        }
    }
}