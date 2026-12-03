package com.drift.stream.presentation.navigation

import com.drift.stream.domain.settings.NavLayout

enum class NavPlacement {
    LEFT,
    TOP,
    LEFT_RAIL,
}

data class ShellSpec(
    val placement: NavPlacement,
    val labelsAlwaysVisible: Boolean,
    val labelBelowIconOnHover: Boolean,
    val destinations: List<Destination>,
)

fun shellSpec(layout: NavLayout): ShellSpec =
    when (layout) {
        NavLayout.SIDEBAR -> {
            ShellSpec(
                placement = NavPlacement.LEFT,
                labelsAlwaysVisible = true,
                labelBelowIconOnHover = false,
                destinations = Destination.entries,
            )
        }

        NavLayout.TOP_BAR -> {
            ShellSpec(
                placement = NavPlacement.TOP,
                labelsAlwaysVisible = true,
                labelBelowIconOnHover = false,
                destinations = Destination.entries,
            )
        }

        NavLayout.ICON_RAIL -> {
            ShellSpec(
                placement = NavPlacement.LEFT_RAIL,
                labelsAlwaysVisible = false,
                labelBelowIconOnHover = true,
                destinations = Destination.entries,
            )
        }
    }
