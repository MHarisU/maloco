package ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import models.ConversationMessage
import models.InferenceConfig
import network.NetworkMonitor
import network.NetworkStatus

/**
 * Unit tests for ModelRouter.
 *
 * Tests provider selection logic, routing modes, and network-based fallback.
 */
class ModelRouterTest {

    /**
     * Mock LLM Provider for testing
     */
    private class MockLLMProvider(
        override val providerId: String,
        private val isAvailableResult: Boolean = true
    ) : LLMProvider {

        private var _state: ProviderState = ProviderState.UNINITIALIZED
        private var isLoaded: Boolean = false

        override val state: ProviderState
            get() = _state

        override suspend fun loadModel(config: InferenceConfig): LoadResult {
            _state = ProviderState.READY
            isLoaded = true
            return LoadResult.Success(
                ModelInfo(
                    name = "mock-model",
                    provider = providerId,
                    capabilities = models.ModelCapabilities(),
                    contextWindowSize = 2048
                )
            )
        }

        override fun generateStream(messages: List<ConversationMessage>): kotlinx.coroutines.flow.Flow<String> {
            if (!isLoaded) {
                throw LLMException(LLMError.ModelNotLoaded(providerId))
            }
            return kotlinx.coroutines.flow.flow { emit("mock response") }
        }

        override suspend fun unload() {
            _state = ProviderState.UNLOADED
            isLoaded = false
        }

        override suspend fun isAvailable(): Boolean = isAvailableResult
    }

    /**
     * Mock NetworkMonitor for testing
     */
    private class MockNetworkMonitor(
        private val networkAvailable: Boolean = true
    ) : NetworkMonitor {

        private val _networkStatus = MutableStateFlow(
            if (networkAvailable) NetworkStatus.AVAILABLE else NetworkStatus.UNAVAILABLE
        )

        override val networkStatus: StateFlow<NetworkStatus>
            get() = _networkStatus.asStateFlow()

        override suspend fun isNetworkAvailable(): Boolean = networkAvailable

        override fun startMonitoring() {
            _networkStatus.value = if (networkAvailable) NetworkStatus.AVAILABLE else NetworkStatus.UNAVAILABLE
        }

        override fun stopMonitoring() {
            _networkStatus.value = NetworkStatus.UNKNOWN
        }
    }

