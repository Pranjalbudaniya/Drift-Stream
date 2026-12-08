package com.drift.stream.presentation.addons

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonCapabilities
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.ResourceSpec
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.platform.ClipboardWriter
import com.drift.stream.platform.UrlOpener
import com.drift.stream.presentation.navigation.Destination
import com.drift.stream.presentation.navigation.Navigator
import com.drift.stream.presentation.navigation.Route
import com.drift.stream.presentation.navigation.Shell
import com.drift.stream.presentation.theme.DriftTheme
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AddonManagerScreenTest {
    private val noopUrlOpener =
        object : UrlOpener {
            override fun open(url: String): Boolean = false
        }
    private val noopClipboard =
        object : ClipboardWriter {
            override fun copy(text: String): Boolean = false
        }

    @Test
    fun AM1_emptyState_showsAddCinemetaAndAddAddon() =
        runComposeUiTest {
            val events = mutableListOf<AddonManagerEvent>()
            setContent {
                DriftTheme {
                    AddonManagerScreen(
                        uiState = AddonManagerUiState(addons = emptyList(), seedLoading = false),
                        onEvent = events::add,
                        effects = emptyFlow(),
                        urlOpener = noopUrlOpener,
                        clipboard = noopClipboard,
                    )
                }
            }

            onNodeWithText("Add Cinemeta").assertIsDisplayed().performClick()
            onNodeWithText("Add add-on").assertIsDisplayed().performClick()
            assertTrue(AddonManagerEvent.AddCinemeta in events)
            assertTrue(events.any { it is AddonManagerEvent.OpenAdd })
        }

    @Test
    fun AM2_threeAddonsOfDifferentCategories_appearUnderTheirSectionHeaders() =
        runComposeUiTest {
            val catalogAddon =
                sampleUiAddon(
                    url = "https://catalog.example/manifest.json",
                    name = "CatalogHub",
                    catalogs = listOf(CatalogSpec("movie", "top", "Top", emptyList())),
                    resources = listOf(ResourceSpec("catalog", null, null)),
                )
            val streamAddon =
                sampleUiAddon(
                    url = "https://stream.example/manifest.json",
                    name = "StreamBox",
                    resources = listOf(ResourceSpec("stream", null, null)),
                )
            val subAddon =
                sampleUiAddon(
                    url = "https://subs.example/manifest.json",
                    name = "SubFinder",
                    resources = listOf(ResourceSpec("subtitles", null, null)),
                )

            setContent {
                DriftTheme {
                    AddonManagerScreen(
                        uiState = AddonManagerUiState(addons = listOf(catalogAddon, streamAddon, subAddon)),
                        onEvent = {},
                        effects = emptyFlow(),
                        urlOpener = noopUrlOpener,
                        clipboard = noopClipboard,
                    )
                }
            }

            val listNode =
                onNode(
                    hasScrollToIndexAction() and
                        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
                )
            listNode.performScrollToNode(isHeading() and hasText("Catalogs"))
            onNode(isHeading() and hasText("Catalogs")).assertIsDisplayed()
            listNode.performScrollToNode(hasText("CatalogHub"))
            onNodeWithText("CatalogHub").assertIsDisplayed()
            listNode.performScrollToNode(isHeading() and hasText("Streams"))
            onNode(isHeading() and hasText("Streams")).assertIsDisplayed()
            listNode.performScrollToNode(hasText("StreamBox"))
            onNodeWithText("StreamBox").assertIsDisplayed()
            listNode.performScrollToNode(isHeading() and hasText("Subtitles"))
            onNode(isHeading() and hasText("Subtitles")).assertIsDisplayed()
            listNode.performScrollToNode(hasText("SubFinder"))
            onNodeWithText("SubFinder").assertIsDisplayed()
        }

    @Test
    fun AM3_clickingSwitch_emitsSetEnabledFalse() =
        runComposeUiTest {
            val cinemeta =
                sampleUiAddon(
                    url = "https://v3-cinemeta.strem.io/manifest.json",
                    name = "Cinemeta",
                    catalogs = listOf(CatalogSpec("movie", "top", "Top", emptyList())),
                    resources = listOf(ResourceSpec("catalog", null, null)),
                )
            val events = mutableListOf<AddonManagerEvent>()

            setContent {
                DriftTheme {
                    AddonManagerScreen(
                        uiState =
                            AddonManagerUiState(
                                addons = listOf(cinemeta),
                                capabilities = AddonCapabilities(hasCatalogs = true, hasStreams = false),
                            ),
                        onEvent = events::add,
                        effects = emptyFlow(),
                        urlOpener = noopUrlOpener,
                        clipboard = noopClipboard,
                    )
                }
            }

            onNodeWithContentDescription("Cinemeta enabled").performClick()
            assertEquals(listOf<AddonManagerEvent>(AddonManagerEvent.SetEnabled(cinemeta, false)), events)
        }

    @Test
    fun AM4_removeOpensDialog_confirmEmitsConfirmRemove_escEmitsCancelRemove() =
        runComposeUiTest {
            val cinemeta =
                sampleUiAddon(
                    url = "https://v3-cinemeta.strem.io/manifest.json",
                    name = "Cinemeta",
                    resources = listOf(ResourceSpec("catalog", null, null)),
                )
            var state by mutableStateOf(AddonManagerUiState(addons = listOf(cinemeta)))
            val events = mutableListOf<AddonManagerEvent>()

            setContent {
                DriftTheme {
                    AddonManagerScreen(
                        uiState = state,
                        onEvent = { event ->
                            events.add(event)
                            when (event) {
                                is AddonManagerEvent.RequestRemove -> state = state.copy(removeTarget = event.addon)
                                AddonManagerEvent.CancelRemove -> state = state.copy(removeTarget = null)
                                AddonManagerEvent.ConfirmRemove -> state = state.copy(removeTarget = null)
                                else -> Unit
                            }
                        },
                        effects = emptyFlow(),
                        urlOpener = noopUrlOpener,
                        clipboard = noopClipboard,
                    )
                }
            }

            onNodeWithContentDescription("More options for Cinemeta").performClick()
            waitForIdle()
            onNodeWithText("Remove").performClick()
            waitForIdle()
            assertTrue(events.any { it is AddonManagerEvent.RequestRemove })

            onNodeWithText("Remove Cinemeta?").assertIsDisplayed()
            onNodeWithText("Cancel").performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertTrue(AddonManagerEvent.CancelRemove in events)

            onNodeWithContentDescription("More options for Cinemeta").performClick()
            waitForIdle()
            onNodeWithText("Remove").performClick()
            waitForIdle()
            onNodeWithText("Remove").performClick()
            waitForIdle()
            assertTrue(AddonManagerEvent.ConfirmRemove in events)
        }

    @Test
    fun AM5_previewShowsNameVersionAndEnabledInstall_andAdultBlockedDisablesInstall() =
        runComposeUiTest {
            val normalManifest =
                sampleManifest(name = "Preview Streamer", version = "2.1.0", adult = false)
            val adultManifest =
                sampleManifest(name = "Adult Streamer", version = "1.0.0", adult = true)
            var state by mutableStateOf(
                AddonManagerUiState(
                    addSheetState =
                        AddSheetState.Preview(
                            manifest = normalManifest,
                            transportUrl = "https://preview.example/manifest.json",
                            displayHost = "preview.example",
                            isHttp = false,
                            alreadyInstalled = false,
                            usable = true,
                            isAdultBlocked = false,
                        ),
                ),
            )

            setContent {
                DriftTheme {
                    AddonManagerScreen(
                        uiState = state,
                        onEvent = {},
                        effects = emptyFlow(),
                        urlOpener = noopUrlOpener,
                        clipboard = noopClipboard,
                    )
                }
            }

            onNodeWithText("Preview Streamer").assertIsDisplayed()
            onNodeWithText("v2.1.0 • preview.example").assertIsDisplayed()
            onNodeWithText("Install").assertIsDisplayed().assertIsEnabled()

            state =
                state.copy(
                    addSheetState =
                        AddSheetState.Preview(
                            manifest = adultManifest,
                            transportUrl = "https://adult.example/manifest.json",
                            displayHost = "adult.example",
                            isHttp = false,
                            alreadyInstalled = false,
                            usable = true,
                            isAdultBlocked = true,
                        ),
                )
            waitForIdle()

            onNodeWithText("This addon is for adults and Family mode is on.").assertIsDisplayed()
            onNodeWithText("Install").assertIsNotEnabled()
        }

    @Test
    fun AM6_typingInFilterField_emitsSearchQueryChanged_andSlashDoesNotFocusGlobalSearch() =
        runComposeUiTest {
            val events = mutableListOf<AddonManagerEvent>()
            val navigator = Navigator(start = Route.TopLevel(Destination.ADDONS))
            setContent {
                DriftTheme {
                    Shell(
                        settings = AppSettings(),
                        navigator = navigator,
                        onSettingsEvent = {},
                        addonsContent = { onTextInputFocusChange ->
                            AddonManagerScreen(
                                uiState = AddonManagerUiState(),
                                onEvent = events::add,
                                effects = emptyFlow(),
                                urlOpener = noopUrlOpener,
                                clipboard = noopClipboard,
                                onTextInputFocusChange = onTextInputFocusChange,
                            )
                        },
                    )
                }
            }

            onNodeWithText("Filter add-ons").performTextInput("cine")
            waitForIdle()
            assertEquals(listOf<AddonManagerEvent>(AddonManagerEvent.SearchQueryChanged("cine")), events)

            onNodeWithText("Filter add-ons").performKeyInput { pressKey(Key.Slash) }
            waitForIdle()
            onNodeWithText("Search").assertIsNotFocused()
        }

    @Test
    fun AM7_enterInUrlField_emitsCheck_andSlashDoesNotFocusGlobalSearch() =
        runComposeUiTest {
            val events = mutableListOf<AddonManagerEvent>()
            val navigator = Navigator(start = Route.TopLevel(Destination.ADDONS))
            setContent {
                DriftTheme {
                    Shell(
                        settings = AppSettings(),
                        navigator = navigator,
                        onSettingsEvent = {},
                        addonsContent = { onTextInputFocusChange ->
                            AddonManagerScreen(
                                uiState =
                                    AddonManagerUiState(
                                        addSheetState = AddSheetState.Input(url = "https://example.com"),
                                    ),
                                onEvent = events::add,
                                effects = emptyFlow(),
                                urlOpener = noopUrlOpener,
                                clipboard = noopClipboard,
                                onTextInputFocusChange = onTextInputFocusChange,
                            )
                        },
                    )
                }
            }

            onAllNodes(isRoot())[0].performKeyInput { pressKey(Key.Slash) }
            waitForIdle()
            onNodeWithText("Search").assertIsNotFocused()

            onNodeWithText("Addon URL").performKeyInput { pressKey(Key.Enter) }
            assertTrue(AddonManagerEvent.Check in events)
        }

    @Test
    fun AM8_cardWhoseLastRefreshFailed_showsWarningMark() =
        runComposeUiTest {
            val failing =
                sampleUiAddon(
                    url = "https://broken.example/manifest.json",
                    name = "Broken Addon",
                    resources = listOf(ResourceSpec("stream", null, null)),
                )
            setContent {
                DriftTheme {
                    AddonManagerScreen(
                        uiState =
                            AddonManagerUiState(
                                addons = listOf(failing),
                                failedRefreshAddons = setOf("Broken Addon"),
                            ),
                        onEvent = {},
                        effects = emptyFlow(),
                        urlOpener = noopUrlOpener,
                        clipboard = noopClipboard,
                    )
                }
            }

            onNodeWithContentDescription("Couldn't refresh").assertIsDisplayed()
            onNodeWithText("Couldn't refresh").assertIsDisplayed()
        }

    private fun sampleManifest(
        name: String,
        version: String = "1.0.0",
        adult: Boolean = false,
        catalogs: List<CatalogSpec> = emptyList(),
        resources: List<ResourceSpec> = listOf(ResourceSpec("stream", null, null)),
    ): AddonManifest =
        AddonManifest(
            id = "id.${name.lowercase().replace(" ", ".")}",
            version = version,
            name = name,
            description = "Description for $name",
            logo = null,
            background = null,
            types = listOf("movie"),
            idPrefixes = null,
            resources = resources,
            catalogs = catalogs,
            behaviorHints =
                ManifestHints(
                    adult = adult,
                    p2p = false,
                    configurable = false,
                    configurationRequired = false,
                ),
        )

    private fun sampleUiAddon(
        url: String,
        name: String,
        catalogs: List<CatalogSpec> = emptyList(),
        resources: List<ResourceSpec> = emptyList(),
    ): Addon =
        Addon(
            transportUrl = url,
            manifest = sampleManifest(name = name, catalogs = catalogs, resources = resources),
            enabled = true,
            position = 0,
            source = AddonSource.LOCAL,
            installedAt = 1_000L,
        )
}
