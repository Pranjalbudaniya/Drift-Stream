package com.drift.stream.data.repository

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.RoomTransactionRunner
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.toLibrarySnapshot
import com.drift.stream.domain.repository.ActiveProfileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRepositoryImplTest {
    private val activeProfile =
        object : ActiveProfileProvider {
            override val activeProfileId = MutableStateFlow<Long?>(1L)
        }
    private var currentTime = 1_000_000L

    private fun openInMemoryDb(dispatcher: CoroutineDispatcher): DriftDatabase =
        Room
            .inMemoryDatabaseBuilder<DriftDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(dispatcher)
            .build()

    private fun createRepo(
        db: DriftDatabase,
        dispatcher: CoroutineDispatcher,
    ): LibraryRepositoryImpl =
        LibraryRepositoryImpl(
            dao = db.libraryDao(),
            transactionRunner = RoomTransactionRunner(db),
            activeProfile = activeProfile,
            ioDispatcher = dispatcher,
            clock = { currentTime },
        )

    private fun createPreview(
        id: String = "tt123",
        name: String = "Test Movie",
        poster: String? = "https://example.com/poster.jpg",
    ): MetaPreview =
        MetaPreview(
            id = id,
            type = "movie",
            name = name,
            poster = poster,
            posterShape = PosterShape.POSTER,
            background = "https://example.com/bg.jpg",
            logo = null,
            description = "Desc",
            releaseInfo = "2024",
            imdbRating = "8.5",
            genres = listOf("Drama"),
        )

    @Test
    fun adding_setsPlanToWatchAndCreatesSnapshot() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createRepo(db, dispatcher)
                val preview = createPreview("tt1")
                currentTime = 123456L

                repo.setStatus(preview.toLibrarySnapshot(), ListStatus.PLAN_TO_WATCH)

                val row = db.libraryDao().get(1L, "tt1")
                assertNotNull(row)
                assertTrue(row!!.inWatchlist)
                assertEquals("PLAN_TO_WATCH", row.listStatus)
                assertEquals(123456L, row.addedAt)
                assertEquals("Test Movie", row.name)
                assertEquals("https://example.com/poster.jpg", row.poster)
                assertEquals(mapOf("tt1" to ListStatus.PLAN_TO_WATCH), repo.observeListStatuses().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun changingStatus_keepsRowAndUpdatesListStatus() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createRepo(db, dispatcher)
                val snapshot = createPreview("tt1").toLibrarySnapshot()
                repo.setStatus(snapshot, ListStatus.PLAN_TO_WATCH)

                repo.setStatus(snapshot, ListStatus.WATCHING)

                val row = db.libraryDao().get(1L, "tt1")
                assertNotNull(row)
                assertTrue(row!!.inWatchlist)
                assertEquals("WATCHING", row.listStatus)
                assertEquals(mapOf("tt1" to ListStatus.WATCHING), repo.observeListStatuses().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun removing_setsInWatchlistFalseAndKeepsRow() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createRepo(db, dispatcher)
                val snapshot = createPreview("tt1").toLibrarySnapshot()
                repo.setStatus(snapshot, ListStatus.PLAN_TO_WATCH)

                repo.setStatus(snapshot, null)

                val row = db.libraryDao().get(1L, "tt1")
                assertNotNull(row)
                assertFalse(row!!.inWatchlist)
                assertTrue(repo.observeListStatuses().first().isEmpty())
            } finally {
                db.close()
            }
        }

    @Test
    fun reAdding_refreshesSnapshotFields() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createRepo(db, dispatcher)
                val initial = createPreview("tt1", name = "Old Name", poster = "https://old.jpg").toLibrarySnapshot()
                repo.setStatus(initial, ListStatus.PLAN_TO_WATCH)
                repo.setStatus(initial, null)
                assertFalse(db.libraryDao().get(1L, "tt1")!!.inWatchlist)

                val updated = createPreview("tt1", name = "New Name", poster = "https://new.jpg").toLibrarySnapshot()
                repo.setStatus(updated, ListStatus.COMPLETED)

                val row = db.libraryDao().get(1L, "tt1")
                assertNotNull(row)
                assertTrue(row!!.inWatchlist)
                assertEquals("COMPLETED", row.listStatus)
                assertEquals("New Name", row.name)
                assertEquals("https://new.jpg", row.poster)
            } finally {
                db.close()
            }
        }

    @Test
    fun observeListStatuses_onlyIncludesListedTitles() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createRepo(db, dispatcher)
                val item1 = createPreview("t1").toLibrarySnapshot()
                val item2 = createPreview("t2").toLibrarySnapshot()
                repo.setStatus(item1, ListStatus.WATCHING)
                repo.setStatus(item2, ListStatus.DROPPED)

                repo.setStatus(item1, null)

                val statuses = repo.observeListStatuses().first()
                assertEquals(1, statuses.size)
                assertEquals(ListStatus.DROPPED, statuses["t2"])
                assertFalse(statuses.containsKey("t1"))
            } finally {
                db.close()
            }
        }

    @Test
    fun twoQuickCalls_endConsistent() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createRepo(db, dispatcher)
                val snapshot = createPreview("tt1").toLibrarySnapshot()
                repo.setStatus(snapshot, ListStatus.PLAN_TO_WATCH)
                repo.setStatus(snapshot, null)

                val statuses = repo.observeListStatuses().first()
                assertTrue(statuses.isEmpty())
                assertFalse(db.libraryDao().get(1L, "tt1")!!.inWatchlist)
            } finally {
                db.close()
            }
        }
}
