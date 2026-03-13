package ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit tests for CactusLocalProvider.
 *
 * Note: Actual model loading tests require a real device/emulator
 * and a GGUF model file. These tests verify the provider configuration
 * and state management.
 */
class CactusLocalProviderTest {

    @Test
    fun testProviderId() {
        assertEquals(CactusLocalProvider.PROVIDER_ID, "cactus-local")
    }

    @Test
    fun testDefaultContextSize() {
        assertEquals(CactusLocalProvider.DEFAULT_CONTEXT_SIZE, 2048)
    }

    @Test
    fun testDefaultGpuLayers() {
        assertEquals(CactusLocalProvider.DEFAULT_GPU_LAYERS, 0)
    }

    @Test
    fun testDefaultModelName() {
        assertEquals(CactusLocalProvider.DEFAULT_MODEL_NAME, "Qwen3.5-0.8B")
    }

    @Test
    fun testInitialState() {
        val provider = CactusLocalProvider(modelPath = "/path/to/model.gguf")
        assertEquals(ProviderState.UNINITIALIZED, provider.state)
    }

    @Test
    fun testCustomContextSize() {
        val customContextSize = 4096
        val provider = CactusLocalProvider(
            modelPath = "/path/to/model.gguf",
            contextSize = customContextSize
        )
        assertEquals(ProviderState.UNINITIALIZED, provider.state)
    }

    @Test
    fun testCustomGpuLayers() {
        val provider = CactusLocalProvider(
            modelPath = "/path/to/model.gguf",
            gpuLayers = 32
        )
        assertEquals(ProviderState.UNINITIALIZED, provider.state)
    }

    @Test
    fun testCustomModelPath() {
        val modelPath = "/storage/emulated/0/models/qwen.gguf"
        val provider = CactusLocalProvider(modelPath = modelPath)
        assertEquals(ProviderState.UNINITIALIZED, provider.state)
    }

    @Test
    fun testProviderNotLoadedBeforeInitialization() {
        val provider = CactusLocalProvider(modelPath = "test.gguf")
        // State should be UNINITIALIZED before loadModel() is called
        assertEquals(ProviderState.UNINITIALIZED, provider.state)
    }

    @Test
    fun testModelNotLoadedError() {
        val provider = CactusLocalProvider(modelPath = "test.gguf")
        val error = LLMError.ModelNotLoaded(provider.providerId)
        assertTrue(error.message.contains("cactus-local"))
    }

    @Test
    fun testInferenceConfigDefaults() {
        val config = models.InferenceConfig()
        assertEquals(0.7, config.temperature)
        assertEquals(2048, config.maxTokens)
        assertEquals(0.9, config.topP)
        assertEquals(40, config.topK)
        assertTrue(config.stopSequences.isEmpty())
    }

    @Test
    fun testModelCapabilitiesForLocalProvider() {
        // Local providers typically support streaming and system prompts
        val capabilities = models.ModelCapabilities(
            supportsStreaming = true,
            supportsSystemPrompt = true,
            supportsVision = false,
            supportsFunctionCalling = true // Cactus supports tool calling
        )
        assertTrue(capabilities.supportsStreaming)
        assertTrue(capabilities.supportsSystemPrompt)
        assertFalse(capabilities.supportsVision)
        assertTrue(capabilities.supportsFunctionCalling)
    }

    @Test
    fun testProviderStateTransitions() {
        val states = ProviderState.values()
        assertEquals(5, states.size)
        assertTrue(states.contains(ProviderState.UNINITIALIZED))
        assertTrue(states.contains(ProviderState.LOADING))
        assertTrue(states.contains(ProviderState.READY))
        assertTrue(states.contains(ProviderState.ERROR))
        assertTrue(states.contains(ProviderState.UNLOADED))
    }

    @Test
    fun testLLMErrorTypesForLocalProvider() {
        val modelNotLoaded = LLMError.ModelNotLoaded("cactus-local")
        assertTrue(modelNotLoaded.message.contains("cactus-local"))

        val generationFailed = LLMError.GenerationFailed("Model inference failed")
        assertEquals("Model inference failed", generationFailed.message)

        val providerUnavailable = LLMError.ProviderUnavailable("cactus-local", "Model file not found")
        assertTrue(providerUnavailable.message.contains("Model file not found"))
    }
}