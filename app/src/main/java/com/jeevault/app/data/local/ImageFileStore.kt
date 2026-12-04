package com.jeevault.app.data.local

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Stores question images as binary JPEG files in app-private storage
 * (`filesDir/question_images/{uid}.jpg`) so Room never hits Android's 2 MB CursorWindow limit.
 * Encodes back to `data:image/jpeg;base64,...` on demand for 100% GitHub Gist compatibility.
 */
class ImageFileStore(context: Context) {
    private val imgDir = File(context.applicationContext.filesDir, "question_images").apply {
        if (!exists()) mkdirs()
    }

    private fun fileForUid(uid: String): File {
        val safe = uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "q_${System.nanoTime()}" }
        return File(imgDir, "$safe.jpg")
    }

    /**
     * If [dataUrlOrPath] is a base64 data URL, decodes and writes it to disk and returns the file path.
     * If it is already an existing local file path, returns it as-is.
     */
    suspend fun persistImage(uid: String, dataUrlOrPath: String): String = withContext(Dispatchers.IO) {
        if (dataUrlOrPath.isBlank()) return@withContext ""
        if (!dataUrlOrPath.startsWith("data:") && File(dataUrlOrPath).exists()) {
            return@withContext dataUrlOrPath
        }
        val target = fileForUid(uid)
        runCatching {
            val b64 = dataUrlOrPath.substringAfter(",", dataUrlOrPath)
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            if (bytes.isNotEmpty()) {
                target.writeBytes(bytes)
                target.absolutePath
            } else {
                ""
            }
        }.getOrDefault("")
    }

    /**
     * Converts a local file path back into a `data:image/jpeg;base64,...` string for GitHub Gist push / JSON export.
     */
    suspend fun toDataUrl(dataUrlOrPath: String): String = withContext(Dispatchers.IO) {
        if (dataUrlOrPath.isBlank()) return@withContext ""
        if (dataUrlOrPath.startsWith("data:")) return@withContext dataUrlOrPath
        val f = File(dataUrlOrPath)
        if (!f.exists()) return@withContext ""
        runCatching {
            val bytes = f.readBytes()
            "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    suspend fun pruneUnused(activePaths: Set<String>) = withContext(Dispatchers.IO) {
        val files = imgDir.listFiles() ?: return@withContext
        for (f in files) {
            if (!activePaths.contains(f.absolutePath)) {
                runCatching { f.delete() }
            }
        }
    }
}
