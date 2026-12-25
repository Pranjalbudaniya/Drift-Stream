package com.drift.stream.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.drift.stream.data.settings.DataStoreAppSettingsRepository
import com.drift.stream.data.settings.SETTINGS_FILE_NAME
import com.drift.stream.data.settings.SETTINGS_SUBDIR
import com.drift.stream.data.settings.createAppSettingsDataStore
import com.drift.stream.domain.settings.AppSettingsRepository
import com.drift.stream.platform.ensureDataDir
import com.drift.stream.presentation.addons.AddonManagerViewModel
import com.drift.stream.presentation.detail.DetailDependencies
import com.drift.stream.presentation.detail.DetailViewModel
import com.drift.stream.presentation.discover.DiscoverViewModel
import com.drift.stream.presentation.home.HomeRepositories
import com.drift.stream.presentation.home.HomeViewModel
import com.drift.stream.presentation.search.SearchRepositories
import com.drift.stream.presentation.search.SearchViewModel
import com.drift.stream.presentation.settings.SettingsViewModel
import com.drift.stream.presentation.streams.StreamsViewModel
import com.drift.stream.presentation.theme.ThemeViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

private val SettingsScope = named("settingsScope")

val settingsModule =
    module {
        single<CoroutineScope>(SettingsScope) {
            CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(IoDispatcher))
        } onClose { scope ->
            scope?.cancel()
        }
        single<DataStore<Preferences>> {
            val settingsFile =
                ensureDataDir()
                    .resolve(SETTINGS_SUBDIR)
                    .resolve(SETTINGS_FILE_NAME)
                    .toFile()
            createAppSettingsDataStore(
                file = settingsFile,
                scope = get(SettingsScope),
            )
        }
        single<AppSettingsRepository> { DataStoreAppSettingsRepository(get()) }
        viewModel { ThemeViewModel(get()) }
        viewModel { SettingsViewModel(get()) }
        viewModel { AddonManagerViewModel(get(), get(), get(), get()) }
        viewModel {
            HomeViewModel(
                repositories =
                    HomeRepositories(
                        addonRepository = get(),
                        libraryRepository = get(),
                        progressRepository = get(),
                        contentPrefsRepository = get(),
                        activeProfileProvider = get(),
                    ),
                ensureDefaultAddons = get(),
                homeRowLoader = get(),
                dispatcher = get<CoroutineDispatcher>(DefaultDispatcher),
            )
        }
        viewModel {
            DiscoverViewModel(
                addonRepository = get(),
                contentPrefsRepository = get(),
                libraryRepository = get(),
                progressRepository = get(),
                loader = get(),
                dispatcher = get<CoroutineDispatcher>(DefaultDispatcher),
            )
        }
        viewModel {
            SearchViewModel(
                repositories =
                    SearchRepositories(
                        addonRepository = get(),
                        contentPrefsRepository = get(),
                        libraryRepository = get(),
                        progressRepository = get(),
                        searchHistoryRepository = get(),
                    ),
                loader = get(),
                dispatcher = get<CoroutineDispatcher>(IoDispatcher),
            )
        }
        viewModel { (type: String, id: String) ->
            DetailViewModel(
                type = type,
                id = id,
                dependencies =
                    DetailDependencies(
                        metaRepository = get(),
                        libraryRepository = get(),
                        progressRepository = get(),
                    ),
            )
        }
        viewModel {
            StreamsViewModel(
                streamRepository = get(),
                addonRepository = get(),
                playerPrefsRepository = get(),
                playbackCapabilities = get(),
                sourceMemoryRepository = get(),
                defaultDispatcher = get<CoroutineDispatcher>(DefaultDispatcher),
            )
        }
    }
