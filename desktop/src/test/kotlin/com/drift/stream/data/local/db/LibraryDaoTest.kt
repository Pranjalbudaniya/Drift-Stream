package com.drift.stream.data.local.db

import com.drift.stream.data.local.db.entity.LibraryItemEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryDaoTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun LD1_upsertAndObserve_scopedByProfile() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("ld1").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.libraryDao()
                dao.upsert(item(metaId = "tt1", name = "First", profileId = 1L))
                dao.upsert(item(metaId = "tt2", name = "Hidden", inWatchlist = false, profileId = 1L))
                dao.upsert(item(metaId = "tt3", name = "OtherProfile", profileId = 2L))

                val watchlist1 = dao.observeWatchlist(1L).first()
                assertEquals(listOf("tt1"), watchlist1.map { it.metaId })

                val statuses1 = dao.observeListStatuses(1L).first()
                assertEquals(1, statuses1.size)
                assertEquals("WATCHING", statuses1.first().listStatus)
            } finally {
                db.close()
            }
        }

    @Test
    fun LD2_sameMetaIdInTwoProfiles_isIndependent() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("ld2").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.libraryDao()
                dao.upsert(item(metaId = "tt1", name = "One", listStatus = "WATCHING", profileId = 1L))
                dao.upsert(item(metaId = "tt1", name = "Two", listStatus = "COMPLETED", profileId = 2L))

                val one = dao.get(1L, "tt1")
                val two = dao.get(2L, "tt1")

                assertEquals("WATCHING", one?.listStatus)
                assertEquals("COMPLETED", two?.listStatus)
            } finally {
                db.close()
            }
        }

    @Test
    fun LD3_deleteAllForProfile_leavesOtherProfile() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("ld3").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.libraryDao()
                dao.upsertAll(
                    listOf(
                        item(metaId = "tt1", name = "One", profileId = 1L),
                        item(metaId = "tt1", name = "Two", profileId = 2L),
                    ),
                )

                dao.deleteAllForProfile(1L)

                assertNull(dao.get(1L, "tt1"))
                assertTrue(dao.getAllForProfile(1L).isEmpty())
                assertEquals("Two", dao.get(2L, "tt1")?.name)
            } finally {
                db.close()
            }
        }

    private fun item(
        metaId: String,
        name: String,
        inWatchlist: Boolean = true,
        listStatus: String = "WATCHING",
        profileId: Long = 1L,
    ): LibraryItemEntity =
        LibraryItemEntity(
            metaId = metaId,
            type = "movie",
            name = name,
            poster = null,
            background = null,
            inWatchlist = inWatchlist,
            addedAt = 100L,
            listStatus = listStatus,
            profileId = profileId,
        )
}
