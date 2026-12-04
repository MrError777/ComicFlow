package com.example.comicflow.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SeriesEntity::class,
        VolumeEntity::class,
        ChapterEntity::class,
        BookmarkEntity::class,
        CollectionEntity::class,
        SeriesCollectionCrossRef::class,
        DisplayPresetEntity::class,
        WatchedFolderEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ComicFlowDatabase : RoomDatabase() {
    abstract fun comicDao(): ComicDao

    companion object {
        @Volatile
        private var INSTANCE: ComicFlowDatabase? = null

        fun getInstance(context: Context): ComicFlowDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ComicFlowDatabase::class.java,
                    "comicflow_library.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
