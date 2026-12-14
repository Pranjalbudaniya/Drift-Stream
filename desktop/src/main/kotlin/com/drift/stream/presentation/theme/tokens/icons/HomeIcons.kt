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

    val ExpandMore: ImageVector =
        materialIcon(
            name = "Expand",
            pathData = "M16.59,8.59L12,13.17 7.41,8.59 6,10l6,6 6,-6z",
        )

    val Star: ImageVector =
        materialIcon(
            name = "Rating",
            pathData =
                "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2" +
                    " 9.19,8.63 2,9.24l5.46,4.73L5.82,21z",
        )

    val Check: ImageVector =
        materialIcon(
            name = "Check",
            pathData = "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z",
        )

    val PlayArrow: ImageVector =
        materialIcon(
            name = "Play",
            pathData = "M8,5v14l11,-7z",
        )

    val Bookmark: ImageVector =
        materialIcon(
            name = "Bookmark",
            pathData = "M17,3H7c-1.1,0 -1.99,0.9 -1.99,2L5,21l7,-3 7,3V5c0,-1.1 -0.9,-2 -2,-2z",
        )

    val BookmarkBorder: ImageVector =
        materialIcon(
            name = "Bookmark add",
            pathData =
                "M17,3H7c-1.1,0 -1.99,0.9 -1.99,2L5,21l7,-3 7,3V5c0,-1.1 -0.9,-2 -2,-2z" +
                    "m0,15l-5,-2.18L7,18V5h10v13z",
        )

    val Add: ImageVector =
        materialIcon(
            name = "Add",
            pathData = "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
        )

    val Info: ImageVector =
        materialIcon(
            name = "Details",
            pathData =
                "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z" +
                    "m1,15h-2v-6h2v6zm0,-8h-2V7h2v2z",
        )

    val Delete: ImageVector =
        materialIcon(
            name = "Remove",
            pathData = "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z",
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
