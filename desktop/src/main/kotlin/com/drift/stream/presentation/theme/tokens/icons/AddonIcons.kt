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
object AddonIcons {
    val ArrowUpward: ImageVector =
        materialIcon(
            name = "Move up",
            pathData = "M4,12l1.41,1.41L11,7.83V20h2V7.83l5.58,5.59L20,12l-8,-8 -8,8z",
        )

    val ArrowDownward: ImageVector =
        materialIcon(
            name = "Move down",
            pathData = "M20,12l-1.41,-1.41L13,16.17V4h-2v12.17l-5.58,-5.59L4,12l8,8 8,-8z",
        )

    val Close: ImageVector =
        materialIcon(
            name = "Close",
            pathData =
                "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 " +
                    "5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z",
        )

    val MoreVert: ImageVector =
        materialIcon(
            name = "More options",
            pathData =
                "M12,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2z" +
                    "m0,2c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z" +
                    "m0,6c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z",
        )

    val Refresh: ImageVector =
        materialIcon(
            name = "Refresh",
            pathData =
                "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8" +
                    "s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08" +
                    "c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6" +
                    "c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z",
        )

    val Warning: ImageVector =
        materialIcon(
            name = "Warning",
            pathData = "M1,21h22L12,2 1,21zm12,-3h-2v-2h2v2zm0,-4h-2v-4h2v4z",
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
