package presentation

import download.AvailableModels
import download.DownloadProgress
import download.DownloadState
import download.IModelDownloadRepository
import download.WifiChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * UI state for the download screen.
 *
 * @property progress Current download progress
 * @property isWifiConnected Whether connected to WiFi
 * @property isUnmeteredConnection Whether on unmetered connection
 * @property downloadedModels List of downloaded model filenames
 * @property selectedModel Currently selected model for download
 * @property errorMessage Error message if any
 * @property isCheckingWifi Whether WiFi status is being checked
 */
data class DownloadUiState(
    val progress: DownloadProgress = DownloadProgress(),
    val isWifiConnected: Boolean = false,
    val isUnmeteredConnection: Boolean = false,
    val downloadedModels: List<String> = emptyList(),
    val selectedModel: download.ModelInfo? = null,
    val errorMessage: String? = null,
    val isCheckingWifi: Boolean = false
)

/**
 * ViewModel for managing model download UI state.
 *
 * Coordinates between the UI and download repository to handle
 * model downloads, progress tracking, and WiFi status.
 *
 * @property downloadRepository Repository for download operations
 * @property wifiChecker Platform-specific WiFi status checker
 * @property coroutineScope Coroutine scope for background operations
 */
class DownloadViewModel(
    private val downloadRepository: IModelDownloadRepository,
    private val wifiChecker: WifiChecker,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val _uiState = MutableStateFlow(DownloadUiState())
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null

    init {
        // Observe download progress
        coroutineScope.launch {
            downloadRepository.downloadProgress.collect { progress ->
                _uiState.value = _uiState.value.copy(progress = progress)
            }
        }

        // Check WiFi status
        checkWifiStatus()

        // Load downloaded models
        loadDownloadedModels()
    }

    /**
     * Check current WiFi status.
     */
    fun checkWifiStatus() {
        coroutineScope.launch {
            _uiState.value = _uiState.value.copy(isCheckingWifi = true)

            val isWifi = wifiChecker.isWifiConnected()
            val isUnmetered = wifiChecker.isUnmeteredConnection()

            _uiState.value = _uiState.value.copy(
                isWifiConnected = isWifi,
                isUnmeteredConnection = isUnmetered,
                isCheckingWifi = false
            )
        }
    }

    /**
     * Load list of downloaded models.
     */
    private fun loadDownloadedModels() {
        coroutineScope.launch {
            val downloaded = AvailableModels.ALL.filter { model ->
                downloadRepository.isModelDownloaded(model.fileName)
            }.map { it.fileName }

            _uiState.value = _uiState.value.copy(downloadedModels = downloaded)
        }
    }

    /**
     * Select a model for download.
     *
     * @param model The model to download
     */
    fun selectModel(model: download.ModelInfo) {
        _uiState.value = _uiState.value.copy(
            selectedModel = model,
            errorMessage = null
        )
    }

    /**
     * Start downloading the selected model.
     */
    fun startDownload() {
        val model = _uiState.value.selectedModel ?: return

        downloadJob?.cancel()
        downloadJob = coroutineScope.launch {
            val result = downloadRepository.downloadModel(model.url, model.fileName)

            result.fold(
                onSuccess = { path ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = null
                    )
                    loadDownloadedModels()
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = error.message ?: "Download failed"
                    )
                }
            )
        }
    }

    /**
     * Start downloading a specific model.
     *
     * @param url Model download URL
     * @param fileName Local filename
     */
    fun startDownload(url: String, fileName: String) {
        downloadJob?.cancel()
        downloadJob = coroutineScope.launch {
            val result = downloadRepository.downloadModel(url, fileName)

            result.fold(
                onSuccess = { path ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = null
                    )
                    loadDownloadedModels()
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = error.message ?: "Download failed"
                    )
                }
            )
        }
    }

    /**
     * Pause the current download.
     */
    fun pauseDownload() {
        coroutineScope.launch {
            downloadRepository.pauseDownload()
        }
    }

    /**
     * Resume a paused download.
     */
    fun resumeDownload() {
        coroutineScope.launch {
            downloadRepository.resumeDownload()
        }
    }

    /**
     * Cancel the current download.
     */
    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null

        coroutineScope.launch {
            downloadRepository.cancelDownload()
        }
    }

    /**
     * Delete a downloaded model.
     *
     * @param fileName The model filename to delete
     */
    fun deleteModel(fileName: String) {
        coroutineScope.launch {
            downloadRepository.deleteModel(fileName)
            loadDownloadedModels()
        }
    }

    /**
     * Get the local path for a downloaded model.
     *
     * @param fileName The model filename
     * @return Local file path, or null if not downloaded
     */
    suspend fun getModelPath(fileName: String): String? {
        return downloadRepository.getDownloadedModelPath(fileName)
    }

    /**
     * Clear any error message.
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    /**
     * Refresh the download status.
     */
    fun refresh() {
        checkWifiStatus()
        loadDownloadedModels()
    }

    /**
     * Clean up resources when ViewModel is no longer needed.
     */
    fun dispose() {
        downloadJob?.cancel()
        downloadJob = null
        downloadRepository.cleanup()
    }
}