package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonCategory
import com.drift.stream.domain.model.categoriesOf
import com.drift.stream.domain.model.primaryCategory

private const val HTTPS_SCHEME = "https://"
private const val HTTP_SCHEME = "http://"
private const val STREMIO_SCHEME = "stremio://"

fun String.toDisplayHost(): String {
    val withoutScheme =
        when {
            startsWith(HTTPS_SCHEME, ignoreCase = true) -> substring(HTTPS_SCHEME.length)
            startsWith(HTTP_SCHEME, ignoreCase = true) -> substring(HTTP_SCHEME.length)
            startsWith(STREMIO_SCHEME, ignoreCase = true) -> substring(STREMIO_SCHEME.length)
            else -> this
        }
    return withoutScheme.substringBefore('/').substringBefore(':')
}

object AddonFilters {
    fun filterInstalled(
        addons: List<Addon>,
        query: String,
        category: AddonCategory?,
    ): List<Addon> {
        val trimmed = query.trim()
        return addons.filter { addon ->
            val matchesCategory = category == null || category in categoriesOf(addon.manifest)
            val matchesQuery =
                trimmed.isEmpty() ||
                    addon.manifest.name.contains(trimmed, ignoreCase = true) ||
                    addon.manifest.description.contains(trimmed, ignoreCase = true) ||
                    addon.transportUrl.toDisplayHost().contains(trimmed, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }

    fun groupBySection(addons: List<Addon>): List<Pair<AddonCategory, List<Addon>>> {
        val order =
            listOf(
                AddonCategory.CATALOGS,
                AddonCategory.STREAMS,
                AddonCategory.SUBTITLES,
                AddonCategory.OTHER,
            )
        val grouped = addons.groupBy { primaryCategory(categoriesOf(it.manifest)) }
        return order.mapNotNull { cat ->
            val list = grouped[cat]
            if (!list.isNullOrEmpty()) cat to list else null
        }
    }

    fun categoryCounts(addons: List<Addon>): Map<AddonCategory, Int> {
        val counts = mutableMapOf<AddonCategory, Int>()
        for (addon in addons) {
            for (cat in categoriesOf(addon.manifest)) {
                counts[cat] = (counts[cat] ?: 0) + 1
            }
        }
        return counts
    }
}
