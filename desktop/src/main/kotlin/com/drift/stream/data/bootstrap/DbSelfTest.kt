package com.drift.stream.data.bootstrap

import androidx.room.useReaderConnection
import com.drift.stream.data.local.db.DB_FILE_NAME
import com.drift.stream.data.local.db.DB_SUBDIR
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.di.appModule
import com.drift.stream.di.dataModule
import com.drift.stream.di.dispatchersModule
import com.drift.stream.di.settingsModule
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.platform.DATA_DIR_OVERRIDE_PROPERTY
import kotlinx.coroutines.runBlocking
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.io.File

private const val SELFTEST_META_ID = "tt-selftest"

fun runDbSelfTest(dataDir: File): Boolean {
    dataDir.mkdirs()
    System.setProperty(DATA_DIR_OVERRIDE_PROPERTY, dataDir.absolutePath)
    val koin =
        startKoin {
            modules(dispatchersModule, appModule, settingsModule, dataModule)
        }.koin
    return try {
        runBlocking {
            koin.get<DataBootstrap>().ensureInitialized()
            val db = koin.get<DriftDatabase>()
            val sqliteVersion = querySqliteVersion(db)
            val profileCount = db.profileDao().count()
            val library = koin.get<LibraryRepository>()
            library.setStatus(
                LibraryMetaSnapshot(id = SELFTEST_META_ID, type = "movie", name = "SelfTest"),
                ListStatus.WATCHING,
            )
            val loadedStatus = library.getItem(SELFTEST_META_ID)?.status
            val dbFile = dataDir.resolve(DB_SUBDIR).resolve(DB_FILE_NAME)
            val roundTripOk =
                loadedStatus == ListStatus.WATCHING &&
                    profileCount >= 1 &&
                    sqliteVersion.isNotBlank() &&
                    dbFile.isFile
            val osName = System.getProperty("os.name").orEmpty()
            println(
                formatSelfTestResult(
                    osName = osName,
                    sqliteVersion = sqliteVersion,
                    profileCount = profileCount,
                    roundTripOk = roundTripOk,
                    dbPath = dbFile.absolutePath,
                ),
            )
            roundTripOk
        }
    } finally {
        stopKoin()
    }
}

private suspend fun querySqliteVersion(db: DriftDatabase): String =
    db.useReaderConnection { transactor ->
        transactor.usePrepared("SELECT sqlite_version()") { stmt ->
            if (stmt.step()) stmt.getText(0) else ""
        }
    }

private fun formatSelfTestResult(
    osName: String,
    sqliteVersion: String,
    profileCount: Int,
    roundTripOk: Boolean,
    dbPath: String,
): String =
    buildString {
        append("RESULT {")
        append("\"os\":\"").append(jsonEscape(osName)).append("\",")
        append("\"sqliteVersion\":\"").append(jsonEscape(sqliteVersion)).append("\",")
        append("\"profileCount\":").append(profileCount).append(',')
        append("\"roundTripOk\":").append(roundTripOk).append(',')
        append("\"dbPath\":\"").append(jsonEscape(dbPath)).append('"')
        append('}')
    }

private fun jsonEscape(raw: String): String =
    buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                else -> append(ch)
            }
        }
    }
