package com.drift.stream.presentation.addons

import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonCapabilities
import com.drift.stream.domain.model.AddonCategory
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.usecase.AddonFilters
import org.jetbrains.compose.resources.StringResource

data class AddonErrorText(
    val resId: StringResource,
    val formatArgs: List<Any> = emptyList(),
)

sealed interface AddSheetState {
    data object Closed : AddSheetState

    data class Input(
        val url: String = "",
        val error: AddonErrorText? = null,
    ) : AddSheetState

    data class Checking(
        val url: String,
    ) : AddSheetState

    data class Preview(
        val manifest: AddonManifest,
        val transportUrl: String,
        val displayHost: String,
        val isHttp: Boolean,
        val alreadyInstalled: Boolean,
        val usable: Boolean,
        val isAdultBlocked: Boolean = false,
    ) : AddSheetState

    data class Installing(
        val transportUrl: String,
    ) : AddSheetState
}

data class AddonManagerUiState(
    val addons: List<Addon> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: AddonCategory? = null,
    val capabilities: AddonCapabilities = AddonCapabilities(hasCatalogs = false, hasStreams = false),
    val seedLoading: Boolean = false,
    val seedFailed: Boolean = false,
    val addSheetState: AddSheetState = AddSheetState.Closed,
    val removeTarget: Addon? = null,
    val isFamilyMode: Boolean = true,
    val isRefreshingAll: Boolean = false,
    val refreshProgress: Pair<Int, Int>? = null,
    val failedRefreshAddons: Set<String> = emptySet(),
) {
    val visibleAddons: List<Addon>
        get() = AddonFilters.filterInstalled(addons, searchQuery, selectedCategory)

    val sections: List<Pair<AddonCategory, List<Addon>>>
        get() = AddonFilters.groupBySection(visibleAddons)

    val categoryCounts: Map<AddonCategory, Int>
        get() = AddonFilters.categoryCounts(addons)

    val flattenedVisibleAddons: List<Addon>
        get() =
            if (selectedCategory == null) {
                sections.flatMap { it.second }
            } else {
                visibleAddons
            }
}

sealed interface AddonManagerEvent {
    data object RetrySeed : AddonManagerEvent

    data object AddCinemeta : AddonManagerEvent

    data class OpenAdd(
        val prefill: String? = null,
        val autoCheck: Boolean = false,
    ) : AddonManagerEvent

    data class UrlChanged(
        val url: String,
    ) : AddonManagerEvent

    data object Check : AddonManagerEvent

    data object Install : AddonManagerEvent

    data object DismissAddSheet : AddonManagerEvent

    data class SearchQueryChanged(
        val query: String,
    ) : AddonManagerEvent

    data object ClearSearch : AddonManagerEvent

    data class SelectCategory(
        val category: AddonCategory?,
    ) : AddonManagerEvent

    data object RefreshAll : AddonManagerEvent

    data class SetEnabled(
        val addon: Addon,
        val enabled: Boolean,
    ) : AddonManagerEvent

    data class MoveUp(
        val addon: Addon,
    ) : AddonManagerEvent

    data class MoveDown(
        val addon: Addon,
    ) : AddonManagerEvent

    data class Refresh(
        val addon: Addon,
    ) : AddonManagerEvent

    data class RequestRemove(
        val addon: Addon,
    ) : AddonManagerEvent

    data object ConfirmRemove : AddonManagerEvent

    data object CancelRemove : AddonManagerEvent

    data class CopyUrl(
        val addon: Addon,
    ) : AddonManagerEvent

    data class OpenConfigure(
        val addon: Addon,
    ) : AddonManagerEvent
}

sealed interface AddonManagerEffect {
    data class ShowMessage(
        val messageRes: StringResource,
        val formatArgs: List<Any> = emptyList(),
    ) : AddonManagerEffect

    data class CopyToClipboard(
        val text: String,
    ) : AddonManagerEffect

    data class OpenUrl(
        val url: String,
    ) : AddonManagerEffect
}
