package com.example.comicflow.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.comicflow.archive.ArchiveHandler
import com.example.comicflow.core.format.FormatDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class StorageStats(
    val managedLibraryBytes: Long,
    val coversBytes: Long,
    val tempCacheBytes: Long,
    val exportsBytes: Long
) {
    val totalBytes: Long
        get() = managedLibraryBytes + coversBytes + tempCacheBytes + exportsBytes
}

class StorageManager(
    private val context: Context,
    private val archiveHandler: ArchiveHandler
) {
    val managedLibraryDir: File
        get() = File(context.filesDir, "managed_library").apply { mkdirs() }

    val coversDir: File
        get() = File(context.filesDir, "covers").apply { mkdirs() }

    val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    fun takePersistablePermission(uri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            // Some transient pickers do not support persistable permissions; handled gracefully
        }
    }

    suspend fun copyUriToManagedLibrary(uri: Uri, displayName: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val dest = File(managedLibraryDir, "${System.currentTimeMillis()}_$safeName")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to read source URI for copy")
                Uri.fromFile(dest)
            }
        }

    suspend fun copySampleComicAssetToManagedLibrary(): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dest = File(managedLibraryDir, "ComicFlow_Sample_Issue_01.cbz")
                if (!dest.exists() || dest.length() == 0L) {
                    context.assets.open("sample_comicflow_demo.cbz").use { input ->
                        FileOutputStream(dest).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                Uri.fromFile(dest)
            }
        }

    suspend fun readSampleComicAssetBytes(): ByteArray? = withContext(Dispatchers.IO) {
        try {
            context.assets.open("sample_comicflow_demo.cbz").use { it.readBytes() }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun saveCoverBitmapBytes(seriesId: Long, bytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            val file = File(coversDir, "cover_${seriesId}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { it.write(bytes) }
            file.absolutePath
        }

    suspend fun readRawUriBytes(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun writeBytesToExportUri(destUri: Uri, bytes: ByteArray): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    out.write(bytes)
                } ?: error("Cannot open destination URI for writing")
                bytes.size.toLong()
            }
        }

    suspend fun writeFileToExportUri(destUri: Uri, sourceFile: File): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: error("Cannot open destination URI for writing")
                sourceFile.length()
            }
        }

    fun createShareIntent(file: File, mimeType: String, chooserTitle: String): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle)
    }

    suspend fun deletePhysicalSource(uriString: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).delete()
            } else {
                DocumentFile.fromSingleUri(context, uri)?.delete() ?: false
            }
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun checkUriAccessible(uriString: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file" && uri.path != null) {
                return@withContext File(uri.path!!).exists()
            }
            if (uriString.contains("/tree/")) {
                return@withContext DocumentFile.fromTreeUri(context, uri)?.exists() == true
            }
            context.contentResolver.openInputStream(uri)?.use { true } ?: false
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun scanTreeForArchivesAndFolders(treeUri: Uri): List<Pair<Uri, String>> =
        withContext(Dispatchers.IO) {
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
            val results = mutableListOf<Pair<Uri, String>>()
            val children = root.listFiles()
            var hasDirectImages = false
            for (child in children) {
                val name = child.name ?: continue
                if (child.isFile) {
                    when {
                        FormatDetector.isProbableArchiveName(name) -> results.add(child.uri to name)
                        FormatDetector.isProbableImageName(name) -> hasDirectImages = true
                    }
                } else if (child.isDirectory) {
                    val subFiles = child.listFiles()
                    if (subFiles.any { it.isFile && FormatDetector.isProbableImageName(it.name ?: "") }) {
                        results.add(child.uri to name)
                    }
                    subFiles.filter { it.isFile && FormatDetector.isProbableArchiveName(it.name ?: "") }
                        .forEach { results.add(it.uri to (it.name ?: "archive")) }
                }
            }
            if (hasDirectImages && results.isEmpty()) {
                results.add(treeUri to (root.name ?: "Folder"))
            }
            results
        }

    suspend fun getStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        StorageStats(
            managedLibraryBytes = dirSize(managedLibraryDir),
            coversBytes = dirSize(coversDir),
            tempCacheBytes = archiveHandler.getCacheSizeBytes(),
            exportsBytes = dirSize(exportsDir)
        )
    }

    suspend fun clearCachesAndExports() = withContext(Dispatchers.IO) {
        archiveHandler.clearTemporaryCaches()
        exportsDir.deleteRecursively()
        exportsDir.mkdirs()
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
