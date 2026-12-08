package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonCategory
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.ResourceSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonFiltersTest {
    private fun testAddon(
        id: String,
        name: String,
        desc: String = "",
        url: String = "https://example.com/manifest.json",
    ): Addon =
        Addon(
            transportUrl = url,
            manifest =
                AddonManifest(
                    id = id,
                    version = "1.0.0",
                    name = name,
                    description = desc,
                    logo = null,
                    background = null,
                    types = listOf("movie"),
                    idPrefixes = null,
                    resources = emptyList(),
                    catalogs = emptyList(),
                    behaviorHints =
                        ManifestHints(
                            adult = false,
                            p2p = false,
                            configurable = false,
                            configurationRequired = false,
                        ),
                ),
            enabled = true,
            position = 0,
            source = AddonSource.LOCAL,
            installedAt = 0L,
        )

    private fun testCapabilitiesAddon(
        id: String,
        name: String,
        catalogs: List<CatalogSpec> = emptyList(),
        resources: List<ResourceSpec> = emptyList(),
    ): Addon =
        Addon(
            transportUrl = "https://example.com/manifest.json",
            manifest =
                AddonManifest(
                    id = id,
                    version = "1.0.0",
                    name = name,
                    description = "",
                    logo = null,
                    background = null,
                    types = listOf("movie"),
                    idPrefixes = null,
                    resources = resources,
                    catalogs = catalogs,
                    behaviorHints =
                        ManifestHints(
                            adult = false,
                            p2p = false,
                            configurable = false,
                            configurationRequired = false,
                        ),
                ),
            enabled = true,
            position = 0,
            source = AddonSource.LOCAL,
            installedAt = 0L,
        )

    @Test
    fun toDisplayHost_extractsHostCorrectly() {
        assertEquals("cinemeta.strem.io", "https://cinemeta.strem.io/manifest.json".toDisplayHost())
        assertEquals("localhost", "http://localhost:8080/manifest.json".toDisplayHost())
        assertEquals("torrentio.strem.fun", "stremio://torrentio.strem.fun/manifest.json".toDisplayHost())
    }

    @Test
    fun filterInstalled_searchMatchesNameDescriptionAndHost_withTrimAndCaseInsensitivity() {
        val addons =
            listOf(
                testAddon(
                    id = "cinemeta",
                    name = "Cinemeta",
                    desc = "Official catalog addon",
                    url = "https://v3-cinemeta.strem.io/manifest.json",
                ),
                testAddon(
                    id = "torrentio",
                    name = "Torrentio",
                    desc = "Torrent streams provider",
                    url = "https://torrentio.strem.fun/manifest.json",
                ),
                testAddon(
                    id = "opensubtitles",
                    name = "OpenSubtitles",
                    desc = "Multi-language subtitles",
                    url = "https://subtitles.strem.io/manifest.json",
                ),
            )

        val byName = AddonFilters.filterInstalled(addons, "  CINE  ", null)
        assertEquals(1, byName.size)
        assertEquals("Cinemeta", byName[0].manifest.name)

        val byDesc = AddonFilters.filterInstalled(addons, "provider", null)
        assertEquals(1, byDesc.size)
        assertEquals("Torrentio", byDesc[0].manifest.name)

        val byHost = AddonFilters.filterInstalled(addons, "strem.fun", null)
        assertEquals(1, byHost.size)
        assertEquals("Torrentio", byHost[0].manifest.name)

        val noMatch = AddonFilters.filterInstalled(addons, "nonexistent", null)
        assertTrue(noMatch.isEmpty())
    }

    @Test
    fun filterInstalled_categoryFilterMatchesIfAddonContainsCategory() {
        val catalogAndStream =
            testCapabilitiesAddon(
                id = "multi",
                name = "Multi",
                catalogs = listOf(CatalogSpec("movie", "top", "Top", emptyList())),
                resources = listOf(ResourceSpec("stream", null, null)),
            )
        val subOnly =
            testCapabilitiesAddon(
                id = "sub",
                name = "Sub",
                resources = listOf(ResourceSpec("subtitles", null, null)),
            )
        val addons = listOf(catalogAndStream, subOnly)

        assertEquals(listOf(catalogAndStream), AddonFilters.filterInstalled(addons, "", AddonCategory.CATALOGS))
        assertEquals(listOf(catalogAndStream), AddonFilters.filterInstalled(addons, "", AddonCategory.STREAMS))
        assertEquals(listOf(subOnly), AddonFilters.filterInstalled(addons, "", AddonCategory.SUBTITLES))
        assertEquals(addons, AddonFilters.filterInstalled(addons, "", null))
    }

    @Test
    fun groupBySection_ordersSectionsPlacesEachAddonOnceAndOmitsEmptySections() {
        val multiCatalogStream =
            testCapabilitiesAddon(
                id = "multi",
                name = "Multi (Catalogs + Streams)",
                catalogs = listOf(CatalogSpec("movie", "top", "Top", emptyList())),
                resources = listOf(ResourceSpec("stream", null, null)),
            )
        val pureStream =
            testCapabilitiesAddon(
                id = "stream",
                name = "Pure Stream",
                resources = listOf(ResourceSpec("stream", null, null)),
            )
        val otherAddon =
            testCapabilitiesAddon(
                id = "other",
                name = "Meta Addon",
                resources = listOf(ResourceSpec("meta", null, null)),
            )
        val addons = listOf(multiCatalogStream, pureStream, otherAddon)

        val sections = AddonFilters.groupBySection(addons)

        assertEquals(3, sections.size)
        assertEquals(AddonCategory.CATALOGS, sections[0].first)
        assertEquals(AddonCategory.STREAMS, sections[1].first)
        assertEquals(AddonCategory.OTHER, sections[2].first)
        assertEquals(listOf(multiCatalogStream), sections[0].second)
        assertEquals(listOf(pureStream), sections[1].second)
        assertEquals(listOf(otherAddon), sections[2].second)
    }

    @Test
    fun categoryCounts_countsAddonTowardEveryCategoryItHas() {
        val multi =
            testCapabilitiesAddon(
                id = "multi",
                name = "Multi",
                catalogs = listOf(CatalogSpec("movie", "top", "Top", emptyList())),
                resources = listOf(ResourceSpec("stream", null, null)),
            )
        val stream =
            testCapabilitiesAddon(
                id = "stream",
                name = "Stream",
                resources = listOf(ResourceSpec("stream", null, null)),
            )

        val counts = AddonFilters.categoryCounts(listOf(multi, stream))
        assertEquals(1, counts[AddonCategory.CATALOGS])
        assertEquals(2, counts[AddonCategory.STREAMS])
        assertEquals(null, counts[AddonCategory.SUBTITLES])
    }
}
