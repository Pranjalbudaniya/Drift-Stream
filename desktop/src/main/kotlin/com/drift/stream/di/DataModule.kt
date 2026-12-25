package com.drift.stream.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.drift.stream.data.bootstrap.DataBootstrap
import com.drift.stream.data.download.DownloadRepositoryImpl
import com.drift.stream.data.local.db.DB_FILE_NAME
import com.drift.stream.data.local.db.DB_SUBDIR
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.RoomTransactionRunner
import com.drift.stream.data.local.db.TransactionRunner
import com.drift.stream.data.local.db.createDriftDatabase
import com.drift.stream.data.local.prefs.APP_STATE_FILE_NAME
import com.drift.stream.data.local.prefs.AppStateRepositoryImpl
import com.drift.stream.data.local.prefs.CONTENT_PREFS_FILE_NAME
import com.drift.stream.data.local.prefs.ContentPrefsRepositoryImpl
import com.drift.stream.data.local.prefs.PLAYER_PREFS_FILE_NAME
import com.drift.stream.data.local.prefs.PlayerPrefsRepositoryImpl
import com.drift.stream.data.profile.ActiveProfileHolder
import com.drift.stream.data.profile.ProfileRepositoryImpl
import com.drift.stream.data.repository.AddonQueryDelegate
import com.drift.stream.data.repository.AddonRepositoryImpl
import com.drift.stream.data.repository.HistoryRepositoryImpl
import com.drift.stream.data.repository.LibraryRepositoryImpl
import com.drift.stream.data.repository.MetaCacheRepositoryImpl
import com.drift.stream.data.repository.MetaRepositoryImpl
import com.drift.stream.data.repository.ProgressRepositoryImpl
import com.drift.stream.data.repository.SOURCE_MEMORY_FILE_NAME
import com.drift.stream.data.repository.SearchHistoryRepositoryImpl
import com.drift.stream.data.repository.SourceMemoryRepositoryImpl
import com.drift.stream.data.repository.StreamRepositoryImpl
import com.drift.stream.data.repository.WatchlistRepositoryImpl
import com.drift.stream.data.settings.SETTINGS_SUBDIR
import com.drift.stream.data.settings.createAppSettingsDataStore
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
import com.drift.stream.platform.ensureDataDir
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

private val DataBootstrapScope = named("dataBootstrapScope")
private val AppStateScope = named("appStateScope")
private val AppStateDataStore = named("appStateDataStore")
private val ContentPrefsScope = named("contentPrefsScope")
private val ContentPrefsDataStore = named("contentPrefsDataStore")
private val SourceMemoryScope = named("sourceMemoryScope")
private val SourceMemoryDataStore = named("sourceMemoryDataStore")
private val PlayerPrefsScope = named("playerPrefsScope")
private val PlayerPrefsDataStore = named("playerPrefsDataStore")

