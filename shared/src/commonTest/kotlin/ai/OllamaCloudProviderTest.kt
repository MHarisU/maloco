package ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Unit tests for OllamaCloudProvider.
 *
 * Network integration tests require a running Ollama server and should be
 * implemented in platform-specific test directories (androidTest/iosTest).
 */
class OllamaCloudProviderTest {

    @Test
    fun testProviderId() {
        val provider = OllamaCloudProvider()
        assertEquals(OllamaCloudProvider.PROVIDER_ID, provider.providerId)
        assertEquals("ollama-cloud", provider.providerId)
    }

    @Test
    fun testInitialState() {
        val provider = OllamaCloudProvider()
        assertEquals(ProviderState.UNINITIALIZED, provider.state)
    }

    @Test
    fun testDefaultModel() {
        val provider = OllamaCloudProvider()
        assertEquals(OllamaCloudProvider.DEFAULT_MODEL, "glm-5:cloud")
    }

    @Test
    fun testDefaultBaseUrl() {
        val provider = OllamaCloudProvider()
        assertEquals(OllamaCloudProvider.DEFAULT_BASE_URL, "http://localhost:11434")
    }

    @Test
    fun testCustomModel() {
        val customModel = "llama2"
        val provider = OllamaCloudProvider(modelName = customModel)
        assertEquals("ollama-cloud", provider.providerId)
    }

    @Test
    fun testCustomBaseUrl() {
        val customUrl = "http://192.168.1.100:11434"
        val provider = OllamaCloudProvider(baseUrl = customUrl)
        assertEquals(ProviderState.UNINITIALIZED, provider.state)
    }

    @Test
    fun testProviderWithApiKey() {
        val apiKey = "test-api-key"
        val provider = OllamaCloudProvider(apiKey = apiKey)
        assertEquals(ProviderState.UNINITIALIZED, provider.state)
    }

    @Test
    fun testStateTransitions() {
        val provider = OllamaCloudProvider()

        // Initial state
        assertEquals(ProviderState.UNINITIALIZED, provider.state)

        // After unload, should be UNLOADED
        // Note: Can't test loadModel without network connection
    }

    @Test
    fun testModelNotLoadedError() {
        val provider = OllamaCloudProvider()

        // Error case: message property should contain providerId
        val error = LLMError.ModelNotLoaded(provider.providerId)
        assertTrue(error.message.contains("ollama-cloud"))
    }

    @Test
    fun testLLMErrorTypes() {
        val modelNotLoaded = LLMError.ModelNotLoaded("test-provider")
        assertEquals("Model not loaded for provider: test-provider", modelNotLoaded.message)

        val generationFailed = LLMError.GenerationFailed("Test error")
        assertEquals("Test error", generationFailed.message)

        val providerUnavailable = LLMError.ProviderUnavailable("test-provider", "Network error")
        assertTrue(providerUnavailable.message.contains("Network error"))

        val generic = LLMError.Generic("Generic error")
        assertEquals("Generic error", generic.message)
    }

    @Test
    fun testLLMException() {
        val error = LLMError.GenerationFailed("Test failure")
        val exception = LLMException(error)
        assertEquals("Test failure", exception.message)
        assertEquals(error, exception.error)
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
    fun testModelCapabilitiesDefaults() {
        val capabilities = models.ModelCapabilities()
        assertTrue(capabilities.supportsStreaming)
        assertTrue(capabilities.supportsSystemPrompt)
        assertFalse(capabilities.supportsVision)
        assertFalse(capabilities.supportsFunctionCalling)
    }
}