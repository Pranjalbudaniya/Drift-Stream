package com.drift.stream.data.local.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File

const val DB_SUBDIR = "db"
const val DB_FILE_NAME = "drift-stream.db"

fun createDriftDatabase(
    dbFile: File,
    ioDispatcher: CoroutineDispatcher,
): DriftDatabase {
    dbFile.parentFile?.mkdirs()
    return Room
        .databaseBuilder<DriftDatabase>(
            name = dbFile.absolutePath,
        ).setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(ioDispatcher)
        .fallbackToDestructiveMigration(dropAllTables = false)
        .build()
}