val dataModule =
    module {
        single<CoroutineScope>(DataBootstrapScope) {
            CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(IoDispatcher))
        } onClose { scope ->
            scope?.cancel()
        }
        single<DriftDatabase> {
            val dbFile =
                ensureDataDir()
                    .resolve(DB_SUBDIR)
                    .resolve(DB_FILE_NAME)
                    .toFile()
            createDriftDatabase(
                dbFile = dbFile,
                ioDispatcher = get<CoroutineDispatcher>(IoDispatcher),
            )
        } onClose { db ->
            db?.close()
        }
        single<TransactionRunner> { RoomTransactionRunner(get()) }
        single { get<DriftDatabase>().addonDao() }
        single { get<DriftDatabase>().libraryDao() }
        single { get<DriftDatabase>().progressDao() }
        single { get<DriftDatabase>().metaCacheDao() }
        single { get<DriftDatabase>().searchHistoryDao() }
        single { get<DriftDatabase>().downloadDao() }
        single { get<DriftDatabase>().profileDao() }
        single { get<DriftDatabase>().profileAddonPrefsDao() }
        single { ActiveProfileHolder(get(), get<CoroutineDispatcher>(IoDispatcher)) }
        single<ActiveProfileProvider> { get<ActiveProfileHolder>() }
        single<ProfileRepository> {
            ProfileRepositoryImpl(
                database = get(),
                transactionRunner = get(),
                ioDispatcher = get<CoroutineDispatcher>(IoDispatcher),
                activeProfileProvider = get(),
            )
        }
        single {
            AddonQueryDelegate(
                database = get(),
                activeProfile = get(),
                remoteDataSource = get(),
                json = get(),
                contentPrefsRepository = get(),
                ioDispatcher = get<CoroutineDispatcher>(IoDispatcher),
            )
        }
        single<AddonRepository> {
            AddonRepositoryImpl(
                queryDelegate = get(),
                transactionRunner = get(),
            )
        }
        single<LibraryRepository> {
            LibraryRepositoryImpl(get(), get(), get(), get<CoroutineDispatcher>(IoDispatcher))
        }
        single<WatchlistRepository> {
            WatchlistRepositoryImpl(get(), get(), get<CoroutineDispatcher>(IoDispatcher))
        }
        single<ProgressRepository> {
            ProgressRepositoryImpl(get(), get(), get(), get(), get<CoroutineDispatcher>(IoDispatcher))
        }
        single<HistoryRepository> {
            HistoryRepositoryImpl(get(), get(), get<CoroutineDispatcher>(IoDispatcher))
        }
        single<SearchHistoryRepository> {
            SearchHistoryRepositoryImpl(get(), get(), get<CoroutineDispatcher>(IoDispatcher))
        }
        single<DownloadRepository> {
            DownloadRepositoryImpl(get(), get(), get<CoroutineDispatcher>(IoDispatcher))
        }
        single<MetaCacheRepository> {
            MetaCacheRepositoryImpl(get(), get<CoroutineDispatcher>(IoDispatcher))
        }
        single<MetaRepository> {
            MetaRepositoryImpl(
                remoteDataSource = get(),
                addonRepository = get(),
                metaCacheDao = get(),
                dispatcher = get<CoroutineDispatcher>(IoDispatcher),
            )
        }
        single<CoroutineScope>(AppStateScope) {
            CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(IoDispatcher))
        } onClose { scope ->
            scope?.cancel()
        }
        single<DataStore<Preferences>>(AppStateDataStore) {
            val appStateFile =
                ensureDataDir()
                    .resolve(SETTINGS_SUBDIR)
                    .resolve(APP_STATE_FILE_NAME)
                    .toFile()
            createAppSettingsDataStore(
                file = appStateFile,
                scope = get(AppStateScope),
            )
        }
        single<AppStateRepository> { AppStateRepositoryImpl(get(AppStateDataStore)) }
        single<CoroutineScope>(ContentPrefsScope) {
            CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(IoDispatcher))
        } onClose { scope ->
            scope?.cancel()
        }
        single<DataStore<Preferences>>(ContentPrefsDataStore) {
            val contentPrefsFile =
                ensureDataDir()
                    .resolve(SETTINGS_SUBDIR)
                    .resolve(CONTENT_PREFS_FILE_NAME)
                    .toFile()
            createAppSettingsDataStore(
                file = contentPrefsFile,
                scope = get(ContentPrefsScope),
            )
        }
        single<ContentPrefsRepository> { ContentPrefsRepositoryImpl(get(ContentPrefsDataStore)) }
        single<StreamRepository> {
            StreamRepositoryImpl(
                addonRepository = get(),
                remoteDataSource = get(),
                contentPrefsRepository = get(),
                ioDispatcher = get<CoroutineDispatcher>(IoDispatcher),
                defaultDispatcher = get<CoroutineDispatcher>(DefaultDispatcher),
            )
        }
        single<CoroutineScope>(SourceMemoryScope) {
            CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(IoDispatcher))
        } onClose { scope ->
            scope?.cancel()
        }
        single<DataStore<Preferences>>(SourceMemoryDataStore) {
            val sourceMemoryFile =
                ensureDataDir()
                    .resolve(SETTINGS_SUBDIR)
                    .resolve(SOURCE_MEMORY_FILE_NAME)
                    .toFile()
            createAppSettingsDataStore(
                file = sourceMemoryFile,
                scope = get(SourceMemoryScope),
            )
        }
        single<SourceMemoryRepository> { SourceMemoryRepositoryImpl(get(SourceMemoryDataStore)) }
        single<CoroutineScope>(PlayerPrefsScope) {
            CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(IoDispatcher))
        } onClose { scope ->
            scope?.cancel()
        }
        single<DataStore<Preferences>>(PlayerPrefsDataStore) {
            val playerPrefsFile =
                ensureDataDir()
                    .resolve(SETTINGS_SUBDIR)
                    .resolve(PLAYER_PREFS_FILE_NAME)
                    .toFile()
            createAppSettingsDataStore(
                file = playerPrefsFile,
                scope = get(PlayerPrefsScope),
            )
        }
        single<PlayerPrefsRepository> { PlayerPrefsRepositoryImpl(get(PlayerPrefsDataStore)) }
        single { SameSourceFinder(get(), get()) }
        single { PlaybackCapabilities(supportsTorrent = true) }
        single { EnsureDefaultAddons(get(), get(), get()) }
        single { RefreshAllAddons(get()) }
        single { BuildHomeRows() }
        single {
            DataBootstrap(
                profileRepository = get(),
                activeProfileHolder = get(),
                scope = get(DataBootstrapScope),
                ioDispatcher = get<CoroutineDispatcher>(IoDispatcher),
            )
        }
    }
