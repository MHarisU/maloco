package download

import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.Foundation.createDirectoryAtURL
import platform.Foundation.URL
import platform.Foundation.fileURLWithPath
import kotlin.io.path.Path
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.deleteIfExists
import kotlin.io.path.moveTo
import platform.Foundation.NSData

/**
 * iOS implementation of FileStorage.
 *
 * Uses the app's documents directory for model files.
 * Path: NSDocumentDirectory + "/models"
 */
class IosFileStorage : FileStorage {

    /**
     * Directory name for model storage.
     */
    private val modelsDirName = "models"

    /**
     * Get the URL for the documents directory.
     */
    private fun getDocumentsDirectory(): NSURL {
        val paths = NSSearchPathForDirectoriesInDomains(
            NSDocumentDirectory,
            NSUserDomainMask,
            true
        )
        val documentsPath = paths.firstOrNull() as? String ?: ""
        return NSURL.fileURLWithPath(documentsPath)
    }

    /**
     * Get the URL for the models directory.
     */
    private fun getModelsDirUrl(): NSURL {
        val documentsUrl = getDocumentsDirectory()
        return documentsUrl.URLByAppendingPathComponent(modelsDirName)!!
    }

    override fun getModelDirectory(): String {
        return getModelsDirUrl().path ?: ""
    }

    override fun getFullPath(fileName: String): String {
        val modelsDir = getModelsDirUrl()
        return modelsDir.URLByAppendingPathComponent(fileName)?.path ?: ""
    }

    override fun getPartialPath(fileName: String): String {
        val modelsDir = getModelsDirUrl()
        return modelsDir.URLByAppendingPathComponent("$fileName.partial")?.path ?: ""
    }

    override fun fileExists(path: String): Boolean {
        val fileManager = NSFileManager.defaultManager
        return fileManager.fileExistsAtPath(path)
    }

    override fun getFileSize(path: String): Long {
        val fileManager = NSFileManager.defaultManager
        val attributes = fileManager.attributesOfItemAtPath(path, null)
        return attributes?.get("NSFileSize") as? Long ?: 0L
    }

    override fun deleteFile(path: String): Boolean {
        val fileManager = NSFileManager.defaultManager
        return try {
            fileManager.removeItemAtPath(path, null)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun renameFile(from: String, to: String): Boolean {
        val fileManager = NSFileManager.defaultManager
        return try {
            fileManager.moveItemAtPath(from, to, null)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun ensureModelDirectory(): Boolean {
        val fileManager = NSFileManager.defaultManager
        val modelsDir = getModelsDirUrl()

        if (fileManager.fileExistsAtPath(modelsDir.path ?: "")) {
            return true
        }

        return try {
            fileManager.createDirectoryAtURL(
                modelsDir,
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
        } catch (e: Exception) {
            false
        }
    }

    override fun writeFile(path: String, data: ByteArray, append: Boolean): Boolean {
        return try {
            // Ensure directory exists
            ensureModelDirectory()

            val nsData = NSData.dataWithBytes(data, data.size.toULong())

            if (append && fileExists(path)) {
                // Read existing data
                val existingData = NSData.dataWithContentsOfFile(path) ?: NSData()
                val combinedData = existingData.toMutableData()
                combinedData.appendData(nsData)
                combinedData.writeToFile(path, atomically = true)
            } else {
                nsData.writeToFile(path, atomically = true)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun readFile(path: String): ByteArray? {
        return try {
            val data = NSData.dataWithContentsOfFile(path) ?: return null
            data.bytes?.readBytes(data.length.toInt()) ?: null
        } catch (e: Exception) {
            null
        }
    }

    override fun listModelFiles(): List<String> {
        val fileManager = NSFileManager.defaultManager
        val modelsDir = getModelsDirUrl()

        if (!fileManager.fileExistsAtPath(modelsDir.path ?: "")) {
            return emptyList()
        }

        return try {
            val contents = fileManager.contentsOfDirectoryAtURL(
                modelsDir,
                includingPropertiesForKeys = null,
                options = 0u,
                error = null
            ) as? List<NSURL> ?: emptyList()

            contents
                .filter { !it.hasDirectoryPath && !it.path!!.endsWith(".partial") }
                .mapNotNull { it.lastPathComponent }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

/**
 * Extension to read bytes from NSData.
 */
private fun NSData.bytes(): ByteArray? {
    return try {
        val pointer = this.bytes ?: return null
        val size = this.length.toInt()
        ByteArray(size).also { bytes ->
            pointer.read(bytes, 0, size)
        }
    } catch (e: Exception) {
        null
    }
}