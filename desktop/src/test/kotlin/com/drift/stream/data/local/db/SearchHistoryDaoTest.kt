package com.drift.stream.data.local.db

import com.drift.stream.data.local.db.entity.SearchHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals

class SearchHistoryDaoTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun SH1_sameQueryTwice_keepsOneRowWithNewTime() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("sh1").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.searchHistoryDao()
                dao.upsert(SearchHistoryEntity(query = "dune", lastUsedAt = 100L, profileId = 1L))
                dao.upsert(SearchHistoryEntity(query = "dune", lastUsedAt = 500L, profileId = 1L))

                val rows = dao.getAll(1L)
                assertEquals(1, rows.size)
                assertEquals(500L, rows.first().lastUsedAt)
            } finally {
                db.close()
            }
        }

    @Test
    fun SH2_observe_newestFirst() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("sh2").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.searchHistoryDao()
                dao.upsertAll(
                    listOf(
                        SearchHistoryEntity(query = "oldest", lastUsedAt = 100L, profileId = 1L),
                        SearchHistoryEntity(query = "newest", lastUsedAt = 300L, profileId = 1L),
                        SearchHistoryEntity(query = "middle", lastUsedAt = 200L, profileId = 1L),
                    ),
                )

                val queries = dao.observeAll(1L).first().map { it.query }
                assertEquals(listOf("newest", "middle", "oldest"), queries)
            } finally {
                db.close()
            }
        }

    @Test
    fun SH3_scopedByProfile() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("sh3").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.searchHistoryDao()
                dao.upsert(SearchHistoryEntity(query = "blade runner", lastUsedAt = 100L, profileId = 1L))
                dao.upsert(SearchHistoryEntity(query = "blade runner", lastUsedAt = 200L, profileId = 2L))
                dao.upsert(SearchHistoryEntity(query = "alien", lastUsedAt = 300L, profileId = 2L))

                dao.deleteAllForProfile(1L)

                assertEquals(emptyList(), dao.getAll(1L))
                assertEquals(listOf("alien", "blade runner"), dao.getAll(2L).map { it.query })
            } finally {
                db.close()
            }
        }
}
