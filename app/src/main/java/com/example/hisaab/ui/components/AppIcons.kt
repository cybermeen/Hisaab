package com.example.hisaab.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Icons drawn to match the Figma where Material's set has no equivalent. Stroke style: 2dp, round. */
object AppIcons {
    /** The outlined wallet in the Hisaab logo: rounded body, a flap line and a clasp on the right. */
    val Wallet: ImageVector by lazy {
        ImageVector.Builder("Wallet", 24.dp, 24.dp, 24f, 24f).apply {
            outline {
                // body
                moveTo(6f, 4.5f); horizontalLineTo(18f)
                arcTo(2.5f, 2.5f, 0f, false, true, 20.5f, 7f)
                verticalLineTo(17f)
                arcTo(2.5f, 2.5f, 0f, false, true, 18f, 19.5f)
                horizontalLineTo(6f)
                arcTo(2.5f, 2.5f, 0f, false, true, 3.5f, 17f)
                verticalLineTo(7f)
                arcTo(2.5f, 2.5f, 0f, false, true, 6f, 4.5f)
                close()
            }
            outline {
                // flap
                moveTo(3.5f, 8.5f); horizontalLineTo(20.5f)
            }
            outline {
                // clasp
                moveTo(15f, 12.5f); horizontalLineTo(21f); verticalLineTo(15.5f); horizontalLineTo(15f)
                arcTo(1.5f, 1.5f, 0f, false, true, 13.5f, 14f)
                arcTo(1.5f, 1.5f, 0f, false, true, 15f, 12.5f)
                close()
            }
        }.build()
    }

    /** Bars with a rising trend line, used for Insights. */
    val Insights: ImageVector by lazy {
        ImageVector.Builder("Insights", 24.dp, 24.dp, 24f, 24f).apply {
            outline { moveTo(6f, 20f); verticalLineTo(14f) }
            outline { moveTo(10.5f, 20f); verticalLineTo(11f) }
            outline { moveTo(15f, 20f); verticalLineTo(13f) }
            outline { moveTo(19.5f, 20f); verticalLineTo(9f) }
            outline {
                moveTo(4f, 10f); lineTo(9f, 6.5f); lineTo(13f, 8.5f); lineTo(20f, 3.5f)
            }
            outline { moveTo(15.5f, 3.5f); horizontalLineTo(20f); verticalLineTo(8f) }
        }.build()
    }

    private fun ImageVector.Builder.outline(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }
}
