package com.drift.stream.presentation.streams

import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.StreamFilters
import com.drift.stream.domain.model.StreamSort
import com.drift.stream.domain.model.TypeFilter
import com.drift.stream.domain.repository.AddonFailure
import org.jetbrains.compose.resources.StringResource

data class StreamsRequest(
    val type: String,
    val metaId: String,
    val videoId: String,
    val title: String,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    val posterUrl: String? = null,
    val logoUrl: String? = null,
    val backgroundUrl: String? = null,
    val metaName: String? = null,
    val autoResume: Boolean = false,
    val sourceHintKey: String? = null,
)

data class AddonFilterOption(
    val transportUrl: String,
    val displayName: String,
    val count: Int,
    val failed: Boolean = false,
)

enum class ResumeUi {
    None,
    Looking,
    NotFound,
}

data class StreamsUiState(
    val request: StreamsRequest? = null,
    val isLoading: Boolean = false,
    val answered: Int = 0,
    val total: Int = 0,
    val allStreams: List<ParsedStream> = emptyList(),
    val filteredStreams: List<ParsedStream> = emptyList(),
    val availableResolutions: List<Int> = emptyList(),
    val resolutionCounts: Map<Int, Int> = emptyMap(),
    val allResolutionsCount: Int = 0,
    val selectedResolution: Int? = null,
    val availableAddons: List<AddonFilterOption> = emptyList(),
    val allAddonsCount: Int = 0,
    val selectedAddon: String? = null,
    val showAddonFilter: Boolean = false,
    val availableLanguages: List<String> = emptyList(),
    val languageCounts: Map<String, Int> = emptyMap(),
    val anyLanguageCount: Int = 0,
    val selectedLanguage: String? = null,
    val typeDirectCount: Int = 0,
    val typeTorrentCount: Int = 0,
    val allTypesCount: Int = 0,
    val selectedType: TypeFilter = TypeFilter.ALL,
    val cachedCount: Int = 0,
    val cachedOnly: Boolean = false,
    val sort: StreamSort = StreamSort.BEST,
    val preferredLanguage: String? = null,
    val preferredQuality: Int? = null,
    val hideCam: Boolean = false,
    val showResolutionFilter: Boolean = false,
    val showLanguageFilter: Boolean = false,
    val showTypeFilter: Boolean = false,
    val showCachedFilter: Boolean = false,
    val detailsStream: ParsedStream? = null,
    val failures: List<AddonFailure> = emptyList(),
    val isDone: Boolean = false,
    val quickPlayHandled: Boolean = false,
    val resume: ResumeUi = ResumeUi.None,
    val lastUsedKey: String? = null,
) {
    val filters: StreamFilters
        get() =
            StreamFilters(
                resolution = selectedResolution,
                addonKey = selectedAddon,
                language = selectedLanguage,
                type = selectedType,
                cachedOnly = cachedOnly,
            )
}

sealed interface StreamsEffect {
    data class PlayStream(
        val request: StreamsRequest,
        val stream: ParsedStream,
    ) : StreamsEffect

    data class OpenExternalUrl(
        val url: String,
    ) : StreamsEffect

    data class CopyText(
        val text: String,
    ) : StreamsEffect

    data class ShowMessage(
        val messageRes: StringResource,
        val formatArgs: List<Any> = emptyList(),
    ) : StreamsEffect

    data class NavigateToStore(
        val category: String,
    ) : StreamsEffect

    data object DismissSheet : StreamsEffect
}

sealed interface StreamsEvent {
    data class SetRequest(
        val request: StreamsRequest,
    ) : StreamsEvent

    data object ClearRequest : StreamsEvent

    data class SelectResolution(
        val resolution: Int?,
    ) : StreamsEvent

    data class SelectAddon(
        val addonKey: String?,
    ) : StreamsEvent

    data class SelectLanguage(
        val language: String?,
    ) : StreamsEvent

    data class SelectType(
        val type: TypeFilter,
    ) : StreamsEvent

    data object ToggleCached : StreamsEvent

    data class SelectSort(
        val sort: StreamSort,
    ) : StreamsEvent

    data object ClearFilters : StreamsEvent

    data class ShowDetails(
        val stream: ParsedStream,
    ) : StreamsEvent

    data object DismissDetails : StreamsEvent

    data class CopyFileName(
        val fileName: String,
    ) : StreamsEvent

    data object Refresh : StreamsEvent

    data object RetryFailed : StreamsEvent

    data class PlayStream(
        val stream: ParsedStream,
    ) : StreamsEvent

    data class CopyLink(
        val stream: ParsedStream,
    ) : StreamsEvent

    data class OpenLinkExternal(
        val stream: ParsedStream,
    ) : StreamsEvent

    data object FindStreams : StreamsEvent

    data object Dismiss : StreamsEvent
}
