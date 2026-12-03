package com.drift.stream.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class SeedColorTest {
    @Test
    fun SC1_normalizeSeed_clampsDarkSeedToTone30() {
        val veryDark = Color(Hct.from(260.0, 48.0, 10.0).toInt())
        val normalized = normalizeSeed(veryDark)
        val resultTone = Hct.fromInt(normalized.toArgb()).tone
        assertTrue(abs(resultTone - MIN_SEED_TONE) <= 1.5, "Expected tone near $MIN_SEED_TONE, got $resultTone")
    }

    @Test
    fun SC2_normalizeSeed_clampsLightSeedToTone80() {
        val veryLight = Color(Hct.from(210.0, 36.0, 95.0).toInt())
        val normalized = normalizeSeed(veryLight)
        val resultTone = Hct.fromInt(normalized.toArgb()).tone
        assertTrue(abs(resultTone - MAX_SEED_TONE) <= 1.5, "Expected tone near $MAX_SEED_TONE, got $resultTone")
    }

    @Test
    fun SC3_normalizeSeed_keepsMidToneSeed() {
        val midTone = Color(Hct.from(270.0, 56.0, 52.0).toInt())
        val origTone = Hct.fromInt(midTone.toArgb()).tone
        val normalized = normalizeSeed(midTone)
        val resultTone = Hct.fromInt(normalized.toArgb()).tone
        assertTrue(abs(resultTone - origTone) <= 1.0, "Expected tone ~$origTone unchanged, got $resultTone")
    }
}
