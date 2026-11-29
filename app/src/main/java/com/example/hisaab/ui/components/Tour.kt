package com.example.hisaab.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal

/** Where the things the first-time tips point at are on screen. */
class TourState {
    val targets = mutableStateMapOf<String, Rect>()
}

val LocalTour = staticCompositionLocalOf { TourState() }

/** One tip: what it points at and the few words shown beside it. */
data class TourStep(val target: String, val title: String, val text: String)

val homeTour = listOf(
    TourStep("add", "Add", "Type or speak an expense."),
    TourStep("check", "To check", "Payments waiting for your OK."),
    TourStep("activity", "Activity", "All payments and search."),
    TourStep("insights", "Insights", "Your spending over time."),
    TourStep("settings", "Settings", "Banks, privacy and more."),
)

/** Marks this element as something a tip can point at. */
@Composable
fun Modifier.tourTarget(key: String): Modifier {
    val tour = LocalTour.current
    return onGloballyPositioned { tour.targets[key] = it.boundsInRoot() }
}

/**
 * The first-time tips: the screen dims, one real button stays lit with a short line beside it. Skip ends it at once;
 * tapping anywhere else moves on. Only the steps whose button is on screen are shown.
 */
@Composable
fun TourOverlay(steps: List<TourStep>, onDone: () -> Unit) {
    val tour = LocalTour.current
    var index by remember { mutableIntStateOf(0) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shown = steps.filter { tour.targets[it.target] != null }
    if (shown.isEmpty()) return
    val step = shown[index.coerceAtMost(shown.lastIndex)]
    val last = index >= shown.lastIndex
    fun next() { if (last) onDone() else index++ }
    BackHandler { onDone() }

    val target = tour.targets.getValue(step.target).translate(-origin.x, -origin.y)
    val lit by animateRectAsState(target, tween(300), label = "spot")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "ring")

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(shown.size, index) { detectTapGestures { next() } },
    ) {
        val density = LocalDensity.current
        val height = constraints.maxHeight
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color(0xB3101620))
            val pad = 6.dp.toPx()
            val hole = lit.inflate(pad)
            val corner = CornerRadius(minOf(hole.height / 2, 28.dp.toPx()))
            drawRoundRect(Color.Transparent, hole.topLeft, hole.size, corner, blendMode = BlendMode.Clear)
            val ring = hole.inflate(pulse * 5.dp.toPx())
            drawRoundRect(Color.White.copy(alpha = 0.9f - pulse * 0.5f), ring.topLeft, ring.size, CornerRadius(corner.x + pulse * 5.dp.toPx()), style = Stroke(2.dp.toPx()))
        }
        // The words go below a button in the top half of the screen and above one in the bottom half.
        val below = target.center.y < height / 2
        var cardHeight by remember { mutableIntStateOf(0) }
        val gap = with(density) { 24.dp.roundToPx() }
        val y = if (below) target.bottom.toInt() + gap else (target.top.toInt() - gap - cardHeight).coerceAtLeast(0)
        Column(
            Modifier
                .offset { IntOffset(0, y) }
                .padding(horizontal = 24.dp)
                .onGloballyPositioned { cardHeight = it.size.height }
                .fillMaxWidth()
                .raised(elevation = 10.dp)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(step.title, style = MaterialTheme.typography.titleLarge, color = Ink)
            Text(step.text, style = MaterialTheme.typography.bodyLarge, color = Ink)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                Text("${index + 1} of ${shown.size}", style = MaterialTheme.typography.labelMedium, color = InkMuted, modifier = Modifier.weight(1f))
                if (!last) TextButton(onClick = onDone) { Text("Skip", color = InkMuted) }
                TextButton(onClick = ::next) { Text(if (last) "Done" else "Next", style = MaterialTheme.typography.labelLarge, color = Teal) }
            }
        }
    }
}

/** The gear at the top of every tab. */
@Composable
fun SettingsButton(onClick: () -> Unit) = RoundButton(Icons.Outlined.Settings, "Settings", onClick, Modifier.tourTarget("settings"), size = 60.dp)
