package com.drift.stream.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drift.stream.domain.settings.AppSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: AppSettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> =
        repository.settings
            .map(::SettingsUiState)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = SettingsUiState(),
            )

    val effects: Flow<Nothing> = emptyFlow()

    fun onEvent(event: SettingsEvent) {
        viewModelScope.launch {
            when (event) {
                is SettingsEvent.SelectLayout -> repository.setNavLayout(event.layout)
                is SettingsEvent.SelectMode -> repository.setThemeMode(event.mode)
                is SettingsEvent.SelectAccent -> repository.setAccentColor(event.argb)
            }
        }
    }
}
