package com.drift.stream.domain.usecase

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StreamMatcherTest {
    @Test
    fun SM1_equalBingeGroup_sameAddon_matchesWithBingeTier() {
        val result =
            matchSource(
                fp(binge = "g1"),
                listOf(cand(key = "x", binge = "g2"), cand(key = "c1", binge = "g1").withMedia(res = 720)),
            )
        assertEquals("c1", result?.stream?.key)
        assertEquals(MatchTier.BINGE_GROUP, result?.tier)
    }

    @Test
    fun SM2_otherAddon_neverMatches_evenWithEqualBingeGroup() {
        val result = matchSource(fp(binge = "g1"), listOf(cand(addon = "addon-2", binge = "g1")))
        assertNull(result)
    }

    @Test
    fun SM3_infoHash_ignoresCase_andFileIndex() {
        val result = matchSource(fp(hash = "abcdef0123"), listOf(cand(key = "h", hash = "ABCDEF0123")))
        assertEquals("h", result?.stream?.key)
        assertEquals(MatchTier.INFO_HASH, result?.tier)
    }

    @Test
    fun SM4_attributes_sizeToleranceIsTwentyFivePercent_inclusive() {
        val atLimit = matchSource(fp(), listOf(cand(key = "in").withMedia(size = 2_500_000_000L)))
        val over = matchSource(fp(), listOf(cand(key = "out").withMedia(size = 2_500_000_001L)))
        assertEquals("in", atLimit?.stream?.key)
        assertEquals(MatchTier.ATTRIBUTES, atLimit?.tier)
        assertNull(over)
    }

    @Test
    fun SM5_attributes_differentResolution_noMatch() {
        assertNull(matchSource(fp(), listOf(cand().withMedia(res = 720))))
    }

    @Test
    fun SM6_attributes_codecMustEqual_bothNullIsEqual() {
        assertNull(matchSource(fp(), listOf(cand().withMedia(codec = codecB))))
        val bothNull = matchSource(fp().withFpMedia(codec = null), listOf(cand(key = "n").withMedia(codec = null)))
        assertEquals("n", bothNull?.stream?.key)
    }

    @Test
    fun SM7_attributes_hdrSetsMustEqual() {
        assertNull(matchSource(fp(), listOf(cand().withMedia(hdr = setOf(hdrA)))))
        val same =
            matchSource(
                fp().withFpMedia(hdr = listOf(hdrA.toString())),
                listOf(cand(key = "h").withMedia(hdr = setOf(hdrA))),
            )
        assertEquals("h", same?.stream?.key)
    }

    @Test
    fun SM8_attributes_nullSizeOnEitherSide_noMatch() {
        assertNull(matchSource(fp(), listOf(cand().withMedia(size = null))))
        assertNull(matchSource(fp().withFpMedia(size = null), listOf(cand().withMedia(size = 2_000_000_000L))))
    }

    @Test
    fun SM9_tieBreaks_closerSize_thenMoreSeeders_thenListOrder() {
        val closer =
            matchSource(
                fp(binge = "g"),
                listOf(
                    cand(key = "far", binge = "g").withMedia(size = 2_100_000_000L, seeders = 50),
                    cand(key = "near", binge = "g").withMedia(size = 2_050_000_000L, seeders = 1),
                ),
            )
        assertEquals("near", closer?.stream?.key)
        val seeders =
            matchSource(
                fp(binge = "g"),
                listOf(
                    cand(key = "few", binge = "g").withMedia(size = 2_100_000_000L, seeders = 3),
                    cand(key = "many", binge = "g").withMedia(size = 1_900_000_000L, seeders = 9),
                ),
            )
        assertEquals("many", seeders?.stream?.key)
        val order =
            matchSource(
                fp(binge = "g"),
                listOf(
                    cand(key = "first", binge = "g").withMedia(seeders = 4),
                    cand(key = "second", binge = "g").withMedia(seeders = 4),
                ),
            )
        assertEquals("first", order?.stream?.key)
    }

    @Test
    fun SM10_tierBeatsCloserSize_bingeGroupOverAttributes() {
        val result =
            matchSource(
                fp(binge = "g"),
                listOf(
                    cand(key = "attr").withMedia(size = 2_000_000_000L),
                    cand(key = "binge", binge = "g").withMedia(res = 720, size = 1_600_000_000L),
                ),
            )
        assertEquals("binge", result?.stream?.key)
        assertEquals(MatchTier.BINGE_GROUP, result?.tier)
    }

    @Test
    fun SM11_notOkAndExternalCandidates_areIgnored() {
        val result =
            matchSource(
                fp(binge = "g"),
                listOf(
                    cand(key = "bad", binge = "g").withFlags(ok = false),
                    cand(key = "ext", binge = "g").withFlags(external = true),
                ),
            )
        assertNull(result)
    }

    @Test
    fun SM12_noCandidates_orNoAddonHashes_giveNull() {
        assertNull(matchSource(fp(), emptyList()))
        assertNull(matchSource(fp(addons = emptyList(), binge = "g"), listOf(cand(binge = "g"))))
    }

    @Test
    fun SM13_differentKind_noAttributeMatch() {
        assertNull(matchSource(fp(), listOf(cand(kind = otherKind))))
    }
}
