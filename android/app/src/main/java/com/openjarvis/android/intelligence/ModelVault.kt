package com.openjarvis.android.intelligence

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import java.io.File
import java.io.RandomAccessFile

class ModelVault(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("jarvis_models", Context.MODE_PRIVATE)
    private val externalDownloads = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
    val directory: File = File(externalDownloads ?: File(appContext.filesDir, "downloads"), "jarvis-models")

    fun availableModels(): List<File> = directory.listFiles()
        ?.filter { it.isFile && it.name.endsWith(".gguf", true) && hasGgufHeader(it) }
        ?.sortedBy { it.name.lowercase() } ?: emptyList()

    fun activeModel(): File? = preferences.getString("active_model", null)
        ?.let(::File)?.takeIf { it.isFile && hasGgufHeader(it) }

    fun select(file: File) {
        require(file.isFile && hasGgufHeader(file)) { "Only GGUF-header model files can be selected." }
        preferences.edit().putString("active_model", file.absolutePath).apply()
    }

    fun importFrom(context: Context, uri: Uri): File {
        directory.mkdirs()
        var advertisedSize = -1L
        val displayName = context.contentResolver.query(uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) null else {
                    val sizeColumn = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) advertisedSize = cursor.getLong(sizeColumn)
                    cursor.getString(cursor.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME))
                }
            } ?: "imported-model.gguf"
        require(displayName.endsWith(".gguf", true)) { "Choose a .gguf model file." }
        if (advertisedSize > 0) ModelResourcePolicy.storageIssue(advertisedSize, directory.usableSpace)
            ?.let { throw IllegalArgumentException(it) }
        val name = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
        val target = uniqueFile(name)
        val temporary = File(directory, ".${target.name}.partial")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: error("Android could not open this model file.")
            input.use { source -> temporary.outputStream().buffered().use { sink ->
                val buffer = ByteArray(1024 * 1024)
                var copied = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    copied += count
                    require(copied <= ModelResourcePolicy.MAX_MODEL_BYTES) { "Models larger than 4 GB are not supported." }
                    ModelResourcePolicy.storageIssue(count.toLong(), directory.usableSpace)?.let { throw IllegalArgumentException(it) }
                    sink.write(buffer, 0, count)
                }
            } }
            require(hasGgufHeader(temporary)) { "The selected file does not have a valid GGUF header." }
            check(temporary.renameTo(target)) { "Could not finalize the imported model." }
            return target
        } finally { temporary.delete() }
    }

    fun downloadStarter(downloadManager: DownloadManager): Long {
        checkNotNull(externalDownloads) { "Android external app storage is unavailable. Import a model from device storage instead." }
        directory.mkdirs()
        ModelResourcePolicy.storageIssue(ModelCatalog.starter.estimatedBytes, directory.usableSpace)?.let { throw IllegalStateException(it) }
        val target = File(directory, ModelCatalog.starter.filename)
        require(!target.exists()) { "The starter model is already downloaded." }
        val request = DownloadManager.Request(Uri.parse(ModelCatalog.starter.downloadUrl))
            .setTitle("JARVIS local model")
            .setDescription("Downloading ${ModelCatalog.starter.title} (~1.12 GB)")
            .setMimeType("application/octet-stream")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, "jarvis-models/${target.name}")
        return downloadManager.enqueue(request).also { id -> preferences.edit().putLong("download_id", id).apply() }
    }

    fun downloadId(): Long = preferences.getLong("download_id", -1L)

    fun queryDownload(manager: DownloadManager, id: Long): DownloadProgress? {
        if (id < 0) return null
        val cursor = manager.query(DownloadManager.Query().setFilterById(id)) ?: return null
        cursor.use { c ->
            if (!c.moveToFirst()) return null
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val current = c.getLongOrZero(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val total = c.getLongOrZero(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            val percent = if (total > 0) ((current * 100) / total).toInt().coerceIn(0, 100) else null
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                val model = File(directory, ModelCatalog.starter.filename)
                if (!hasGgufHeader(model)) return DownloadProgress(status, percent, current, total, "Downloaded file failed GGUF header validation.")
                preferences.edit().putString("active_model", model.absolutePath).remove("download_id").apply()
            }
            if (status == DownloadManager.STATUS_FAILED) preferences.edit().remove("download_id").apply()
            return DownloadProgress(status, percent, current, total, if (status == DownloadManager.STATUS_FAILED) "Download failed ($reason)." else "")
        }
    }

    fun cancelDownload(manager: DownloadManager) {
        val id = downloadId()
        if (id >= 0) manager.remove(id)
        preferences.edit().remove("download_id").apply()
        File(directory, ".${ModelCatalog.starter.filename}.partial").delete()
    }

    fun delete(file: File): Boolean {
        require(file.canonicalFile.parentFile == directory.canonicalFile) { "Model must be inside the JARVIS model folder." }
        val wasActive = activeModel()?.canonicalFile == file.canonicalFile
        val deleted = file.delete()
        if (deleted && wasActive) preferences.edit().remove("active_model").apply()
        return deleted
    }

    private fun uniqueFile(name: String): File {
        var target = File(directory, name)
        var suffix = 2
        while (target.exists()) {
            val stem = name.removeSuffix(".gguf")
            target = File(directory, "$stem-$suffix.gguf")
            suffix++
        }
        return target
    }

    private fun Cursor.getLongOrZero(column: String): Long = getColumnIndex(column).let { if (it >= 0) getLong(it) else 0L }
}

/** Header sanity check only; successful validation is not proof the complete model is intact or supported. */
internal fun hasGgufHeader(file: File): Boolean {
    if (!file.isFile || file.length() < 8) return false
    return try {
        RandomAccessFile(file, "r").use { raf ->
            raf.readByte() == 'G'.code.toByte() && raf.readByte() == 'G'.code.toByte() &&
                raf.readByte() == 'U'.code.toByte() && raf.readByte() == 'F'.code.toByte()
        }
    } catch (_: Exception) { false }
}

data class DownloadProgress(val status: Int, val percent: Int?, val downloaded: Long, val total: Long, val error: String)
