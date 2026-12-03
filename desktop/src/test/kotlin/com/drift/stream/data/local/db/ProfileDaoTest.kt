package com.drift.stream.data.local.db

import com.drift.stream.data.local.db.entity.AddonEntity
import com.drift.stream.data.local.db.entity.DownloadEntity
import com.drift.stream.data.local.db.entity.LibraryItemEntity
import com.drift.stream.data.local.db.entity.ProfileAddonPrefEntity
import com.drift.stream.data.local.db.entity.ProfileEntity
import com.drift.stream.data.local.db.entity.SearchHistoryEntity
import com.drift.stream.data.local.db.entity.WatchProgressEntity
import com.drift.stream.data.profile.ActiveProfileHolder
import com.drift.stream.data.profile.ProfileRepositoryImpl
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.repository.DeleteResult
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileDaoTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun PD1_ensureOwnerProfile_createsId1() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("pd1").resolve(DB_FILE_NAME), dispatcher)
            try {
                val activeHolder = ActiveProfileHolder(db.profileDao(), dispatcher)
                val repo = ProfileRepositoryImpl(db, RoomTransactionRunner(db), dispatcher, activeHolder)

                val owner = repo.ensureOwnerProfile()

                assertEquals(1L, owner.id)
                assertEquals("Me", owner.name)
                assertEquals(0, owner.avatarColor)
                assertNull(owner.avatarEmoji)
                assertTrue(owner.isOwner)
                assertTrue(owner.needsSetup)
                assertEquals(0, owner.sortOrder)
                assertEquals(1, db.profileDao().count())
            } finally {
                db.close()
            }
        }

    @Test
    fun PD2_ensureOwnerProfile_isIdempotent() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("pd2").resolve(DB_FILE_NAME), dispatcher)
            try {
                val activeHolder = ActiveProfileHolder(db.profileDao(), dispatcher)
                val repo = ProfileRepositoryImpl(db, RoomTransactionRunner(db), dispatcher, activeHolder)

                val first = repo.ensureOwnerProfile()
                val second = repo.ensureOwnerProfile()

                assertEquals(first, second)
                assertEquals(1, db.profileDao().count())
            } finally {
                db.close()
            }
        }

    @Test
    fun PD3_deleteProfile_removesItsRowsInAllFiveScopedTables() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("pd3").resolve(DB_FILE_NAME), dispatcher)
            try {
                val activeHolder = ActiveProfileHolder(db.profileDao(), dispatcher)
                val repo = ProfileRepositoryImpl(db, RoomTransactionRunner(db), dispatcher, activeHolder)
                repo.ensureOwnerProfile()
                activeHolder.resolve()

                val guestId =
                    db.profileDao().insert(
                        ProfileEntity(
                            name = "Guest",
                            avatarColor = 2,
                            avatarEmoji = null,
                            isOwner = false,
                            needsSetup = false,
                            pinHash = null,
                            pinSalt = null,
                            pinIterations = null,
                            createdAt = 100L,
                            lastUsedAt = 100L,
                            sortOrder = 1,
                        ),
                    )
                seedScopedRows(db, profileId = 1L)
                seedScopedRows(db, profileId = guestId)
                db.profileAddonPrefsDao().upsert(
                    ProfileAddonPrefEntity(
                        profileId = guestId,
                        ownerProfileId = 1L,
                        transportUrl = "https://addon.example/manifest.json",
                        enabled = true,
                    ),
                )

                assertEquals(DeleteResult.RefusedOwner, repo.delete(1L))
                assertEquals(DeleteResult.Deleted, repo.delete(guestId))

                assertNull(db.profileDao().getById(guestId))
                assertTrue(db.addonDao().getAllForProfile(guestId).isEmpty())
                assertTrue(db.progressDao().getAllForProfile(guestId).isEmpty())
                assertTrue(db.libraryDao().getAllForProfile(guestId).isEmpty())
                assertTrue(db.searchHistoryDao().getAll(guestId).isEmpty())
                assertTrue(db.downloadDao().getAllForProfile(guestId).isEmpty())

                assertEquals(1, db.addonDao().getAllForProfile(1L).size)
                assertEquals(1, db.progressDao().getAllForProfile(1L).size)
                assertEquals(1, db.libraryDao().getAllForProfile(1L).size)
                assertEquals(1, db.searchHistoryDao().getAll(1L).size)
                assertEquals(1, db.downloadDao().getAllForProfile(1L).size)
            } finally {
                db.close()
            }
        }

    private suspend fun seedScopedRows(
        db: DriftDatabase,
        profileId: Long,
    ) {
        db.addonDao().upsert(
            AddonEntity(
                transportUrl = "https://addon.example/manifest.json",
                id = "org.example",
                name = "Example",
                version = "1.0.0",
                manifestJson = "{}",
                enabled = true,
                position = 0,
                source = AddonSource.LOCAL,
                installedAt = 100L,
                profileId = profileId,
            ),
        )
        db.progressDao().upsert(
            WatchProgressEntity(
                key = "tt1|tt1",
                metaId = "tt1",
                videoId = "tt1",
                type = "movie",
                season = null,
                episode = null,
                positionMs = 10_000L,
                durationMs = 100_000L,
                watched = false,
                updatedAt = 200L,
                profileId = profileId,
            ),
        )
        db.libraryDao().upsert(
            LibraryItemEntity(
                metaId = "tt1",
                type = "movie",
                name = "Movie $profileId",
                poster = null,
                background = null,
                inWatchlist = true,
                addedAt = 100L,
                profileId = profileId,
            ),
        )
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(
                query = "dune",
                lastUsedAt = 150L,
                profileId = profileId,
            ),
        )
        db.downloadDao().upsert(sampleDownload(profileId))
    }

    private fun sampleDownload(profileId: Long): DownloadEntity =
        DownloadEntity(
            id = "dl-$profileId",
            kind = "HTTP",
            url = "https://cdn.example/video.mp4",
            headersJson = null,
            infoHash = null,
            trackersJson = null,
            fileIdx = null,
            metaId = "tt1",
            type = "movie",
            title = "Movie $profileId",
            metaName = null,
            posterUrl = null,
            videoId = "tt1",
            season = null,
            episode = null,
            fileNameHint = null,
            fileName = "movie.mp4",
            totalBytes = 1000L,
            downloadedBytes = 0L,
            state = "QUEUED",
            pauseReason = null,
            failure = null,
            filePath = null,
            supportsResume = true,
            etag = null,
            lastModified = null,
            allowMetered = false,
            createdAt = 100L,
            updatedAt = 100L,
            completedAt = null,
            profileId = profileId,
        )
}
