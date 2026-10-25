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
    val Insights: ImageVector by lazy {
        ImageVector.Builder("Insights", 24.dp, 24.dp, 24f, 24f).apply {
            outline { moveTo(6f, 20f); verticalLineTo(15f) }
            outline { moveTo(10.5f, 20f); verticalLineTo(12.5f) }
            outline { moveTo(15f, 20f); verticalLineTo(14f) }
            outline { moveTo(19.5f, 20f); verticalLineTo(12f) }
            outline { moveTo(4f, 10f); lineTo(8.5f, 6.5f); lineTo(12.5f, 8.5f); lineTo(18.5f, 4f) }
            outline { moveTo(14.5f, 4f); horizontalLineTo(18.5f); verticalLineTo(8f) }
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
