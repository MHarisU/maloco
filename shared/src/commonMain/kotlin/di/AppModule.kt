package di

import ai.CompositeLocalProvider
import ai.LLMProvider
import ai.ModelRouter
import ai.OllamaCloudProvider
import database.MalocoDatabase
import download.FileStorage
import download.IModelDownloadRepository
import download.ModelDownloadRepositoryImpl
import download.WifiChecker
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import network.NetworkMonitor
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module
import presentation.ChatViewModel
import presentation.DownloadViewModel
import repository.ConversationRepository
import repository.IConversationRepository
import repository.ISettingsRepository
import repository.SettingsRepository
import ui.navigation.NavigationState

/**
 * Platform-specific factory function for creating local providers.
 * Each platform provides its own implementation that creates available providers.
 */
expect fun createLocalProvider(
    modelPath: String,
    contextSize: Int,
    gpuLayers: Int
): LLMProvider

/**
 * Koin dependency injection module for the application.
 *
 * Provides bindings for:
 * - NetworkMonitor (platform-specific, injected via platform module)
 * - Database (MalocoDatabase)
 * - ConversationRepository
 * - LLMProvider (local and cloud)
 * - ModelRouter
 * - ChatViewModel
 */
class AppModule {

    fun init() {
        // Koin initialization is done in platform-specific code
    }

    companion object {
        /**
         * Default configuration values
         */
        const val DEFAULT_MODEL_PATH = "qwen3.5-0.8b.gguf"
        const val DEFAULT_CONTEXT_SIZE = 2048
        const val DEFAULT_GPU_LAYERS = 0
        const val DEFAULT_MODEL_NAME = "glm-5:cloud"

        /**
         * Platform-specific Ollama base URL.
         * Should be overridden by platform module for correct network configuration.
         * On Android emulator, use 10.0.2.2 to connect to host machine.
         */
        var platformBaseUrl: String = OllamaCloudProvider.DEFAULT_BASE_URL

        /**
         * Main application module with core bindings.
         *
         * Note: NetworkMonitor and Database must be provided by platform-specific modules
         * before this module is loaded.
         */
        val appModule: Module = module {
            // Database is provided by platform-specific module
            // ConversationRepository depends on database
            single<ConversationRepository> {
                ConversationRepository(get())
            }

            // Bind interface to implementation
            single<IConversationRepository> { get<ConversationRepository>() }

            // SettingsRepository for user preferences
            single<SettingsRepository> {
                SettingsRepository(get())
            }

            // Bind interface to implementation
            single<ISettingsRepository> { get<SettingsRepository>() }

            // LLM Providers are singletons to maintain state
            // Local provider for on-device inference
            // Uses CompositeLocalProvider to support multiple architectures:
            // - CactusLocalProvider for arm64-v8a (optimized)
            // - LlamaCppProvider for x86/x86_64 (emulator support)
            single<LLMProvider>(named("local")) {
                createLocalProvider(
                    modelPath = getProperty("model_path", DEFAULT_MODEL_PATH),
                    contextSize = getProperty("context_size", DEFAULT_CONTEXT_SIZE),
                    gpuLayers = getProperty("gpu_layers", DEFAULT_GPU_LAYERS)
                )
            }

            // Cloud provider for remote inference
            // Uses platform-specific base URL (configured by platform module)
            single<LLMProvider>(named("cloud")) {
                OllamaCloudProvider(
                    baseUrl = getProperty("base_url", platformBaseUrl),
                    apiKey = getPropertyOrNull("api_key"),
                    modelName = getProperty("model_name", DEFAULT_MODEL_NAME)
                )
            }

            // ModelRouter for provider selection
            // SettingsRepository must be initialized before this
            single {
                val settings = get<SettingsRepository>()
                ModelRouter(
                    localProvider = get(named("local")),
                    cloudProvider = get(named("cloud")),
                    networkMonitor = get(),
                    initialRoutingMode = settings.getSettingsFlow().value.routingMode
                )
            }

            // ChatViewModel for managing chat UI state
            single {
                ChatViewModel(
                    modelRouter = get(),
                    networkMonitor = get(),
                    repository = get(),
                    settingsRepository = get()
                )
            }

            // HttpClient for network operations
            single {
                createHttpClient()
            }

            // ModelDownloadRepository for downloading models
            single<IModelDownloadRepository> {
                ModelDownloadRepositoryImpl(
                    httpClient = get(),
                    fileStorage = get(),
                    wifiChecker = get()
                )
            }

            // DownloadViewModel for download UI state
            single {
                DownloadViewModel(
                    downloadRepository = get(),
                    wifiChecker = get()
                )
            }

            // NavigationState for managing navigation state
            single { NavigationState() }
        }

        /**
         * Create a configured HttpClient for network operations.
         */
        private fun createHttpClient(): HttpClient {
            return HttpClient {
                install(ContentNegotiation) {
                    json(Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                    })
                }
                install(Logging) {
                    level = LogLevel.INFO
                }
                expectSuccess = true
            }
        }

        /**
         * Create a Koin module with NetworkMonitor binding.
         * Platform-specific code should use this to inject the NetworkMonitor.
         *
         * @param networkMonitor The platform-specific NetworkMonitor implementation
         * @return Koin module with NetworkMonitor binding
         */
        fun networkModule(networkMonitor: NetworkMonitor): Module = module {
            single { networkMonitor }
        }

        /**
         * Create a Koin module with Database binding.
         * Platform-specific code should use this to inject the Database.
         *
         * @param database The MalocoDatabase instance
         * @return Koin module with Database binding
         */
        fun databaseModule(database: MalocoDatabase): Module = module {
            single { database }
        }
    }
}