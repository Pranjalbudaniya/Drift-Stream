package com.drift.stream

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import com.drift.stream.platform.ClipboardWriter
import com.drift.stream.platform.UrlOpener
import com.drift.stream.presentation.addons.AddonManagerRoute
import com.drift.stream.presentation.addons.AddonManagerViewModel
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.discover.DiscoverRoute
import com.drift.stream.presentation.discover.DiscoverViewModel
import com.drift.stream.presentation.home.HomeRoute
import com.drift.stream.presentation.home.HomeViewModel
import com.drift.stream.presentation.navigation.Destination
import com.drift.stream.presentation.navigation.Navigator
import com.drift.stream.presentation.navigation.Shell
import com.drift.stream.presentation.settings.SettingsViewModel
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.ThemeUiState
import com.drift.stream.presentation.theme.ThemeViewModel
import com.drift.stream.presentation.theme.trackInputModality
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun App(
    themeViewModel: ThemeViewModel = koinViewModel(),
    settingsViewModel: SettingsViewModel = koinViewModel(),
    addonManagerViewModel: AddonManagerViewModel = koinViewModel(),
    homeViewModel: HomeViewModel = koinViewModel(),
    discoverViewModel: DiscoverViewModel = koinViewModel(),
    urlOpener: UrlOpener = koinInject(),
    clipboardWriter: ClipboardWriter = koinInject(),
    imageLoader: ImageLoader = koinInject(),
) {
    val themeUiState by themeViewModel.uiState.collectAsStateWithLifecycle()
    val navigator = remember { Navigator() }
    val inputModality = remember { InputModality() }

    CompositionLocalProvider(
        LocalInputModality provides inputModality,
        LocalPosterImageLoader provides imageLoader,
    ) {
        Box(modifier = Modifier.fillMaxSize().trackInputModality(inputModality)) {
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
                            homeContent = { onOpenDetail ->
                                HomeRoute(
                                    viewModel = homeViewModel,
                                    onOpenDetail = onOpenDetail,
                                    onOpenAddons = { navigator.navigateTop(Destination.ADDONS) },
                                )
                            },
                            discoverContent = { onOpenDetail ->
                                DiscoverRoute(
                                    viewModel = discoverViewModel,
                                    onOpenDetail = onOpenDetail,
                                    onOpenAddons = { navigator.navigateTop(Destination.ADDONS) },
                                )
                            },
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
    }
}
