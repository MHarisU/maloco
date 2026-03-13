package download

import kotlinx.coroutines.flow.StateFlow

/**
 * Interface for model download operations.
 *
 * Provides methods for downloading, pausing, resuming, and canceling model downloads.
 * Supports progress tracking via StateFlow and resume for interrupted downloads.
 */
interface IModelDownloadRepository {
    /**
     * Current download progress.
     */
    val downloadProgress: StateFlow<DownloadProgress>

    /**
     * Start downloading a model file.
     *
     * Downloads from the given URL and saves to the specified filename.
     * Supports resume if a partial download exists.
     *
     * @param url Download URL for the model file
     * @param fileName Local filename to save as
     * @return Result containing the local file path on success, or an exception on failure
     */
    suspend fun downloadModel(url: String, fileName: String): Result<String>

    /**
     * Pause the current download.
     *
     * The partial file is preserved for resume support.
     */
    suspend fun pauseDownload()

    /**
     * Resume a paused download.
     *
     * Continues from where it left off if partial data exists.
     */
    suspend fun resumeDownload();

    /**
     * Cancel the current download and delete partial file.
     */
    suspend fun cancelDownload();

    /**
     * Check if a model file has been downloaded.
     *
     * @param fileName The filename to check
     * @return True if the model exists and is complete
     */
    suspend fun isModelDownloaded(fileName: String): Boolean

    /**
     * Get the local path to a downloaded model.
     *
     * @param fileName The model filename
     * @return Absolute path to the model file, or null if not downloaded
     */
    suspend fun getDownloadedModelPath(fileName: String): String?

    /**
     * Get the path where a model would be stored.
     *
     * This returns the path regardless of whether the model exists.
     *
     * @param fileName The model filename
     * @return Absolute path where the model would be stored
     */
    fun getModelStoragePath(fileName: String): String

    /**
     * Delete a downloaded model file.
     *
     * @param fileName The filename to delete
     * @return True if file was deleted, false otherwise
     */
    suspend fun deleteModel(fileName: String): Boolean

    /**
     * Get the size of a downloaded or partial model file.
     *
     * @param fileName The model filename
     * @return Size in bytes, or 0 if file doesn't exist
     */
    suspend fun getModelSize(fileName: String): Long

    /**
     * Get partial download size (for resume support).
     *
     * @param fileName The model filename
     * @return Size of partial file in bytes, or 0 if no partial exists
     */
    suspend fun getPartialSize(fileName: String): Long

    /**
     * Clean up resources.
     */
    fun cleanup()
}