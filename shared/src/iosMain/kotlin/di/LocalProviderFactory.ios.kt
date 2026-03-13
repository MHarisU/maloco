package di

import ai.LLMProvider
import ai.LocalProviderFactory

/**
 * iOS-specific factory function to create the local LLM provider.
 *
 * Creates a CompositeLocalProvider that uses CactusLocalProvider
 * (llama.cpp is Android-only via llamacpp-kotlin).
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