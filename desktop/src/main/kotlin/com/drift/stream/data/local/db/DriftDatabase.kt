package com.drift.stream.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.drift.stream.data.local.db.entity.AddonEntity
import com.drift.stream.data.local.db.entity.DownloadEntity
import com.drift.stream.data.local.db.entity.LibraryItemEntity
import com.drift.stream.data.local.db.entity.MetaCacheEntity
import com.drift.stream.data.local.db.entity.ProfileAddonPrefEntity
import com.drift.stream.data.local.db.entity.ProfileEntity
import com.drift.stream.data.local.db.entity.SearchHistoryEntity
import com.drift.stream.data.local.db.entity.WatchProgressEntity

@Database(
    entities = [
        AddonEntity::class,
        WatchProgressEntity::class,
        LibraryItemEntity::class,
        SearchHistoryEntity::class,
        MetaCacheEntity::class,
        DownloadEntity::class,
        ProfileEntity::class,
        ProfileAddonPrefEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class DriftDatabase : RoomDatabase()
