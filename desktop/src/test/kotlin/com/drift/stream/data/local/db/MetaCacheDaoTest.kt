package com.drift.stream.data.local.db

import com.drift.stream.data.local.db.entity.MetaCacheEntity
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MetaCacheDaoTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun MC1_putGet_roundTrip() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("mc1").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.metaCacheDao()
                val entity = MetaCacheEntity(metaId = "movie:tt1", json = """{"name":"Test"}""", fetchedAt = 1000L)
                dao.upsert(entity)

                val loaded = dao.get("movie:tt1")
                assertEquals(entity, loaded)
                assertNull(dao.get("movie:missing"))
            } finally {
                db.close()
            }
        }

    @Test
    fun MC2_trimTo_removesOnlyOldest() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("mc2").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.metaCacheDao()
                dao.upsert(MetaCacheEntity("m1", "{}", fetchedAt = 100L))
                dao.upsert(MetaCacheEntity("m2", "{}", fetchedAt = 300L))
                dao.upsert(MetaCacheEntity("m3", "{}", fetchedAt = 200L))

                dao.trimTo(max = 2)

                assertNull(dao.get("m1"))
                assertNotNull(dao.get("m2"))
                assertNotNull(dao.get("m3"))
            } finally {
                db.close()
            }
        }
}
