package com.example.comicflow.archive

import android.net.Uri
import com.example.comicflow.core.format.FormatDetector
import com.example.comicflow.core.model.ArchiveFormat
import com.example.comicflow.core.model.BundleAnalysisProposal
import com.example.comicflow.core.model.DetectedChapterNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

/**
 * Analyzes multi-chapter ZIP bundles (folder-based chapters, nested CBZ/CBR/ZIP/7Z/TAR archives,
 * volume subfolders, and loose image sequences) without permanently extracting every nested file.
 */
class BundleAnalyzer(private val archiveHandler: ArchiveHandler) {

    suspend fun analyzeBundle(uriString: String): Result<BundleAnalysisProposal> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            val displayName = archiveHandler.resolveDisplayName(uri)
            val sizeBytes = archiveHandler.resolveFileSize(uri)
            val format = archiveHandler.detectFormat(uriString, displayName)
            require(format == ArchiveFormat.ZIP || format == ArchiveFormat.CBZ) {
                "Bundle analyzer inspects ZIP/CBZ collections (detected: ${format.label})"
            }

            val localFile = archiveHandler.ensureSeekableFile(uri, displayName)
                ?: error("Could not access archive file")

            analyzeLocalZipFile(uriString, displayName, sizeBytes, format, localFile)
        }
    }

    fun analyzeLocalZipFile(
        uriString: String,
        displayName: String,
        sizeBytes: Long,
        format: ArchiveFormat,
        localFile: File
    ): BundleAnalysisProposal {
        val folderImages = linkedMapOf<String, MutableList<Pair<String, Long>>>()
        val nestedArchives = mutableListOf<Triple<String, Long, ArchiveFormat>>()
        val unclassified = mutableListOf<String>()
        var entryCount = 0

        ZipFile(localFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                if (++entryCount > ArchiveSecurity.MAX_ENTRY_COUNT) break
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val safePath = ArchiveSecurity.sanitizeEntryPath(entry.name) ?: continue
                val entrySize = entry.size.coerceAtLeast(0L)

                when {
                    FormatDetector.isProbableArchiveName(safePath) -> {
                        val header = zip.getInputStream(entry).use { FormatDetector.readHeader(it, 512) }
                        val nestedFmt = FormatDetector.detectArchiveFormat(header, safePath)
                        if (nestedFmt != ArchiveFormat.UNKNOWN) {
                            nestedArchives.add(Triple(safePath, entrySize, nestedFmt))
                        } else {
                            unclassified.add(safePath)
                        }
                    }
                    FormatDetector.isProbableImageName(safePath) -> {
                        val parentDir = safePath.substringBeforeLast('/', "")
                        folderImages.getOrPut(parentDir) { mutableListOf() }
                            .add(safePath to entrySize)
                    }
                    else -> {
                        // Keep non-image, non-archive files visible in unclassified instead of silently discarding
                        unclassified.add(safePath)
                    }
                }
            }
        }

        // Determine root series title
        val baseTitle = displayName.substringBeforeLast('.').replace('_', ' ').trim()
        val allPaths = folderImages.keys.filter { it.isNotEmpty() } + nestedArchives.map { it.first }
        val commonTopFolder = findCommonRootFolder(allPaths)
        val seriesTitle = commonTopFolder?.replace('_', ' ')?.trim()?.ifBlank { baseTitle } ?: baseTitle

        val nodes = mutableListOf<DetectedChapterNode>()

        // Convert image folders into chapter nodes
        for ((folderPath, images) in folderImages) {
            val sortedImages = images.sortedWith { a, b -> NaturalSort.compareNatural(a.first, b.first) }
            val strippedPath = stripRootPrefix(folderPath, commonTopFolder)
            val segments = strippedPath.split('/').filter { it.isNotBlank() }

            val volumeLabel = when {
                segments.size >= 2 -> segments[segments.size - 2].replace('_', ' ')
                else -> "Volume 01"
            }
            val rawChapterName = segments.lastOrNull()?.ifBlank { baseTitle } ?: baseTitle
            val parsed = NaturalSort.parseChapterName(rawChapterName)
            val finalVolume = if (parsed.volumeNumber != null && segments.size < 2) {
                "Volume ${formatNumber(parsed.volumeNumber)}"
            } else {
                volumeLabel
            }

            nodes.add(
                DetectedChapterNode(
                    id = UUID.randomUUID().toString(),
                    proposedTitle = parsed.displayTitle,
                    proposedVolume = finalVolume,
                    chapterNumber = parsed.chapterNumber,
                    isSpecial = parsed.isSpecial,
                    sourcePath = folderPath,
                    isNestedArchive = false,
                    nestedArchiveFormat = null,
                    imageCount = sortedImages.size,
                    totalBytes = sortedImages.sumOf { it.second },
                    sampleEntryNames = sortedImages.take(4).map { it.first.substringAfterLast('/') },
                    included = true
                )
            )
        }

        // Convert nested archives into chapter nodes
        for ((archivePath, nestedSize, nestedFmt) in nestedArchives) {
            val strippedPath = stripRootPrefix(archivePath, commonTopFolder)
            val parentSegments = strippedPath.substringBeforeLast('/', "").split('/').filter { it.isNotBlank() }
            val fileName = archivePath.substringAfterLast('/')
            val parsed = NaturalSort.parseChapterName(fileName)
            val volumeLabel = when {
                parentSegments.isNotEmpty() -> parentSegments.last().replace('_', ' ')
                parsed.volumeNumber != null -> "Volume ${formatNumber(parsed.volumeNumber)}"
                else -> "Volume 01"
            }
            nodes.add(
                DetectedChapterNode(
                    id = UUID.randomUUID().toString(),
                    proposedTitle = parsed.displayTitle,
                    proposedVolume = volumeLabel,
                    chapterNumber = parsed.chapterNumber,
                    isSpecial = parsed.isSpecial,
                    sourcePath = archivePath,
                    isNestedArchive = true,
                    nestedArchiveFormat = nestedFmt,
                    imageCount = 0, // Counted lazily on open so we don't extract all nested archives
                    totalBytes = nestedSize,
                    sampleEntryNames = listOf("${nestedFmt.label} • Nested archive"),
                    included = true
                )
            )
        }

        // Natural numeric sort across all detected chapters
        val sortedNodes = nodes.sortedWith { a, b ->
            val pa = NaturalSort.parseChapterName("${a.proposedVolume} ${a.proposedTitle}")
            val pb = NaturalSort.parseChapterName("${b.proposedVolume} ${b.proposedTitle}")
            NaturalSort.compareChapters(pa, pb)
        }

        return BundleAnalysisProposal(
            archiveUri = uriString,
            archiveDisplayName = displayName,
            proposedSeriesTitle = seriesTitle,
            detectedFormat = format,
            chapters = sortedNodes,
            unclassifiedFiles = unclassified.sortedWith(NaturalSort.comparator),
            totalPages = sortedNodes.sumOf { it.imageCount },
            totalCompressedSizeBytes = sizeBytes
        )
    }

    private fun findCommonRootFolder(paths: List<String>): String? {
        if (paths.isEmpty()) return null
        val topSegments = paths.map { it.substringBefore('/') }.distinct()
        if (topSegments.size == 1 && paths.all { it.contains('/') }) {
            return topSegments.first()
        }
        return null
    }

    private fun stripRootPrefix(path: String, root: String?): String {
        if (root.isNullOrBlank()) return path
        return when {
            path == root -> ""
            path.startsWith("$root/") -> path.removePrefix("$root/")
            else -> path
        }
    }

    private fun formatNumber(value: Double): String {
        return if (value % 1.0 == 0.0) String.format("%02d", value.toInt()) else value.toString()
    }
}
