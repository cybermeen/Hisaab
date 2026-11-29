package com.example.hisaab.ui.components

import com.example.hisaab.ui.theme.Appearance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.theme.ScreenBackground
import com.example.hisaab.ui.theme.ShadowTint
import com.example.hisaab.ui.theme.Surface
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt

// After Apple's Liquid Glass: panels are see-through and frosted, with light gathered softly inside their edges and a
// wide, faint shadow, so they read as rounded drops of glass and not as outlined boxes. Cards frost the background picture; controls that float over a scrolling page blur the page.

val CardShape = RoundedCornerShape(26.dp)

/** How much white lies over frosted glass: enough to keep grey text readable, little enough to see through. */
val PanelTint: Color get() = Color.White.copy(alpha = if (Appearance.dark) 0.075f else 0.24f)

/** How strong the light on the glass is. On a dark page the same light would glare, so only a little of it is kept. */
private val Light: Float get() = if (Appearance.dark) 0.2f else 1f

/** True inside a glass card, where a button needs more white than the card to stand out. */
val LocalOnPanel = compositionLocalOf { false }

private fun DrawScope.drawBackdrop(image: ImageBitmap, origin: Offset, window: IntSize) {
    drawImage(
        image,
        dstOffset = IntOffset(-origin.x.roundToInt(), -origin.y.roundToInt()),
        dstSize = window,
        filterQuality = FilterQuality.Low,
    )
}

/**
 * The page behind everything. The picture is laid out on the whole window, so every part that draws it lines up,
 * wherever it sits.
 */
@Composable
fun Modifier.pageTexture(): Modifier {
    val backdrop = LocalBackdrop.current ?: return background(ScreenBackground)
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInWindow() }.drawWithContent {
        drawContext.canvas.save()
        drawContext.canvas.clipRect(0f, 0f, size.width, size.height)
        drawBackdrop(backdrop.sharp, origin, backdrop.window)
        drawContext.canvas.restore()
        drawContent()
    }
}

/** A pane of frosted glass showing the background through [tint]. */
@Composable
fun Modifier.frosted(shape: Shape = CardShape, elevation: Dp = 8.dp, tint: Brush = SolidColor(PanelTint), shadow: Float = SHADOW): Modifier {
    val backdrop = LocalBackdrop.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    return glassShadow(shape, elevation, shadow)
        .clip(shape)
        .onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithCache {
            val sheen = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.16f * Light), 0.5f to Color.Transparent, 1f to Color.White.copy(alpha = 0.06f * Light))
            onDrawBehind {
                if (backdrop == null) drawRect(Surface) else drawBackdrop(backdrop.frosted, origin, backdrop.window)
                drawRect(tint)
                drawRect(sheen)
            }
        }
        .glassRim(shape)
}

/** A card or button of the page. [fill] other than white gives tinted glass, for the accent and the selected choice. */
@Composable
fun Modifier.raised(shape: Shape = CardShape, elevation: Dp = 8.dp, fill: Color = Surface): Modifier {
    val tint = when {
        fill != Surface -> fill.copy(alpha = 0.9f)
        LocalOnPanel.current -> Color.White.copy(alpha = if (Appearance.dark) 0.12f else 0.52f)
        else -> PanelTint
    }
    return frosted(shape, elevation, SolidColor(tint))
}

/**
 * What the floating glass blurs. It is set only for controls that float over a page, never for anything inside the page,
 * because a piece of glass cannot blur a picture that it is part of.
 */
val LocalGlass = compositionLocalOf<HazeState?> { null }

/**
 * Marks a page that glass can blur. The page is redrawn whenever something in it scrolls: without that, Android 11 and
 * older keep showing an old picture behind the glass.
 */
@Composable
fun Modifier.glassSource(state: HazeState): Modifier {
    var scrolls by remember { mutableIntStateOf(0) }
    val watch = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                scrolls++
                return Offset.Zero
            }
        }
    }
    // Reading the count while drawing is what makes the page draw again.
    return nestedScroll(watch).hazeSource(state).drawBehind { scrolls }
}

/** What lies over the blurred page under a floating control: white by day, a deep blue-grey by night. */
val GlassTint: Color get() = if (Appearance.dark) Color(0x80262D40) else Color.White.copy(alpha = 0.24f)

/** A floating control (tab bar, round buttons, search and filters): the page behind shows through, blurred. */
@Composable
fun Modifier.glass(shape: Shape, elevation: Dp = 12.dp, tint: Color = GlassTint): Modifier {
    val page = LocalGlass.current
        ?: return frosted(shape, elevation, SolidColor(if (tint == GlassTint) PanelTint else tint))
    return glassShadow(shape, elevation)
        .clip(shape)
        .hazeEffect(page) {
            // Also on Android 11 and older, where blurring is off unless asked for.
            blurEnabled = true
            blurRadius = 14.dp
            backgroundColor = ScreenBackground
            tints = listOf(HazeTint(tint))
            noiseFactor = 0.03f
        }
        .drawBehind { drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.24f * Light), 0.5f to Color.Transparent, 1f to Color.White.copy(alpha = 0.06f * Light))) }
        .glassRim(shape)
}

