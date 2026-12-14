package com.drift.stream.data.repository

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.domain.repository.ActiveProfileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SearchHistoryRepositoryTest {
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

    private fun createRepository(
        db: DriftDatabase,
        dispatcher: CoroutineDispatcher,
    ): SearchHistoryRepositoryImpl {
        var currentTime = 1000L
        return SearchHistoryRepositoryImpl(
            dao = db.searchHistoryDao(),
            activeProfile = activeProfile,
            ioDispatcher = dispatcher,
            clock = {
                currentTime += 10L
                currentTime
            },
        )
    }

    @Test
    fun SH1_save_trimsAndStores() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repository = createRepository(db, dispatcher)
                repository.save("  dune ")
                assertEquals(listOf("dune"), repository.observeHistory().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun SH2_save_sameQueryOtherCase_movesToTopOnce() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repository = createRepository(db, dispatcher)
                repository.save("Dune")
                repository.save("alien")
                repository.save("dune")
                assertEquals(listOf("dune", "alien"), repository.observeHistory().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun SH3_save_capsAtTwenty_dropsTheOldest() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repository = createRepository(db, dispatcher)
                for (i in 1..21) {
                    repository.save("query $i")
                }
                val history = repository.observeHistory().first()
                assertEquals(20, history.size)
                assertEquals("query 21", history.first())
                assertFalse(history.contains("query 1"))
            } finally {
                db.close()
            }
        }

    @Test
    fun SH4_save_unsearchableQuery_isIgnored() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repository = createRepository(db, dispatcher)
                repository.save("")
                repository.save("   ")
                repository.save("a")
                assertEquals(emptyList<String>(), repository.observeHistory().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun SH5_observe_isNewestFirst() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repository = createRepository(db, dispatcher)
                repository.save("aa")
                repository.save("bb")
                repository.save("cc")
                assertEquals(listOf("cc", "bb", "aa"), repository.observeHistory().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun SH6_remove_deletesOnlyThatQuery() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repository = createRepository(db, dispatcher)
                repository.save("aa")
                repository.save("bb")
                repository.remove("AA")
                assertEquals(listOf("bb"), repository.observeHistory().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun SH7_clear_deletesAll() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repository = createRepository(db, dispatcher)
                repository.save("aa")
                repository.save("bb")
                repository.clear()
                assertEquals(emptyList<String>(), repository.observeHistory().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun SH8_save_collapsesInnerWhitespace() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repository = createRepository(db, dispatcher)
                repository.save("dune   part  two")
                assertEquals(listOf("dune part two"), repository.observeHistory().first())
            } finally {
                db.close()
            }
        }
}
