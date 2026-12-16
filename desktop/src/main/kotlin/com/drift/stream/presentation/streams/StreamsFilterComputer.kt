package com.drift.stream.presentation.streams

import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.StreamFilters
import com.drift.stream.domain.model.StreamKind
import com.drift.stream.domain.model.TypeFilter
import com.drift.stream.domain.usecase.LanguageCodes
import com.drift.stream.domain.usecase.StreamOrdering

private const val MIN_OPTIONS_FOR_FILTER = 2

internal data class CrossCounts(
    val resCounts: Map<Int, Int>,
    val allResCount: Int,
    val addonCounts: Map<String, Int>,
    val allAddonsCount: Int,
    val langCounts: Map<String, Int>,
    val anyLangCount: Int,
    val directCount: Int,
    val torrentCount: Int,
    val allTypeCount: Int,
    val cachedCount: Int,
)

internal data class CrossCountParams(
    val all: List<ParsedStream>,
    val filters: StreamFilters,
    val availableResolutions: List<Int>,
    val activeUrls: Set<String>,
    val presentLanguages: List<String>,
    val hideCam: Boolean,
)

internal data class FilteredStateBundle(
    val filters: StreamFilters,
    val sortedFiltered: List<ParsedStream>,
    val resolutions: List<Int>,
    val crossCounts: CrossCounts,
    val addonOptions: List<AddonFilterOption>,
    val languages: List<String>,
    val showAddon: Boolean,
    val hasDirect: Boolean,
    val hasTorrent: Boolean,
    val hasCached: Boolean,
)

internal object StreamsFilterComputer {
    fun extractActiveUrls(
        matching: List<Addon>,
        availableAddons: List<AddonFilterOption>,
    ): Set<String> =
        if (matching.isNotEmpty()) {
            matching.map { it.transportUrl }.toSet()
        } else {
            availableAddons.map { it.transportUrl }.toSet()
        }

    fun sanitizeFilters(
        state: StreamsUiState,
        all: List<ParsedStream>,
        availableResolutions: List<Int>,
        activeUrls: Set<String>,
        presentLanguages: List<String>,
    ): StreamFilters {
        val validAddon = if (state.selectedAddon in activeUrls) state.selectedAddon else null
        if (all.isEmpty()) {
            return StreamFilters(
                resolution = state.selectedResolution,
                addonKey = validAddon,
                language = state.selectedLanguage,
                type = state.selectedType,
                cachedOnly = state.cachedOnly,
            )
        }
        val validRes = if (state.selectedResolution in availableResolutions) state.selectedResolution else null
        val validLang = if (state.selectedLanguage in presentLanguages) state.selectedLanguage else null

        val hasDirect = all.any { it.kind == StreamKind.Direct }
        val hasTorrent = all.any { it.kind == StreamKind.Torrent }
        val validType =
            when (state.selectedType) {
                TypeFilter.ALL -> TypeFilter.ALL
                TypeFilter.DIRECT -> if (hasDirect) TypeFilter.DIRECT else TypeFilter.ALL
                TypeFilter.TORRENT -> if (hasTorrent) TypeFilter.TORRENT else TypeFilter.ALL
            }

        val hasCached = all.any { it.debrid?.cached == true }
        val validCachedOnly = if (hasCached) state.cachedOnly else false

        return StreamFilters(
            resolution = validRes,
            addonKey = validAddon,
            language = validLang,
            type = validType,
            cachedOnly = validCachedOnly,
        )
    }

    fun computeCrossCounts(params: CrossCountParams): CrossCounts {
        val baseForRes = StreamOrdering.applyFilters(params.all, params.filters.copy(resolution = null), params.hideCam)
        val resCounts = params.availableResolutions.associateWith { r -> baseForRes.count { it.resolution == r } }

        val baseForAddon = StreamOrdering.applyFilters(params.all, params.filters.copy(addonKey = null), params.hideCam)
        val addonCounts =
            params.activeUrls.associateWith { id ->
                baseForAddon.count { id in it.addonKeys || id in it.addonNames }
            }

        val baseForLang = StreamOrdering.applyFilters(params.all, params.filters.copy(language = null), params.hideCam)
        val langCounts =
            params.presentLanguages.associateWith { code ->
                baseForLang.count {
                    code in LanguageCodes.codes(it.languages) || it.languages.multi || it.languages.dualAudio
                }
            }

        val baseForType =
            StreamOrdering.applyFilters(
                params.all,
                params.filters.copy(type = TypeFilter.ALL),
                params.hideCam,
            )
        val baseForCached =
            StreamOrdering.applyFilters(
                params.all,
                params.filters.copy(cachedOnly = false),
                params.hideCam,
            )

        return CrossCounts(
            resCounts = resCounts,
            allResCount = baseForRes.size,
            addonCounts = addonCounts,
            allAddonsCount = baseForAddon.size,
            langCounts = langCounts,
            anyLangCount = baseForLang.size,
            directCount = baseForType.count { it.kind == StreamKind.Direct },
            torrentCount = baseForType.count { it.kind == StreamKind.Torrent },
            allTypeCount = baseForType.size,
            cachedCount = baseForCached.count { it.debrid?.cached == true },
        )
    }

    fun buildAddonOptionsList(
        matching: List<Addon>,
        currentOptions: List<AddonFilterOption>,
        addonCounts: Map<String, Int>,
        failedUrls: Set<String>,
    ): List<AddonFilterOption> =
        if (matching.isNotEmpty()) {
            StreamsFilterReducer.disambiguateAddons(matching).map { (addon, label) ->
                AddonFilterOption(
                    transportUrl = addon.transportUrl,
                    displayName = label,
                    count = addonCounts[addon.transportUrl] ?: 0,
                    failed = addon.transportUrl in failedUrls,
                )
            }
        } else {
            currentOptions.map { opt ->
                opt.copy(
                    count = addonCounts[opt.transportUrl] ?: 0,
                    failed = opt.transportUrl in failedUrls,
                )
            }
        }

    fun assembleState(
        state: StreamsUiState,
        bundle: FilteredStateBundle,
    ): StreamsUiState =
        state.copy(
            selectedResolution = bundle.filters.resolution,
            selectedAddon = bundle.filters.addonKey,
            selectedLanguage = bundle.filters.language,
            selectedType = bundle.filters.type,
            cachedOnly = bundle.filters.cachedOnly,
            filteredStreams = bundle.sortedFiltered,
            availableResolutions = bundle.resolutions,
            resolutionCounts = bundle.crossCounts.resCounts,
            allResolutionsCount = bundle.crossCounts.allResCount,
            availableAddons = bundle.addonOptions,
            allAddonsCount = bundle.crossCounts.allAddonsCount,
            showAddonFilter = bundle.showAddon,
            availableLanguages = bundle.languages,
            languageCounts = bundle.crossCounts.langCounts,
            anyLanguageCount = bundle.crossCounts.anyLangCount,
            typeDirectCount = bundle.crossCounts.directCount,
            typeTorrentCount = bundle.crossCounts.torrentCount,
            allTypesCount = bundle.crossCounts.allTypeCount,
            cachedCount = bundle.crossCounts.cachedCount,
            showResolutionFilter = bundle.resolutions.size >= MIN_OPTIONS_FOR_FILTER,
            showLanguageFilter = bundle.languages.size >= MIN_OPTIONS_FOR_FILTER,
            showTypeFilter = bundle.hasDirect && bundle.hasTorrent,
            showCachedFilter = bundle.hasCached,
        )
}