/** A control that floats over a page when there is one to blur, and otherwise sits on it. */
@Composable
fun Modifier.control(shape: Shape, elevation: Dp = 4.dp, fill: Color = Surface): Modifier =
    if (LocalGlass.current == null) raised(shape, elevation, fill)
    else glass(shape, elevation * 2, if (fill == Surface) GlassTint else fill.copy(alpha = 0.72f))

/** A soft shadow around the shape only; an ordinary shadow would show through the glass and dirty it. */
private fun Modifier.glassShadow(shape: Shape, elevation: Dp, strength: Float = SHADOW): Modifier = drawBehind {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
    clipPath(path, ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            val paint = Paint()
            paint.asFrameworkPaint().apply {
                color = android.graphics.Color.WHITE
                // A shadow has to be darker to show on a dark page.
                val depth = if (Appearance.dark) (strength * 2.8f).coerceAtMost(1f) else strength
                setShadowLayer(elevation.toPx() * 2.8f, 0f, elevation.toPx() * 0.9f, ShadowTint.copy(alpha = depth).toArgb())
            }
            canvas.drawPath(path, paint)
        }
    }
}

/**
 * The rounded edge of a drop of glass: light gathered inside it, mostly at the top and bottom, fading smoothly towards
 * the middle, and a hair of brightness on the edge itself.
 */
private fun Modifier.glassRim(shape: Shape): Modifier = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val glow = Brush.verticalGradient(0f to Color.White, 0.25f to Color.White.copy(alpha = 0.4f), 0.7f to Color.White.copy(alpha = 0.3f), 1f to Color.White)
    val edge = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.8f),
        0.3f to Color.White.copy(alpha = 0.25f),
        0.7f to Color.White.copy(alpha = 0.2f),
        1f to Color.White.copy(alpha = 0.65f),
    )
    // Many faint strokes of growing width add up to a smooth fade. Half of each shows, as they are clipped to the shape.
    val widest = 26.dp.toPx().coerceAtMost(size.minDimension * 0.6f)
    val fade = List(GLOW_STEPS) { Stroke(widest * (it + 1) / GLOW_STEPS) }
    val hair = Stroke(1.8.dp.toPx())
    // Where the light catches: the same soft glow, stronger around two points, one near the top left and one near the
    // bottom right.
    val reach = (size.height * 0.9f).coerceAtLeast(28.dp.toPx()).coerceAtMost(size.width * 0.6f)
    val shine = listOf(Offset(size.width * 0.18f, 0f), Offset(size.width * 0.84f, size.height)).map { point ->
        Brush.radialGradient(0f to Color.White, 0.45f to Color.White.copy(alpha = 0.5f), 1f to Color.Transparent, center = point, radius = reach)
    }
    val shineFade = fade.filterIndexed { i, _ -> i % 2 == 0 }
    val glint = Stroke(3.2.dp.toPx())
    onDrawWithContent {
        drawContent()
        clipPath(path) {
            fade.forEach { drawPath(path, glow, alpha = 0.042f * Light, style = it) }
            // The hair of light on the edge is what outlines a card in the dark, so more of it is kept.
            drawPath(path, edge, alpha = if (Appearance.dark) 0.28f else 1f, style = hair)
            shine.forEach { light ->
                shineFade.forEach { drawPath(path, light, alpha = 0.13f * Light, style = it) }
                drawPath(path, light, alpha = 0.85f * Light, style = glint)
            }
        }
    }
}

private const val GLOW_STEPS = 12

/** How dark the shadow under a card is. */
private const val SHADOW = 0.12f

/**
 * A screen whose title and controls float over the page, which scrolls underneath them and fades out at the top edge.
 * [content] is given the height of [topBar], to leave as room before its first item.
 */
@Composable
fun GlassScreen(modifier: Modifier = Modifier, topBar: @Composable () -> Unit, content: @Composable (top: Dp) -> Unit) {
    val page = rememberHazeState()
    val density = LocalDensity.current
    var barHeight by remember { mutableIntStateOf(with(density) { 68.dp.roundToPx() }) }
    Box(modifier.fillMaxSize()) {
        // The background is part of the page the glass blurs, not only something behind it.
        Box(Modifier.fillMaxSize().glassSource(page).pageTexture()) {
            CompositionLocalProvider(LocalGlass provides null) { content(with(density) { barHeight.toDp() }) }
        }
        ScrollEdge(with(density) { barHeight.toDp() })
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { barHeight = it.height }) {
            CompositionLocalProvider(LocalGlass provides page) { topBar() }
        }
    }
}

/**
 * Keeps the title readable: the page is hidden behind it and fades back in just below, under the other controls. It is
 * the page's own background faded out downwards, so no band of a different colour shows.
 */
@Composable
private fun ScrollEdge(height: Dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height + 14.dp)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Solid behind the title row, then fading out.
                val solid = (64.dp.toPx() / size.height).coerceAtMost(0.8f)
                val fade = Brush.verticalGradient(
                    0f to Color.Black, solid * 0.85f to Color.Black, solid to Color.Black.copy(alpha = 0.97f), 1f to Color.Transparent,
                )
                drawRect(fade, blendMode = BlendMode.DstIn)
            }
            .pageTexture(),
    )
}
