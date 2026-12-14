package com.drift.stream.presentation.discover

import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.DiscoverSelection
import com.drift.stream.domain.usecase.resolveDiscoverSelection

internal fun clearedDiscoverUiState(
    current: DiscoverUiState,
    phase: DiscoverPhase,
): DiscoverUiState =
    current.copy(
        phase = phase,
        types = emptyList(),
        selectedType = null,
        catalogs = emptyList(),
        selectedCatalogKey = null,
        genreUi = null,
        items = emptyList(),
    )

internal fun isLoadMoreReady(
    phase: DiscoverPhase,
    hasMore: Boolean,
    idle: Boolean,
): Boolean = phase is DiscoverPhase.Content && hasMore && idle

internal fun handleUserSelection(
    current: DiscoverSelection?,
    catalogs: List<DiscoverCatalog>,
    lastCatalogByType: MutableMap<String, String>,
    event: DiscoverEvent,
): DiscoverSelection? =
    when (event) {
        is DiscoverEvent.SelectType -> {
            if (current != null && event.type != current.type) {
                lastCatalogByType[current.type] = current.catalogKey
                val wanted = DiscoverSelection(type = event.type, catalogKey = "", genre = null)
                resolveDiscoverSelection(catalogs, wanted, lastCatalogByType)
            } else {
                null
            }
        }

        is DiscoverEvent.SelectCatalog -> {
            if (current != null && event.catalogKey != current.catalogKey) {
                lastCatalogByType[current.type] = event.catalogKey
                val wanted = DiscoverSelection(type = current.type, catalogKey = event.catalogKey, genre = null)
                resolveDiscoverSelection(catalogs, wanted, lastCatalogByType)
            } else {
                null
            }
        }

        is DiscoverEvent.SelectGenre -> {
            if (current != null && event.genre != current.genre) {
                val wanted =
                    DiscoverSelection(
                        type = current.type,
                        catalogKey = current.catalogKey,
                        genre = event.genre,
                    )
                resolveDiscoverSelection(catalogs, wanted, lastCatalogByType)
            } else {
                null
            }
        }

        else -> {
            null
        }
    }
