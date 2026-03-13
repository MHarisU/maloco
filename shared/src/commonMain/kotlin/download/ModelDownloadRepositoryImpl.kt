package download

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Implementation of IModelDownloadRepository.
 *
 * Downloads model files from URLs with progress tracking and resume support.
 * Uses HTTP Range headers to resume interrupted downloads.
 *
 * @property httpClient Ktor HttpClient for HTTP requests
 * @property fileStorage Platform-specific file storage
 * @property wifiChecker Platform-specific WiFi status checker
 * @property coroutineScope Coroutine scope for background operations
 */
class ModelDownloadRepositoryImpl(
    private val httpClient: HttpClient,
    private val fileStorage: FileStorage,
    private val wifiChecker: WifiChecker,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) : IModelDownloadRepository {

    private val _downloadProgress = MutableStateFlow(DownloadProgress())
    override val downloadProgress: StateFlow<DownloadProgress> = _downloadProgress.asStateFlow()

    private var downloadJob: Job? = null
    private var currentUrl: String? = null
    private var currentFileName: String? = null

    /**
     * Buffer size for reading chunks during download (8KB).
     */
    private val BUFFER_SIZE = 8 * 1024

    /**
     * Minimum size for progress updates (to avoid too frequent updates).
     */
    private val PROGRESS_UPDATE_THRESHOLD = 100 * 1024 // 100KB

    override suspend fun downloadModel(url: String, fileName: String): Result<String> {
        // Check if already downloaded
        if (isModelDownloaded(fileName)) {
            return Result.success(fileStorage.getFullPath(fileName))
        }

        // Check WiFi recommendation
        val isWifi = wifiChecker.isWifiConnected()
        if (!isWifi) {
            _downloadProgress.value = _downloadProgress.value.copy(
                state = DownloadState.WAITING_FOR_WIFI
            )
            // Still proceed but notify UI that WiFi is recommended
        }

        return withContext(Dispatchers.IO) {
            try {
                // Ensure directory exists
                if (!fileStorage.ensureModelDirectory()) {
                    return@withContext Result.failure(
                        RuntimeException("Failed to create model directory")
                    )
                }

                _downloadProgress.value = _downloadProgress.value.copy(
                    state = DownloadState.DOWNLOADING,
                    errorMessage = null
                )

                currentUrl = url
                currentFileName = fileName

                val result = downloadWithResume(url, fileName)
                result
            } catch (e: Exception) {
                _downloadProgress.value = _downloadProgress.value.copy(
                    state = DownloadState.FAILED,
                    errorMessage = e.message ?: "Download failed"
                )
                Result.failure(e)
            }
        }
    }

    /**
     * Download with resume support.
     *
     * Checks for existing partial file and resumes from that point.
     */
    private suspend fun downloadWithResume(url: String, fileName: String): Result<String> {
        val partialPath = fileStorage.getPartialPath(fileName)
        val completePath = fileStorage.getFullPath(fileName)

        // Check for existing partial download
        val existingSize = if (fileStorage.fileExists(partialPath)) {
            fileStorage.getFileSize(partialPath)
        } else 0L

        // Make HTTP request with Range header if resuming
        val response: HttpResponse = httpClient.prepareGet(url) {
            if (existingSize > 0) {
                header(HttpHeaders.Range, "bytes=$existingSize-")
            }
        }.execute()

        when (response.status) {
            HttpStatusCode.OK -> {
                // Server returned full content, start fresh
                val totalBytes = response.contentLength() ?: 0L
                return downloadFull(response, fileName, totalBytes)
            }
            HttpStatusCode.PartialContent -> {
                // Server supports resume, continue from existing
                val totalBytes = response.contentLength()?.plus(existingSize) ?: 0L
                return downloadResume(response, fileName, existingSize, totalBytes)
            }
            HttpStatusCode.RequestedRangeNotSatisfiable -> {
                // Range not satisfiable, delete partial and restart
                fileStorage.deleteFile(partialPath)
                return downloadModel(url, fileName)
            }
            else -> {
                return Result.failure(
                    RuntimeException("HTTP error: ${response.status}")
                )
            }
        }
    }

    /**
     * Download full file from scratch.
     */
    private suspend fun downloadFull(
        response: HttpResponse,
        fileName: String,
        totalBytes: Long
    ): Result<String> {
        val partialPath = fileStorage.getPartialPath(fileName)
        val completePath = fileStorage.getFullPath(fileName)

        // Delete existing partial if any
        if (fileStorage.fileExists(partialPath)) {
            fileStorage.deleteFile(partialPath)
        }

        _downloadProgress.value = _downloadProgress.value.copy(
            bytesDownloaded = 0,
            totalBytes = totalBytes,
            percentage = 0f,
            state = DownloadState.DOWNLOADING
        )

        var downloadedBytes = 0L
        var lastUpdateBytes = 0L
        val channel = response.bodyAsChannel()
        val buffer = ByteArray(BUFFER_SIZE)

        try {
            while (true) {
                val bytesRead = channel.readAvailable(buffer)
                if (bytesRead <= 0) break

                val data = if (bytesRead < BUFFER_SIZE) buffer.copyOf(bytesRead) else buffer

                fileStorage.writeFile(partialPath, data, append = downloadedBytes > 0)
                downloadedBytes += bytesRead

                // Update progress periodically
                if (downloadedBytes - lastUpdateBytes >= PROGRESS_UPDATE_THRESHOLD) {
                    val progress = if (totalBytes > 0) {
                        (downloadedBytes.toFloat() / totalBytes) * 100
                    } else 0f

                    _downloadProgress.value = _downloadProgress.value.copy(
                        bytesDownloaded = downloadedBytes,
                        totalBytes = totalBytes,
                        percentage = progress
                    )
                    lastUpdateBytes = downloadedBytes
                }
            }

            // Move partial to complete
            if (!fileStorage.renameFile(partialPath, completePath)) {
                return Result.failure(
                    RuntimeException("Failed to finalize download")
                )
            }

            _downloadProgress.value = _downloadProgress.value.copy(
                bytesDownloaded = downloadedBytes,
                totalBytes = totalBytes,
                percentage = 100f,
                state = DownloadState.COMPLETED
            )

            return Result.success(completePath)
        } catch (e: Exception) {
            _downloadProgress.value = _downloadProgress.value.copy(
                state = DownloadState.FAILED,
                errorMessage = e.message ?: "Download failed"
            )
            return Result.failure(e)
        }
    }

    /**
     * Resume download from existing partial file.
     */
    private suspend fun downloadResume(
        response: HttpResponse,
        fileName: String,
        existingBytes: Long,
        totalBytes: Long
    ): Result<String> {
        val partialPath = fileStorage.getPartialPath(fileName)
        val completePath = fileStorage.getFullPath(fileName)

        _downloadProgress.value = _downloadProgress.value.copy(
            bytesDownloaded = existingBytes,
            totalBytes = totalBytes,
            percentage = if (totalBytes > 0) (existingBytes.toFloat() / totalBytes) * 100 else 0f,
            state = DownloadState.DOWNLOADING
        )

        var downloadedBytes = existingBytes
        var lastUpdateBytes = existingBytes
        val channel = response.bodyAsChannel()
        val buffer = ByteArray(BUFFER_SIZE)

        try {
            while (true) {
                val bytesRead = channel.readAvailable(buffer)
                if (bytesRead <= 0) break

                val data = if (bytesRead < BUFFER_SIZE) buffer.copyOf(bytesRead) else buffer

                fileStorage.writeFile(partialPath, data, append = true)
                downloadedBytes += bytesRead

                // Update progress periodically
                if (downloadedBytes - lastUpdateBytes >= PROGRESS_UPDATE_THRESHOLD) {
                    val progress = if (totalBytes > 0) {
                        (downloadedBytes.toFloat() / totalBytes) * 100
                    } else 0f

                    _downloadProgress.value = _downloadProgress.value.copy(
                        bytesDownloaded = downloadedBytes,
                        totalBytes = totalBytes,
                        percentage = progress
                    )
                    lastUpdateBytes = downloadedBytes
                }
            }

            // Move partial to complete
            if (!fileStorage.renameFile(partialPath, completePath)) {
                return Result.failure(
                    RuntimeException("Failed to finalize download")
                )
            }

            _downloadProgress.value = _downloadProgress.value.copy(
                bytesDownloaded = downloadedBytes,
                totalBytes = totalBytes,
                percentage = 100f,
                state = DownloadState.COMPLETED
            )

            return Result.success(completePath)
        } catch (e: Exception) {
            _downloadProgress.value = _downloadProgress.value.copy(
                state = DownloadState.FAILED,
                errorMessage = e.message ?: "Download failed"
            )
            return Result.failure(e)
        }
    }

    override suspend fun pauseDownload() {
        downloadJob?.cancel()
        downloadJob = null

        _downloadProgress.value = _downloadProgress.value.copy(
            state = DownloadState.PAUSED
        )
    }

    override suspend fun resumeDownload() {
        val url = currentUrl
        val fileName = currentFileName

        if (url == null || fileName == null) {
            return
        }

        // Resume from partial file
        downloadModel(url, fileName)
    }

    override suspend fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null

        // Delete partial file
        val fileName = currentFileName
        if (fileName != null) {
            val partialPath = fileStorage.getPartialPath(fileName)
            fileStorage.deleteFile(partialPath)
        }

        currentUrl = null
        currentFileName = null

        _downloadProgress.value = DownloadProgress()
    }

    override suspend fun isModelDownloaded(fileName: String): Boolean {
        return fileStorage.fileExists(fileStorage.getFullPath(fileName))
    }

    override suspend fun getDownloadedModelPath(fileName: String): String? {
        val path = fileStorage.getFullPath(fileName)
        return if (fileStorage.fileExists(path)) path else null
    }

    override fun getModelStoragePath(fileName: String): String {
        return fileStorage.getFullPath(fileName)
    }

    override suspend fun deleteModel(fileName: String): Boolean {
        val path = fileStorage.getFullPath(fileName)
        return fileStorage.deleteFile(path)
    }

    override suspend fun getModelSize(fileName: String): Long {
        return fileStorage.getFileSize(fileStorage.getFullPath(fileName))
    }

    override suspend fun getPartialSize(fileName: String): Long {
        return fileStorage.getFileSize(fileStorage.getPartialPath(fileName))
    }

    override fun cleanup() {
        downloadJob?.cancel()
        downloadJob = null
        currentUrl = null
        currentFileName = null
        _downloadProgress.value = DownloadProgress()
    }
}

/**
 * Extension to get content length from HttpResponse.
 */
private fun HttpResponse.contentLength(): Long? {
    return headers[HttpHeaders.ContentLength]?.toLongOrNull()
}