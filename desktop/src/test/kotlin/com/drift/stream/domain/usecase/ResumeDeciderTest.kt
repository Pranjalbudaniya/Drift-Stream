package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.SourceFingerprint
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ResumeDeciderTest {
    private val f = fp(binge = "g")
    private val hit = cand(key = "hit", binge = "g")
    private val miss = cand(key = "miss", binge = "other").withMedia(res = 720)

    private fun decide(
        autoResume: Boolean = true,
        fingerprint: SourceFingerprint? = f,
        streams: List<ParsedStream> = emptyList(),
        progress: ResumeProgress = ResumeProgress(),
    ) = decideResume(
        ResumeInput(
            autoResume = autoResume,
            fingerprint = fingerprint,
            streams = streams,
            progress = progress,
        ),
    )

    @Test
    fun DC1_noAutoResume_isNotApplicable() {
        assertEquals(ResumeStep.NotApplicable, decide(autoResume = false, streams = listOf(hit)))
    }

    @Test
    fun DC2_noFingerprint_isNotApplicable() {
        assertEquals(
            ResumeStep.NotApplicable,
            decide(fingerprint = null, streams = listOf(hit), progress = ResumeProgress(allDone = true)),
        )
    }

    @Test
    fun DC3_matchPresent_startsAtOnce_evenBeforeTheAddonIsDone() {
        assertEquals(ResumeStep.Start(hit), decide(streams = listOf(miss, hit)))
    }

    @Test
    fun DC4_noMatch_nothingAnsweredYet_waits() {
        assertEquals(ResumeStep.Waiting, decide(streams = listOf(miss)))
        assertEquals(ResumeStep.Waiting, decide(streams = emptyList()))
    }

    @Test
    fun DC5_noMatch_addonAnswered_isNotFound() {
        assertEquals(
            ResumeStep.NotFound,
            decide(streams = listOf(miss), progress = ResumeProgress(addonAnswered = true)),
        )
    }

    @Test
    fun DC6_noMatch_allDone_isNotFound() {
        assertEquals(
            ResumeStep.NotFound,
            decide(streams = listOf(miss), progress = ResumeProgress(allDone = true)),
        )
    }

    @Test
    fun DC7_noMatch_waitExpired_isNotFound() {
        assertEquals(
            ResumeStep.NotFound,
            decide(streams = emptyList(), progress = ResumeProgress(waitExpired = true)),
        )
    }

    @Test
    fun DC8_userPicked_isNotApplicable_evenWithAMatch() {
        assertEquals(
            ResumeStep.NotApplicable,
            decide(streams = listOf(hit), progress = ResumeProgress(userPicked = true)),
        )
    }

    @Test
    fun DC9_alreadyHandled_isNotApplicable() {
        assertEquals(
            ResumeStep.NotApplicable,
            decide(streams = listOf(hit), progress = ResumeProgress(handled = true)),
        )
    }

    @Test
    fun DC10_matchArrivesLater_firstWaits_thenStarts() {
        assertEquals(ResumeStep.Waiting, decide(streams = listOf(miss)))
        assertEquals(ResumeStep.Start(hit), decide(streams = listOf(miss, hit)))
    }

    @Test
    fun DC11_lastUsedKey_bestMatchOnly_nullWithoutFingerprintOrMatch() {
        assertEquals("hit", lastUsedKey(f, listOf(miss, hit)))
        assertNull(lastUsedKey(null, listOf(hit)))
        assertNull(lastUsedKey(f, emptyList()))
        assertNull(lastUsedKey(f, listOf(miss)))
    }

    @Test
    fun DC12_fingerprintWithoutAddonHashes_neverStarts_endsNotFound() {
        val noAddons = fp(addons = emptyList(), binge = "g")
        assertEquals(
            ResumeStep.NotFound,
            decide(fingerprint = noAddons, streams = listOf(hit), progress = ResumeProgress(allDone = true)),
        )
    }
}
