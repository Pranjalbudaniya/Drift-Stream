package com.drift.stream

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drift.stream.platform.ClipboardWriter
import com.drift.stream.platform.UrlOpener
import com.drift.stream.presentation.addons.AddonManagerRoute
import com.drift.stream.presentation.addons.AddonManagerViewModel
import com.drift.stream.presentation.navigation.Navigator
import com.drift.stream.presentation.navigation.Shell
import com.drift.stream.presentation.settings.SettingsViewModel
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.ThemeUiState
import com.drift.stream.presentation.theme.ThemeViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun App(
    themeViewModel: ThemeViewModel = koinViewModel(),
    settingsViewModel: SettingsViewModel = koinViewModel(),
    addonManagerViewModel: AddonManagerViewModel = koinViewModel(),
    urlOpener: UrlOpener = koinInject(),
    clipboardWriter: ClipboardWriter = koinInject(),
) {
    val themeUiState by themeViewModel.uiState.collectAsStateWithLifecycle()
    val navigator = remember { Navigator() }

    when (val state = themeUiState) {
        ThemeUiState.Loading -> {
            DriftTheme {
                Surface(modifier = Modifier.fillMaxSize()) {}
            }
        }

        is ThemeUiState.Ready -> {
            DriftTheme(settings = state.settings) {
                Shell(
                    settings = state.settings,
                    navigator = navigator,
                    onSettingsEvent = settingsViewModel::onEvent,
                    addonsContent = { onTextInputFocusChange ->
                        AddonManagerRoute(
                            viewModel = addonManagerViewModel,
                            urlOpener = urlOpener,
                            clipboard = clipboardWriter,
                            onTextInputFocusChange = onTextInputFocusChange,
                        )
                    },
                )
            }
        }
    }
}
