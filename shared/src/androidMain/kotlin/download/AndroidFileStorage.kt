package download

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/**
 * Android implementation of FileStorage.
 *
 * Uses the app's internal storage directory for model files.
 * Path: context.filesDir.absolutePath + "/models"
 */
class AndroidFileStorage(private val context: Context) : FileStorage {

    /**
     * Directory name for model storage.
     */
    private val modelsDirName = "models"

    /**
     * Get the models directory, creating it if necessary.
     */
    private fun getModelsDirFile(): File {
        val dir = File(context.filesDir, modelsDirName)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    override fun getModelDirectory(): String {
        return getModelsDirFile().absolutePath
    }

    override fun getFullPath(fileName: String): String {
        return File(getModelsDirFile(), fileName).absolutePath
    }

    override fun getPartialPath(fileName: String): String {
        return File(getModelsDirFile(), "$fileName.partial").absolutePath
    }

    override fun fileExists(path: String): Boolean {
        return File(path).exists()
    }

    override fun getFileSize(path: String): Long {
        val file = File(path)
        return if (file.exists()) file.length() else 0L
    }

    override fun deleteFile(path: String): Boolean {
        val file = File(path)
        return if (file.exists()) file.delete() else false
    }

    override fun renameFile(from: String, to: String): Boolean {
        val source = File(from)
        val dest = File(to)
        return source.renameTo(dest)
    }

    override fun ensureModelDirectory(): Boolean {
        val dir = getModelsDirFile()
        return dir.exists() || dir.mkdirs()
    }

    override fun writeFile(path: String, data: ByteArray, append: Boolean): Boolean {
        return try {
            val file = File(path)
            // Ensure parent directory exists
            file.parentFile?.mkdirs()

            FileOutputStream(file, append).use { output ->
                output.write(data)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun readFile(path: String): ByteArray? {
        return try {
            val file = File(path)
            if (file.exists()) file.readBytes() else null
        } catch (e: Exception) {
            null
        }
    }

    override fun listModelFiles(): List<String> {
        val dir = getModelsDirFile()
        if (!dir.exists() || !dir.isDirectory) return emptyList()

        return dir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".partial") }
            ?.map { it.name }
            ?: emptyList()
    }
}