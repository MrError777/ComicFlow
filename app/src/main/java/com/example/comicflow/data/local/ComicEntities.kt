package com.example.comicflow.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.comicflow.core.model.DisplayFilterConfig

@Entity(tableName = "series")
data class SeriesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val author: String = "",
    val description: String = "",
    val coverPath: String? = null,
    val isFavorite: Boolean = false,
    val readingDirectionOverride: String? = null, // null = follow global, or "LTR"/"RTL"/"AUTO"
    val displayPresetId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "volumes",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("seriesId")]
)
data class VolumeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val seriesId: Long,
    val title: String,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = VolumeEntity::class,
            parentColumns = ["id"],
            childColumns = ["volumeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("seriesId"), Index("volumeId")]
)
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val seriesId: Long,
    val volumeId: Long,
    val title: String,
    val chapterNumber: Double? = null,
    val sortOrder: Int = 0,
    val sourceUri: String,
    val sourceFormat: String,
    val subFolderOrNestedPath: String? = null,
    val pageStartIndex: Int = 0,          // Supports virtual split chapters without duplicating files
    val pageEndIndex: Int? = null,        // Inclusive upper bound if split, null = end of archive
    val pageCount: Int = 0,
    val lastReadPage: Int = 0,
    val isCompleted: Boolean = false,
    val isCopiedToAppStorage: Boolean = false,
    val isBroken: Boolean = false,
    val errorMessage: String? = null,
    val fileSizeBytes: Long = 0L,
    val customSpreadOverrides: String = "", // Comma-separated page indices toggled manually
    val createdAt: Long = System.currentTimeMillis(),
    val lastReadAt: Long? = null
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("chapterId")]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val chapterId: Long,
    val pageIndex: Int,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "series_collections",
    primaryKeys = ["seriesId", "collectionId"],
    foreignKeys = [
        ForeignKey(entity = SeriesEntity::class, parentColumns = ["id"], childColumns = ["seriesId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CollectionEntity::class, parentColumns = ["id"], childColumns = ["collectionId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("collectionId")]
)
data class SeriesCollectionCrossRef(
    val seriesId: Long,
    val collectionId: Long
)

@Entity(tableName = "display_presets")
data class DisplayPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val brightness: Float = 0f,
    val exposure: Float = 0f,
    val lightness: Float = 0f,
    val gamma: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f,
    val whitePointIntensity: Float = 1f,
    val blackOverlayOpacity: Float = 0f,
    val smartWhiteDimmingEnabled: Boolean = false,
    val smartWhiteThreshold: Float = 0.80f,
    val smartWhiteIntensity: Float = 0.45f,
    val tintColorHex: Long = 0L,
    val tintOpacity: Float = 0f,
    val isBuiltIn: Boolean = false
) {
    fun toConfig(): DisplayFilterConfig = DisplayFilterConfig(
        presetId = id,
        presetName = name,
        brightness = brightness,
        exposure = exposure,
        lightness = lightness,
        gamma = gamma,
        contrast = contrast,
        saturation = saturation,
        warmth = warmth,
        whitePointIntensity = whitePointIntensity,
        blackOverlayOpacity = blackOverlayOpacity,
        smartWhiteDimmingEnabled = smartWhiteDimmingEnabled,
        smartWhiteThreshold = smartWhiteThreshold,
        smartWhiteIntensity = smartWhiteIntensity,
        tintColorHex = tintColorHex,
        tintOpacity = tintOpacity
    )

    companion object {
        fun fromConfig(config: DisplayFilterConfig, isBuiltIn: Boolean = false): DisplayPresetEntity =
            DisplayPresetEntity(
                id = config.presetId,
                name = config.presetName,
                brightness = config.brightness,
                exposure = config.exposure,
                lightness = config.lightness,
                gamma = config.gamma,
                contrast = config.contrast,
                saturation = config.saturation,
                warmth = config.warmth,
                whitePointIntensity = config.whitePointIntensity,
                blackOverlayOpacity = config.blackOverlayOpacity,
                smartWhiteDimmingEnabled = config.smartWhiteDimmingEnabled,
                smartWhiteThreshold = config.smartWhiteThreshold,
                smartWhiteIntensity = config.smartWhiteIntensity,
                tintColorHex = config.tintColorHex,
                tintOpacity = config.tintOpacity,
                isBuiltIn = isBuiltIn
            )
    }
}

@Entity(tableName = "watched_folders")
data class WatchedFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val treeUri: String,
    val displayName: String,
    val lastScannedAt: Long = System.currentTimeMillis()
)
