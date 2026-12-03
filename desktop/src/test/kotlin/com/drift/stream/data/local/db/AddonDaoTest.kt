package com.drift.stream.data.local.db

import com.drift.stream.data.local.db.entity.AddonEntity
import com.drift.stream.domain.model.AddonSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AddonDaoTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun AD1_upsertAndObserve_ordered() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("ad1").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.addonDao()
                dao.upsert(addon(url = "https://b.test/manifest.json", position = 2))
                dao.upsert(addon(url = "https://a.test/manifest.json", position = 0))
                dao.upsert(addon(url = "https://c.test/manifest.json", position = 1))

                val urls = dao.observeAll(1L).first().map { it.transportUrl }
                assertEquals(
                    listOf(
                        "https://a.test/manifest.json",
                        "https://c.test/manifest.json",
                        "https://b.test/manifest.json",
                    ),
                    urls,
                )
            } finally {
                db.close()
            }
        }

    @Test
    fun AD2_sameTransportUrlInTwoProfiles_isIndependent() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("ad2").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.addonDao()
                val sharedUrl = "https://same.test/manifest.json"
                dao.upsert(addon(url = sharedUrl, enabled = true, position = 0, profileId = 1L))
                dao.upsert(addon(url = sharedUrl, enabled = false, position = 1, profileId = 2L))

                assertTrue(dao.get(1L, sharedUrl)?.enabled == true)
                assertFalse(dao.get(2L, sharedUrl)?.enabled == true)

                dao.deleteAllForProfile(1L)
                assertEquals(1, dao.getAllForProfile(2L).size)
            } finally {
                db.close()
            }
        }

    @Test
    fun AD3_enableDisableAndReorder() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("ad3").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.addonDao()
                val first = addon(url = "https://one.test/manifest.json", position = 0, enabled = true)
                val second = addon(url = "https://two.test/manifest.json", position = 1, enabled = true)
                dao.upsert(first)
                dao.upsert(second)

                dao.setEnabled(1L, first.transportUrl, false)
                assertFalse(dao.get(1L, first.transportUrl)!!.enabled)

                dao.updateAll(
                    listOf(
                        first.copy(position = 1, enabled = false),
                        second.copy(position = 0),
                    ),
                )
                assertEquals(
                    listOf(second.transportUrl, first.transportUrl),
                    dao.getAllForProfile(1L).map { it.transportUrl },
                )
            } finally {
                db.close()
            }
        }

    private fun addon(
        url: String,
        position: Int,
        enabled: Boolean = true,
        profileId: Long = 1L,
    ): AddonEntity =
        AddonEntity(
            transportUrl = url,
            id = "id-$position",
            name = "Addon $position",
            version = "1.0.0",
            manifestJson = "{}",
            enabled = enabled,
            position = position,
            source = AddonSource.LOCAL,
            installedAt = 100L,
            profileId = profileId,
        )
}
