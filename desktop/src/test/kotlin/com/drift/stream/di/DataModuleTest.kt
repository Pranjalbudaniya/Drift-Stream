package com.drift.stream.di

import coil3.ImageLoader
import com.drift.stream.data.bootstrap.DataBootstrap
import com.drift.stream.data.local.db.DB_FILE_NAME
import com.drift.stream.data.local.db.DB_SUBDIR
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.TransactionRunner
import com.drift.stream.data.local.db.dao.AddonDao
import com.drift.stream.data.local.db.dao.DownloadDao
import com.drift.stream.data.local.db.dao.LibraryDao
import com.drift.stream.data.local.db.dao.MetaCacheDao
import com.drift.stream.data.local.db.dao.ProfileAddonPrefsDao
import com.drift.stream.data.local.db.dao.ProfileDao
import com.drift.stream.data.local.db.dao.ProgressDao
import com.drift.stream.data.local.db.dao.SearchHistoryDao
import com.drift.stream.data.profile.ActiveProfileHolder
import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.data.remote.addon.HomeRowLoader
import com.drift.stream.domain.model.PlaybackCapabilities
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.AppStateRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.repository.DownloadRepository
import com.drift.stream.domain.repository.HistoryRepository
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.MetaCacheRepository
import com.drift.stream.domain.repository.MetaRepository
import com.drift.stream.domain.repository.PlayerPrefsRepository
import com.drift.stream.domain.repository.ProfileRepository
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.repository.SearchHistoryRepository
import com.drift.stream.domain.repository.SourceMemoryRepository
import com.drift.stream.domain.repository.StreamRepository
import com.drift.stream.domain.repository.WatchlistRepository
import com.drift.stream.domain.usecase.BuildHomeRows
import com.drift.stream.domain.usecase.EnsureDefaultAddons
import com.drift.stream.domain.usecase.RefreshAllAddons
import com.drift.stream.domain.usecase.SameSourceFinder
import com.drift.stream.platform.ClipboardWriter
import com.drift.stream.platform.DATA_DIR_OVERRIDE_PROPERTY
import com.drift.stream.platform.UrlOpener
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import retrofit2.Retrofit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DataModuleTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private var previousDataDir: String? = null

    @After
    fun tearDown() {
        stopKoin()
        val prev = previousDataDir
        if (prev == null) {
            System.clearProperty(DATA_DIR_OVERRIDE_PROPERTY)
        } else {
            System.setProperty(DATA_DIR_OVERRIDE_PROPERTY, prev)
        }
    }

    @Test
    fun DM1_everyDataDefinition_resolvesOnATemporaryFolder() =
        runTest {
            previousDataDir = System.getProperty(DATA_DIR_OVERRIDE_PROPERTY)
            val dataDir = tempFolder.newFolder("koin-data")
            System.setProperty(DATA_DIR_OVERRIDE_PROPERTY, dataDir.absolutePath)

            val koin =
                startKoin {
                    modules(dispatchersModule, appModule, settingsModule, dataModule, networkModule, imageModule)
                }.koin

            resolveAllDataDefinitions(koin)
            resolveAllNetworkDefinitions(koin)

            val bootstrap = koin.get<DataBootstrap>()
            bootstrap.ensureInitialized()
            assertEquals(1L, koin.get<ActiveProfileProvider>().activeProfileId.value)
            assertEquals("Me", koin.get<ProfileRepository>().get(1L)?.name)

            stopKoin()
            assertTrue(dataDir.resolve(DB_SUBDIR).resolve(DB_FILE_NAME).exists())
        }

    private fun resolveAllDataDefinitions(koin: Koin) {
        assertNotNull(koin.get<DriftDatabase>())
        assertNotNull(koin.get<TransactionRunner>())
        assertNotNull(koin.get<AddonDao>())
        assertNotNull(koin.get<LibraryDao>())
        assertNotNull(koin.get<ProgressDao>())
        assertNotNull(koin.get<MetaCacheDao>())
        assertNotNull(koin.get<SearchHistoryDao>())
        assertNotNull(koin.get<DownloadDao>())
        assertNotNull(koin.get<ProfileDao>())
        assertNotNull(koin.get<ProfileAddonPrefsDao>())
        assertSame(koin.get<ActiveProfileHolder>(), koin.get<ActiveProfileProvider>())
        assertNotNull(koin.get<ProfileRepository>())
        assertNotNull(koin.get<AddonRepository>())
        assertNotNull(koin.get<LibraryRepository>())
        assertNotNull(koin.get<WatchlistRepository>())
        assertNotNull(koin.get<ProgressRepository>())
        assertNotNull(koin.get<HistoryRepository>())
        assertNotNull(koin.get<SearchHistoryRepository>())
        assertNotNull(koin.get<DownloadRepository>())
        assertNotNull(koin.get<MetaCacheRepository>())
        assertNotNull(koin.get<MetaRepository>())
        assertNotNull(koin.get<AppStateRepository>())
        assertNotNull(koin.get<ContentPrefsRepository>())
        assertNotNull(koin.get<StreamRepository>())
        assertNotNull(koin.get<SourceMemoryRepository>())
        assertNotNull(koin.get<PlayerPrefsRepository>())
        assertNotNull(koin.get<PlaybackCapabilities>())
        assertNotNull(koin.get<SameSourceFinder>())
        assertNotNull(koin.get<EnsureDefaultAddons>())
        assertNotNull(koin.get<RefreshAllAddons>())
        assertNotNull(koin.get<BuildHomeRows>())
        assertNotNull(koin.get<UrlOpener>())
        assertNotNull(koin.get<ClipboardWriter>())
    }

    private fun resolveAllNetworkDefinitions(koin: Koin) {
        assertNotNull(koin.get<Json>())
        assertNotNull(koin.get<OkHttpClient>())
        assertNotNull(koin.get<Retrofit>())
        assertNotNull(koin.get<AddonApi>())
        assertNotNull(koin.get<AddonRemoteDataSource>())
        assertNotNull(koin.get<HomeRowLoader>())
        val loader = koin.get<ImageLoader>()
        assertNotNull(loader)
        assertNotNull(loader.memoryCache)
        assertEquals(IMAGE_DISK_CACHE_MAX_BYTES, loader.diskCache?.maxSize)
    }
}
