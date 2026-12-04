package com.example.comicflow.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ComicDao {
    // Series
    @Query("SELECT * FROM series ORDER BY updatedAt DESC")
    fun observeAllSeries(): Flow<List<SeriesEntity>>

    @Query("SELECT * FROM series WHERE id = :seriesId")
    fun observeSeriesById(seriesId: Long): Flow<SeriesEntity?>

    @Query("SELECT * FROM series WHERE id = :seriesId")
    suspend fun getSeriesById(seriesId: Long): SeriesEntity?

    @Query("SELECT * FROM series WHERE LOWER(title) = LOWER(:title) LIMIT 1")
    suspend fun findSeriesByTitle(title: String): SeriesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSeries(series: SeriesEntity): Long

    @Update
    suspend fun updateSeries(series: SeriesEntity)

    @Delete
    suspend fun deleteSeries(series: SeriesEntity)

    // Volumes
    @Query("SELECT * FROM volumes WHERE seriesId = :seriesId ORDER BY sortOrder ASC, id ASC")
    fun observeVolumesForSeries(seriesId: Long): Flow<List<VolumeEntity>>

    @Query("SELECT * FROM volumes WHERE seriesId = :seriesId ORDER BY sortOrder ASC, id ASC")
    suspend fun getVolumesForSeries(seriesId: Long): List<VolumeEntity>

    @Query("SELECT * FROM volumes WHERE seriesId = :seriesId AND LOWER(title) = LOWER(:title) LIMIT 1")
    suspend fun findVolumeByTitle(seriesId: Long, title: String): VolumeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVolume(volume: VolumeEntity): Long

    @Update
    suspend fun updateVolume(volume: VolumeEntity)

    @Delete
    suspend fun deleteVolume(volume: VolumeEntity)

    // Chapters
    @Query("SELECT * FROM chapters ORDER BY lastReadAt DESC, createdAt DESC")
    fun observeAllChapters(): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters")
    suspend fun getAllChaptersSnapshot(): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE seriesId = :seriesId ORDER BY volumeId ASC, sortOrder ASC, id ASC")
    fun observeChaptersForSeries(seriesId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE seriesId = :seriesId ORDER BY volumeId ASC, sortOrder ASC, id ASC")
    suspend fun getChaptersForSeries(seriesId: Long): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :chapterId")
    suspend fun getChapterById(chapterId: Long): ChapterEntity?

    @Query("SELECT * FROM chapters WHERE id = :chapterId")
    fun observeChapterById(chapterId: Long): Flow<ChapterEntity?>

    @Query("SELECT * FROM chapters WHERE sourceUri = :sourceUri")
    suspend fun findChaptersBySourceUri(sourceUri: String): List<ChapterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapter(chapter: ChapterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapters(chapters: List<ChapterEntity>)

    @Update
    suspend fun updateChapter(chapter: ChapterEntity)

    @Delete
    suspend fun deleteChapter(chapter: ChapterEntity)

    @Query("UPDATE chapters SET lastReadPage = :page, isCompleted = :completed, lastReadAt = :timestamp WHERE id = :chapterId")
    suspend fun updateReadingProgress(chapterId: Long, page: Int, completed: Boolean, timestamp: Long)

    // Bookmarks
    @Query("SELECT * FROM bookmarks WHERE chapterId = :chapterId ORDER BY pageIndex ASC")
    fun observeBookmarksForChapter(chapterId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE chapterId = :chapterId AND pageIndex = :pageIndex")
    suspend fun deleteBookmarkAt(chapterId: Long, pageIndex: Int)

    @Delete
    suspend fun deleteBookmark(bookmark: BookmarkEntity)

    // Collections
    @Query("SELECT * FROM collections ORDER BY name ASC")
    fun observeAllCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM series_collections")
    fun observeAllSeriesCollections(): Flow<List<SeriesCollectionCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Delete
    suspend fun deleteCollection(collection: CollectionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addSeriesToCollection(ref: SeriesCollectionCrossRef)

    @Delete
    suspend fun removeSeriesFromCollection(ref: SeriesCollectionCrossRef)

    // Display Presets
    @Query("SELECT * FROM display_presets ORDER BY isBuiltIn DESC, name ASC")
    fun observeDisplayPresets(): Flow<List<DisplayPresetEntity>>

    @Query("SELECT * FROM display_presets WHERE id = :id")
    suspend fun getDisplayPreset(id: String): DisplayPresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDisplayPreset(preset: DisplayPresetEntity)

    @Delete
    suspend fun deleteDisplayPreset(preset: DisplayPresetEntity)

    // Watched Folders
    @Query("SELECT * FROM watched_folders ORDER BY displayName ASC")
    fun observeWatchedFolders(): Flow<List<WatchedFolderEntity>>

    @Query("SELECT * FROM watched_folders")
    suspend fun getWatchedFolders(): List<WatchedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchedFolder(folder: WatchedFolderEntity): Long

    @Update
    suspend fun updateWatchedFolder(folder: WatchedFolderEntity)

    @Delete
    suspend fun deleteWatchedFolder(folder: WatchedFolderEntity)
}
