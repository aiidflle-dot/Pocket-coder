package com.pocketcoder.app.data.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.pocketcoder.app.data.model.LocalFileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Manages local scratchpad files inside app-private storage and exports files
 * safely to Android device storage using MediaStore.Downloads or SAF URIs.
 */
class LocalFileRepository(private val context: Context) {

    private val rootDir: File
        get() = File(context.filesDir, "local_files").apply { mkdirs() }

    suspend fun ensureWelcomeFile() = withContext(Dispatchers.IO) {
        val dir = rootDir
        if (dir.listFiles().isNullOrEmpty()) {
            File(dir, "welcome.kt").writeText(
                """// Welcome to PocketCoder!
// Use this local workspace for notes, snippets, or edits before pushing to GitHub.
//
// Quick start:
// 1. Open Settings -> paste a free Gemini API key or OpenRouter API key.
// 2. Paste a GitHub PAT (Contents: Read & Write) to browse & commit repos.
// 3. Use Export below to save any file to your phone's Downloads folder.

fun greet(name: String = "Developer"): String {
    return "Hello, ${'$'}name — happy mobile coding!"
}
""".trimIndent() + "\n"
            )
        }
    }

    suspend fun listFiles(): List<LocalFileEntry> = withContext(Dispatchers.IO) {
        rootDir.walkTopDown()
            .filter { it.isFile }
            .map { file ->
                val rel = file.relativeTo(rootDir).path.replace('\\', '/')
                LocalFileEntry(
                    name = file.name,
                    relativePath = rel,
                    sizeBytes = file.length(),
                    lastModifiedMs = file.lastModified()
                )
            }
            .sortedByDescending { it.lastModifiedMs }
            .toList()
    }

    suspend fun readFile(relativePath: String): String = withContext(Dispatchers.IO) {
        resolveSafe(relativePath).readText(Charsets.UTF_8)
    }

    suspend fun writeFile(relativePath: String, content: String): LocalFileEntry =
        withContext(Dispatchers.IO) {
            val file = resolveSafe(relativePath)
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            LocalFileEntry(
                name = file.name,
                relativePath = file.relativeTo(rootDir).path.replace('\\', '/'),
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified()
            )
        }

    suspend fun deleteFile(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val file = resolveSafe(relativePath)
        if (file.exists()) file.delete() else false
    }

    suspend fun renameFile(oldPath: String, newName: String): LocalFileEntry =
        withContext(Dispatchers.IO) {
            val source = resolveSafe(oldPath)
            val cleanName = newName.trim().replace('/', '_').replace('\\', '_')
            if (cleanName.isBlank()) throw IllegalArgumentException("Filename cannot be empty")
            val parent = source.parentFile ?: rootDir
            val dest = File(parent, cleanName)
            if (dest.exists()) throw IOException("A file named '$cleanName' already exists")
            if (!source.renameTo(dest)) throw IOException("Could not rename file")
            LocalFileEntry(
                name = dest.name,
                relativePath = dest.relativeTo(rootDir).path.replace('\\', '/'),
                sizeBytes = dest.length(),
                lastModifiedMs = dest.lastModified()
            )
        }

    /**
     * Imports text from a user-selected Android Storage Access Framework document URI.
     */
    suspend fun importFromUri(uri: Uri): Pair<String, String> = withContext(Dispatchers.IO) {
        val name = queryDisplayName(uri) ?: "imported.txt"
        val content = context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        } ?: throw IOException("Could not read selected file")
        val saved = writeFile(uniqueName(name), content)
        saved.relativePath to content
    }

    /**
     * Exports text to a user-selected SAF URI (works on all Android versions).
     */
    suspend fun exportToUri(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.flush()
        } ?: throw IOException("Could not open destination file for writing")
    }

    /**
     * One-tap export into Downloads/PocketCoder/ on Android 10+ (API 29+).
     * Returns a user-friendly saved path message, or throws UnsupportedOperationException
     * on API 26-28 so the UI falls back to the SAF CreateDocument picker.
     */
    suspend fun exportToDownloads(fileName: String, content: String): String =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                throw UnsupportedOperationException("Use Save As on Android 9 and older")
            }
            val safeName = fileName.substringAfterLast('/').ifBlank { "snippet.txt" }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, guessMimeType(safeName))
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PocketCoder")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not create file in Downloads")
            try {
                resolver.openOutputStream(itemUri)?.use { stream ->
                    stream.write(content.toByteArray(Charsets.UTF_8))
                    stream.flush()
                } ?: throw IOException("Could not write to Downloads file")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                "Downloads/PocketCoder/$safeName"
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
        }

    /**
     * Writes a temporary copy inside cache/exports/ for Android Sharesheet intents.
     */
    suspend fun writeShareCacheFile(fileName: String, content: String): File =
        withContext(Dispatchers.IO) {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.substringAfterLast('/').ifBlank { "snippet.txt" }
            val file = File(exportDir, safeName)
            file.writeText(content, Charsets.UTF_8)
            file
        }

    private fun resolveSafe(relativePath: String): File {
        val cleaned = relativePath.replace('\\', '/').trim().removePrefix("/")
        if (cleaned.isEmpty()) throw IllegalArgumentException("File path cannot be empty")
        val target = File(rootDir, cleaned).canonicalFile
        val rootCanonical = rootDir.canonicalFile
        if (!target.path.startsWith(rootCanonical.path + File.separator)) {
            throw SecurityException("Invalid local file path")
        }
        return target
    }

    private fun uniqueName(rawName: String): String {
        val clean = rawName.replace('/', '_').replace('\\', '_').trim().ifBlank { "imported.txt" }
        var candidate = clean
        var index = 1
        val base = clean.substringBeforeLast('.', clean)
        val ext = clean.substringAfterLast('.', "").let { if (it.isEmpty() || it == clean) "" else ".$it" }
        while (File(rootDir, candidate).exists()) {
            candidate = "${base}_$index$ext"
            index++
        }
        return candidate
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    companion object {
        fun guessMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
            "kt", "java", "py", "js", "ts", "tsx", "jsx", "c", "cpp", "h", "rs", "go", "sh",
            "yml", "yaml", "toml", "gradle", "kts", "md", "txt", "css", "sql", "properties" -> "text/plain"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "html", "htm" -> "text/html"
            else -> "text/plain"
        }
    }
}
