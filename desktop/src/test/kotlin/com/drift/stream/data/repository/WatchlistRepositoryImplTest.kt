package com.drift.stream.data.repository

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.entity.LibraryItemEntity
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.repository.ActiveProfileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchlistRepositoryImplTest {
    private val activeProfile =
        object : ActiveProfileProvider {
            override val activeProfileId = MutableStateFlow<Long?>(1L)
        }

    private fun openInMemoryDb(dispatcher: CoroutineDispatcher): DriftDatabase =
        Room
            .inMemoryDatabaseBuilder<DriftDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(dispatcher)
            .build()

    @Test
    fun WR1_observeWatchlist_mapsRowsToEntries() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val dao = db.libraryDao()
                val repository = WatchlistRepositoryImpl(dao, activeProfile, dispatcher)
                dao.upsertAll(
                    listOf(
                        LibraryItemEntity(
                            metaId = "m1",
                            type = "movie",
                            name = "Movie 1",
                            poster = "https://example.com/p1.jpg",
                            background = "https://example.com/b1.jpg",
                            inWatchlist = true,
                            addedAt = 1000L,
                            listStatus = "WATCHING",
                        ),
                        LibraryItemEntity(
                            metaId = "m2",
                            type = "series",
                            name = "Series 1",
                            poster = "https://example.com/p2.jpg",
                            background = null,
                            inWatchlist = true,
                            addedAt = 2000L,
                            listStatus = "COMPLETED",
                        ),
                    ),
                )

                val result = repository.observeWatchlist().first()
                assertEquals(2, result.size)
                val first = result.first { it.metaId == "m1" }
                val second = result.first { it.metaId == "m2" }
                assertEquals("movie", first.type)
                assertEquals("Movie 1", first.name)
                assertEquals("https://example.com/p1.jpg", first.poster)
                assertEquals("https://example.com/b1.jpg", first.background)
                assertEquals(ListStatus.WATCHING, first.status)
                assertEquals(1000L, first.addedAt)

                assertEquals("series", second.type)
                assertEquals("Series 1", second.name)
                assertEquals("https://example.com/p2.jpg", second.poster)
                assertNull(second.background)
                assertEquals(ListStatus.COMPLETED, second.status)
                assertEquals(2000L, second.addedAt)
            } finally {
                db.close()
            }
        }

    @Test
    fun WR2_unknownStatusName_becomesPlanToWatch() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val dao = db.libraryDao()
                val repository = WatchlistRepositoryImpl(dao, activeProfile, dispatcher)
                dao.upsert(
                    LibraryItemEntity(
                        metaId = "m1",
                        type = "movie",
                        name = "Movie 1",
                        poster = null,
                        background = null,
                        inWatchlist = true,
                        addedAt = 1000L,
                        listStatus = "NOPE",
                    ),
                )

                val result = repository.observeWatchlist().first()
                assertEquals(ListStatus.PLAN_TO_WATCH, result.first().status)
            } finally {
                db.close()
            }
        }

    @Test
    fun WR3_nullPoster_isKept() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val dao = db.libraryDao()
                val repository = WatchlistRepositoryImpl(dao, activeProfile, dispatcher)
                dao.upsert(
                    LibraryItemEntity(
                        metaId = "m1",
                        type = "movie",
                        name = "Movie 1",
                        poster = null,
                        background = null,
                        inWatchlist = true,
                        addedAt = 1000L,
                        listStatus = "PLAN_TO_WATCH",
                    ),
                )

                val result = repository.observeWatchlist().first()
                assertNull(result.first().poster)
            } finally {
                db.close()
            }
        }
}
