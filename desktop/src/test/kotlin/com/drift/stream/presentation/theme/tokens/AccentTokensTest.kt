package com.drift.stream.presentation.theme.tokens

import androidx.compose.ui.graphics.Color
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccentTokensTest {
    @Test
    fun AT1_brandAccent_isBlue2979C9() {
        assertEquals(Color(0xFF2979C9), BrandAccent)
    }

    @Test
    fun AT2_swatches_haveUniqueColors_andNoneEqualsTheDefault() {
        val swatches = AccentTokens.swatches
        assertTrue(swatches.isNotEmpty())
        assertEquals(swatches.size, swatches.map { it.argb }.toSet().size)
        assertTrue(swatches.none { it.color == BrandAccent })
        assertFalse(swatches.any { it.id == "blue" })
        val violet = swatches.firstOrNull { it.id == "violet" }
        assertEquals(Color(0xFF6D5EF5), violet?.color)
    }
}
