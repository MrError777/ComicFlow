package com.example.comicflow.archive

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

object ArchiveSecurity {
    const val MAX_ENTRY_COUNT = 25_000
    const val MAX_SINGLE_ENTRY_BYTES = 256L * 1024L * 1024L // 256 MB
    const val MAX_TOTAL_EXTRACTED_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB

    fun sanitizeEntryPath(rawPath: String): String? {
        if (rawPath.contains('\u0000')) return null
        val normalized = rawPath.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/')
        val safeSegments = ArrayList<String>(segments.size)
        for (segment in segments) {
            when {
                segment.isEmpty() || segment == "." -> continue
                segment == ".." -> return null // Reject path traversal
                else -> safeSegments.add(segment)
            }
        }
        if (safeSegments.isEmpty()) return null
        val result = safeSegments.joinToString("/")
        // Skip macOS resource fork metadata
        if (result.startsWith("__MACOSX/") || result.substringAfterLast('/').startsWith("._")) {
            return null
        }
        return result
    }

    fun resolveSafeTargetFile(baseDir: File, entryPath: String): File? {
        val safePath = sanitizeEntryPath(entryPath) ?: return null
        val target = File(baseDir, safePath)
        val baseCanonical = baseDir.canonicalPath
        val targetCanonical = target.canonicalPath
        if (targetCanonical != baseCanonical && !targetCanonical.startsWith(baseCanonical + File.separator)) {
            return null
        }
        return target
    }

    fun copyWithLimit(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long = MAX_SINGLE_ENTRY_BYTES
    ): Long {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IOException("Archive entry exceeds safety limit (${maxBytes / (1024 * 1024)} MB)")
            }
            output.write(buffer, 0, read)
        }
        return total
    }
}
