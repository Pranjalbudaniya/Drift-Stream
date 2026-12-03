package com.drift.stream.presentation.navigation

import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.NavLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShellSpecTest {
    @Test
    fun NL1_everyLayout_listsSixDestinationsInOrder() {
        val expectedOrder =
            listOf(
                Destination.HOME,
                Destination.DISCOVER,
                Destination.LIBRARY,
                Destination.DOWNLOADS,
                Destination.ADDONS,
                Destination.SETTINGS,
            )
        for (layout in NavLayout.entries) {
            assertEquals(expectedOrder, shellSpec(layout).destinations)
        }
    }

    @Test
    fun NL2_defaultSettings_useSidebar() {
        val defaultSettings = AppSettings()
        assertEquals(NavLayout.SIDEBAR, defaultSettings.navLayout)
        val spec = shellSpec(defaultSettings.navLayout)
        assertEquals(NavPlacement.LEFT, spec.placement)
        assertTrue(spec.labelsAlwaysVisible)
    }

    @Test
    fun NL3_iconRail_showsLabelBelowIconOnHoverOnly_otherLayoutsAlwaysShowLabels() {
        val railSpec = shellSpec(NavLayout.ICON_RAIL)
        assertEquals(NavPlacement.LEFT_RAIL, railSpec.placement)
        assertFalse(railSpec.labelsAlwaysVisible)
        assertTrue(railSpec.labelBelowIconOnHover)

        for (layout in listOf(NavLayout.SIDEBAR, NavLayout.TOP_BAR)) {
            val spec = shellSpec(layout)
            assertTrue(spec.labelsAlwaysVisible)
            assertFalse(spec.labelBelowIconOnHover)
        }
    }
}
