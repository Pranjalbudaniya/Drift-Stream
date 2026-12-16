package com.drift.stream.presentation.streams

import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.SourceFingerprint
import com.drift.stream.domain.model.StreamFilters
import com.drift.stream.domain.model.StreamSource
import com.drift.stream.domain.model.hashAddonKey
import com.drift.stream.domain.usecase.StreamMatching
import com.drift.stream.domain.usecase.StreamOrdering

internal object StreamsViewModelHelpers {
    fun updatedFiltersOrNull(
        state: StreamsUiState,
        event: StreamsEvent,
    ): StreamFilters? {
        val filters = state.filters
        return when (event) {
            is StreamsEvent.SelectResolution -> {
                StreamFilterMemory.resolution = event.resolution
                filters.copy(resolution = event.resolution)
            }

            is StreamsEvent.SelectAddon -> {
                filters.copy(addonKey = event.addonKey)
            }

            is StreamsEvent.SelectLanguage -> {
                StreamFilterMemory.language = event.language
                filters.copy(language = event.language)
            }

            is StreamsEvent.SelectType -> {
                StreamFilterMemory.type = event.type
                filters.copy(type = event.type)
            }

            StreamsEvent.ToggleCached -> {
                val toggled = !state.cachedOnly
                StreamFilterMemory.cachedOnly = toggled
                filters.copy(cachedOnly = toggled)
            }

            else -> {
                null
            }
        }
    }

    fun enrichAndCombine(
        request: StreamsRequest,
        items: List<ParsedStream>,
        initialItems: List<ParsedStream>,
    ): List<ParsedStream> {
        val enriched =
            items.map { item ->
                val match =
                    if (item.fileName.isNullOrBlank()) {
                        item.match
                    } else {
                        StreamMatching.matchOf(
                            item.fileName,
                            request.season,
                            request.episode,
                            request.year,
                        )
                    }
                item.copy(match = match)
            }
        return if (initialItems.isEmpty()) {
            StreamOrdering.sort(StreamOrdering.dedupe(enriched))
        } else {
            StreamOrdering.sort(StreamOrdering.dedupe(initialItems + enriched))
        }
    }

    fun isResumeAddonDisabled(
        addonsLoaded: Boolean,
        fingerprint: SourceFingerprint?,
        cachedActiveAddons: List<Addon>,
    ): Boolean =
        if (addonsLoaded && fingerprint != null && fingerprint.addonKeyHashes.isNotEmpty()) {
            fingerprint.addonKeyHashes.none { hash ->
                cachedActiveAddons.any { hashAddonKey(it.transportUrl) == hash }
            }
        } else {
            false
        }

    fun linkEffectFor(event: StreamsEvent): StreamsEffect? =
        when (event) {
            is StreamsEvent.CopyLink -> {
                val url =
                    (event.stream.stream.source as? StreamSource.Url)?.url
                        ?: (event.stream.stream.source as? StreamSource.External)?.url
                url?.takeIf { it.isNotBlank() }?.let { StreamsEffect.CopyText(it) }
            }

            is StreamsEvent.OpenLinkExternal -> {
                val url =
                    (event.stream.stream.source as? StreamSource.External)?.url
                        ?: (event.stream.stream.source as? StreamSource.Url)?.url
                url?.takeIf { it.isNotBlank() }?.let { StreamsEffect.OpenExternalUrl(it) }
            }

            else -> {
                null
            }
        }
}
