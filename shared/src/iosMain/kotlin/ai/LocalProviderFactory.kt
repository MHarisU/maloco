package ai

import platform.Foundation.NSLog

/**
 * Factory for creating local LLM providers on iOS.
 *
 * On iOS, CactusLocalProvider is the primary option (supports arm64 devices).
 * llama.cpp via llamacpp-kotlin is Android-only, so iOS only offers Cactus.
 */
object LocalProviderFactory {

    private const val TAG = "LocalProviderFactory"

    /**
     * Create a list of available local providers in priority order.
     *
     * On iOS, CactusLocalProvider is the primary provider.
     * llama.cpp is not available on iOS (llamacpp-kotlin is Android-only).
     *
     * @param modelPath Path to the GGUF model file
     * @param contextSize Context window size for inference
     * @param gpuLayers Number of GPU layers for Metal acceleration
     * @return List of providers in priority order
     */
    fun createProviders(
        modelPath: String,
        contextSize: Int = CactusLocalProvider.DEFAULT_CONTEXT_SIZE,
        gpuLayers: Int = CactusLocalProvider.DEFAULT_GPU_LAYERS
    ): List<LLMProvider> {
        val providers = mutableListOf<LLMProvider>()

        NSLog("[$TAG] Creating local providers for iOS")

        // On iOS, Cactus SDK supports arm64 devices and simulators
        // Note: Metal GPU acceleration may not work on simulator
        providers.add(
            CactusLocalProvider(
                modelPath = modelPath,
                contextSize = contextSize,
                gpuLayers = gpuLayers
            )
        )

        // Note: llama.cpp via llamacpp-kotlin is Android-only
        // If iOS needs a fallback, consider:
        // 1. CoreML-based inference
        // 2. Another llama.cpp binding for iOS

        return providers
    }

    /**
     * Create a CompositeLocalProvider for iOS.
     *
     * @param modelPath Path to the GGUF model file
     * @param contextSize Context window size for inference
     * @param gpuLayers Number of GPU layers
     * @return CompositeLocalProvider with available providers
     */
    fun createCompositeProvider(
        modelPath: String,
        contextSize: Int = CactusLocalProvider.DEFAULT_CONTEXT_SIZE,
        gpuLayers: Int = CactusLocalProvider.DEFAULT_GPU_LAYERS
    ): CompositeLocalProvider {
        val providers = createProviders(modelPath, contextSize, gpuLayers)

        return CompositeLocalProvider(
            providers = providers,
            providerPriority = mapOf(CactusLocalProvider.PROVIDER_ID to 0)
        )
    }

    /**
     * Get a description of the device's local inference capabilities.
     *
     * @return Human-readable description
     */
    fun getCapabilitiesDescription(): String {
        return buildString {
            append("Platform: iOS\n")
            append("Provider: Cactus SDK (arm64)\n")
            append("Mode: Local inference via Cactus")
        }
    }
}