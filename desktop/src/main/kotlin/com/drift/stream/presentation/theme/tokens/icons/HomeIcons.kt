package com.drift.stream.presentation.theme.tokens.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val VIEWPORT_SIZE = 24f

/**
 * Vector path data derived from Apache-2.0 Material Icons (24dp viewport).
 */
object HomeIcons {
    val ChevronLeft: ImageVector =
        materialIcon(
            name = "Previous",
            pathData = "M15.41,7.41L14,6l-6,6 6,6 1.41,-1.41L10.83,12z",
        )

    val ChevronRight: ImageVector =
        materialIcon(
            name = "Next",
            pathData = "M10,6L8.59,7.41 13.17,12l-4.58,4.59L10,18l6,-6z",
        )

    val Star: ImageVector =
        materialIcon(
            name = "Rating",
            pathData =
                "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2" +
                    " 9.19,8.63 2,9.24l5.46,4.73L5.82,21z",
        )

    private fun materialIcon(
        name: String,
        pathData: String,
    ): ImageVector =
        ImageVector
            .Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = VIEWPORT_SIZE,
                viewportHeight = VIEWPORT_SIZE,
            ).addPath(
                pathData = addPathNodes(pathData),
                fill = SolidColor(Color.Black),
            ).build()
}
