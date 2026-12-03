package com.drift.stream.presentation.settings

import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.domain.settings.ThemeMode

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
)

sealed interface SettingsEvent {
    data class SelectLayout(
        val layout: NavLayout,
    ) : SettingsEvent

    data class SelectMode(
        val mode: ThemeMode,
    ) : SettingsEvent

    data class SelectAccent(
        val argb: Long?,
    ) : SettingsEvent
}
