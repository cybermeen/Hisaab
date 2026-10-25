package com.example.hisaab.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val HeroTeal = Color(0xFF1B9484)
private val HeroBlue = Color(0xFF2F73C4)
private val HeroBerry = Color(0xFF9B4580)
private val HeroShade = Color(0xFF3A1C5A)
private val HeroShadow = Color(0xFF1D4F6E)

/**
 * The finish for the big cards (Total spent, transaction hero, budget hero): teal at the top-left through blue
 * to berry at the bottom-right, a soft light sheen, and a darker diagonal curve at the bottom-right that makes
 * it look like glass. Text on it is always white.
 */
fun Modifier.heroGradient(corner: Dp = 24.dp): Modifier = drawBehind {
    drawRect(
        Brush.linearGradient(
            0f to HeroTeal, 0.5f to HeroBlue, 1f to HeroBerry,
            start = Offset(0f, 0f),
            end = Offset(size.width, size.height),
        )
    )
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent), endY = size.height * 0.35f))
    drawRect(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
            start = Offset(size.width, 0f),
            end = Offset(size.width * 0.45f, size.height * 0.7f),
        )
    )
    // The darker diagonal shading at the bottom-right.
    val shade = Path().apply {
        moveTo(size.width, size.height * 0.36f)
        quadraticTo(size.width * 0.95f, size.height * 0.92f, size.width * 0.62f, size.height)
        lineTo(size.width, size.height)
        close()
    }
    drawPath(shade, Brush.linearGradient(listOf(Color.Transparent, HeroShade.copy(alpha = 0.40f)), start = Offset(size.width * 0.7f, size.height * 0.4f), end = Offset(size.width, size.height)))
    drawPath(
        Path().apply {
            moveTo(size.width, size.height * 0.36f)
            quadraticTo(size.width * 0.95f, size.height * 0.92f, size.width * 0.62f, size.height)
        },
        Color.White.copy(alpha = 0.16f),
        style = Stroke(width = 1.5.dp.toPx()),
    )
    val inset = 0.5.dp.toPx()
    drawRoundRect(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.30f)),
            start = Offset(0f, 0f),
            end = Offset(size.width, size.height),
        ),
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2, size.height - inset * 2),
        cornerRadius = CornerRadius(corner.toPx()),
        style = Stroke(width = 1.dp.toPx()),
    )
}

/** A gradient card with the standard shadow and padding. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, corner: Dp = 24.dp, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(corner)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(12.dp, shape, ambientColor = HeroShadow, spotColor = HeroShadow)
            .clip(shape)
            .heroGradient(corner)
            .padding(padding),
        content = content,
    )
}
