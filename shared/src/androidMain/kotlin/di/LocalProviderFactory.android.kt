package di

import ai.LLMProvider
import ai.LocalProviderFactory

/**
 * Android-specific factory function to create the local LLM provider.
 *
 * Creates a CompositeLocalProvider that:
 * - Uses CactusLocalProvider on arm64-v8a devices (optimized)
 * - Falls back to LlamaCppProvider on x86/x86_64 emulators
 */
actual fun createLocalProvider(
    modelPath: String,
    contextSize: Int,
    gpuLayers: Int
): LLMProvider {
    return LocalProviderFactory.createCompositeProvider(
        modelPath = modelPath,
        contextSize = contextSize,
        gpuLayers = gpuLayers
    )
}