package com.drift.stream.presentation.settings

import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.AppSettingsRepository
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.domain.settings.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @Test
    fun SVM1_initialState_isDefaults() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            try {
                val repo = FakeAppSettingsRepository()
                val viewModel = SettingsViewModel(repo)
                assertEquals(AppSettings(), viewModel.uiState.value.settings)
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test
    fun SVM2_selectLayout_updatesStateAndPersists() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            try {
                val repo = FakeAppSettingsRepository()
                val viewModel = SettingsViewModel(repo)

                viewModel.onEvent(SettingsEvent.SelectLayout(NavLayout.ICON_RAIL))

                assertEquals(NavLayout.ICON_RAIL, viewModel.uiState.value.settings.navLayout)
                assertEquals(NavLayout.ICON_RAIL, repo.current().navLayout)
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test
    fun SVM3_selectMode_updatesStateAndPersists() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            try {
                val repo = FakeAppSettingsRepository()
                val viewModel = SettingsViewModel(repo)

                viewModel.onEvent(SettingsEvent.SelectMode(ThemeMode.DARK))

                assertEquals(ThemeMode.DARK, viewModel.uiState.value.settings.themeMode)
                assertEquals(ThemeMode.DARK, repo.current().themeMode)
            } finally {
                Dispatchers.resetMain()
            }
        }

    @Test
    fun SVM4_selectAccent_updatesStateAndPersists() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            try {
                val repo = FakeAppSettingsRepository()
                val viewModel = SettingsViewModel(repo)
                val selectedAccent = 0xFF2E8B57L

                viewModel.onEvent(SettingsEvent.SelectAccent(selectedAccent))

                assertEquals(selectedAccent, viewModel.uiState.value.settings.accentColor)
                assertEquals(selectedAccent, repo.current().accentColor)

                viewModel.onEvent(SettingsEvent.SelectAccent(null))

                assertEquals(null, viewModel.uiState.value.settings.accentColor)
                assertEquals(null, repo.current().accentColor)
            } finally {
                Dispatchers.resetMain()
            }
        }

    private class FakeAppSettingsRepository(
        initial: AppSettings = AppSettings(),
    ) : AppSettingsRepository {
        private val state = MutableStateFlow(initial)
        override val settings: Flow<AppSettings> = state.asStateFlow()

        fun current(): AppSettings = state.value

        override suspend fun setThemeMode(mode: ThemeMode) {
            state.update { it.copy(themeMode = mode) }
        }

        override suspend fun setAccentColor(argb: Long?) {
            state.update { it.copy(accentColor = argb) }
        }

        override suspend fun setNavLayout(layout: NavLayout) {
            state.update { it.copy(navLayout = layout) }
        }
    }
}
