package com.drift.stream.presentation.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.AppSettingsRepository
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.domain.settings.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ThemeUiState {
    data object Loading : ThemeUiState

    data class Ready(
        val settings: AppSettings,
    ) : ThemeUiState
}

sealed interface ThemeEvent {
    data class SetMode(
        val mode: ThemeMode,
    ) : ThemeEvent

    data class SetAccent(
        val argb: Long?,
    ) : ThemeEvent

    data class SetLayout(
        val layout: NavLayout,
    ) : ThemeEvent
}

/**
 * Ported from Android `presentation/theme/ThemeViewModel.kt`. Accent preview state is omitted
 * in PC01 because swatch selections persist immediately without a custom color preview sheet.
 */
class ThemeViewModel(
    private val repository: AppSettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<ThemeUiState> =
        repository.settings
            .map<AppSettings, ThemeUiState> { ThemeUiState.Ready(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = ThemeUiState.Loading,
            )

    val effects: Flow<Nothing> = emptyFlow()

    fun onEvent(event: ThemeEvent) {
        viewModelScope.launch {
            when (event) {
                is ThemeEvent.SetMode -> repository.setThemeMode(event.mode)
                is ThemeEvent.SetAccent -> repository.setAccentColor(event.argb)
                is ThemeEvent.SetLayout -> repository.setNavLayout(event.layout)
            }
        }
    }
}
