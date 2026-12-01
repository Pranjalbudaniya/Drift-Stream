package com.drift.stream.presentation.theme.tokens.icons

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DriftLogoTest {
    @Test
    fun DL1_logoTile_parsesAndHasNonEmptyGlyphBounds() {
        val nodes = parseLogoGlyphNodes()
        assertTrue(nodes.isNotEmpty())

        val transform = computeLogoTransform(nodes)
        val bounds = transform.bounds
        assertFalse(bounds.isEmpty)
        assertTrue(bounds.width > 0f && bounds.height > 0f)

        val transformedLeft = bounds.left * transform.scale + transform.translationX
        val transformedRight = bounds.right * transform.scale + transform.translationX
        val transformedTop = bounds.top * transform.scale + transform.translationY
        val transformedBottom = bounds.bottom * transform.scale + transform.translationY

        assertTrue(transformedLeft >= 0f && transformedRight <= DRIFT_LOGO_VIEWPORT_SIZE)
        assertTrue(transformedTop >= 0f && transformedBottom <= DRIFT_LOGO_VIEWPORT_SIZE)

        val center = DRIFT_LOGO_VIEWPORT_SIZE / 2f
        assertTrue(abs((transformedLeft + transformedRight) / 2f - center) < 0.01f)
        assertTrue(abs((transformedTop + transformedBottom) / 2f - center) < 0.01f)
        assertTrue(
            abs(
                (transformedRight - transformedLeft) -
                    DRIFT_LOGO_VIEWPORT_SIZE * DRIFT_LOGO_GLYPH_WIDTH_FRACTION,
            ) < 0.01f,
        )

        assertEquals(DRIFT_LOGO_VIEWPORT_SIZE, DriftLogoTile.viewportWidth)
        assertEquals(DRIFT_LOGO_VIEWPORT_SIZE, DriftLogoTile.viewportHeight)
    }
}