    @Test
    fun testDefaultRoutingMode() {
        val localProvider = MockLLMProvider("local")
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = true)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)

        assertEquals(RoutingMode.AUTO, router.routingMode)
    }

    @Test
    fun testSetRoutingMode() {
        val localProvider = MockLLMProvider("local")
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = true)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)

        router.setRoutingMode(RoutingMode.LOCAL)
        assertEquals(RoutingMode.LOCAL, router.routingMode)

        router.setRoutingMode(RoutingMode.CLOUD)
        assertEquals(RoutingMode.CLOUD, router.routingMode)

        router.setRoutingMode(RoutingMode.AUTO)
        assertEquals(RoutingMode.AUTO, router.routingMode)
    }

    @Test
    fun testSelectLocalProvider() = runTest {
        val localProvider = MockLLMProvider("local", isAvailableResult = true)
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = true)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.LOCAL)

        val selection = router.selectProvider()

        assertTrue(selection is ProviderSelection.Selected)
        assertEquals("local", (selection as ProviderSelection.Selected).provider.providerId)
        assertEquals(RoutingMode.LOCAL, selection.mode)
    }

    @Test
    fun testSelectCloudProvider() = runTest {
        val localProvider = MockLLMProvider("local")
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = true)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.CLOUD)

        val selection = router.selectProvider()

        assertTrue(selection is ProviderSelection.Selected)
        assertEquals("cloud", (selection as ProviderSelection.Selected).provider.providerId)
        assertEquals(RoutingMode.CLOUD, selection.mode)
    }

    @Test
    fun testAutoModeSelectsCloudWhenNetworkAvailable() = runTest {
        val localProvider = MockLLMProvider("local")
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = true)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.AUTO)

        val selection = router.selectProvider()

        assertTrue(selection is ProviderSelection.Selected)
        assertEquals("cloud", (selection as ProviderSelection.Selected).provider.providerId)
        assertEquals(RoutingMode.CLOUD, selection.mode)
    }

    @Test
    fun testAutoModeSelectsLocalWhenNetworkUnavailable() = runTest {
        val localProvider = MockLLMProvider("local", isAvailableResult = true)
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = false)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.AUTO)

        val selection = router.selectProvider()

        assertTrue(selection is ProviderSelection.Selected)
        assertEquals("local", (selection as ProviderSelection.Selected).provider.providerId)
        assertEquals(RoutingMode.LOCAL, selection.mode)
    }

    @Test
    fun testLocalUnavailableWhenNotLoaded() = runTest {
        val localProvider = MockLLMProvider("local", isAvailableResult = false)
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = false)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.LOCAL)

        val selection = router.selectProvider()

        assertTrue(selection is ProviderSelection.Unavailable)
        val unavailable = selection as ProviderSelection.Unavailable
        assertTrue(unavailable.reason.contains("Local provider is not available"))
    }

    @Test
    fun testCloudUnavailableWhenNoNetwork() = runTest {
        val localProvider = MockLLMProvider("local")
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = false)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.CLOUD)

        val selection = router.selectProvider()

        assertTrue(selection is ProviderSelection.Unavailable)
        val unavailable = selection as ProviderSelection.Unavailable
        assertTrue(unavailable.reason.contains("Network unavailable"))
        assertEquals(RoutingMode.LOCAL, unavailable.fallbackMode)
    }

    @Test
    fun testAutoModeBothUnavailable() = runTest {
        val localProvider = MockLLMProvider("local", isAvailableResult = false)
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = false)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.AUTO)

        val selection = router.selectProvider()

        assertTrue(selection is ProviderSelection.Unavailable)
        val unavailable = selection as ProviderSelection.Unavailable
        assertTrue(unavailable.reason.contains("No providers available"))
        assertNull(unavailable.fallbackMode)
    }

    @Test
    fun testLoadProvider() = runTest {
        val localProvider = MockLLMProvider("local", isAvailableResult = true)
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = true)

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.LOCAL)

        val result = router.loadProvider(InferenceConfig())

        assertTrue(result is LoadResult.Success)
        assertTrue(router.isInitialized)
    }

    @Test
    fun testGetStatusDescription() {
        val localProvider = MockLLMProvider("local")
        val cloudProvider = MockLLMProvider("cloud")
        val networkMonitor = MockNetworkMonitor(networkAvailable = true)
        networkMonitor.startMonitoring()

        val router = ModelRouter(localProvider, cloudProvider, networkMonitor)
        router.setRoutingMode(RoutingMode.AUTO)

        val status = router.getStatusDescription()

        assertTrue(status.contains("Network: Connected"))
        assertTrue(status.contains("Mode: AUTO"))
    }

    @Test
    fun testProviderSelectionDataClass() {
        val provider = MockLLMProvider("test-provider")
        val selected = ProviderSelection.Selected(provider, RoutingMode.LOCAL)

        assertEquals("test-provider", selected.provider.providerId)
        assertEquals(RoutingMode.LOCAL, selected.mode)
    }

    @Test
    fun testProviderSelectionUnavailable() {
        val unavailable = ProviderSelection.Unavailable(
            reason = "Test unavailable",
            fallbackMode = RoutingMode.CLOUD
        )

        assertEquals("Test unavailable", unavailable.reason)
        assertEquals(RoutingMode.CLOUD, unavailable.fallbackMode)
    }

    @Test
    fun testRoutingModeValues() {
        val modes = RoutingMode.values()
        assertEquals(3, modes.size)
        assertTrue(modes.contains(RoutingMode.LOCAL))
        assertTrue(modes.contains(RoutingMode.CLOUD))
        assertTrue(modes.contains(RoutingMode.AUTO))
    }
}