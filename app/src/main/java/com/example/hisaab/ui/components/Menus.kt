package com.example.hisaab.ui.components

import com.example.hisaab.ui.theme.TealFill
import com.example.hisaab.ui.theme.Appearance
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.example.hisaab.ui.theme.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint

/**
 * The glass of a menu or a picker: the same rounded, lit edge as a card, but nearly opaque and with a deeper shadow, so
 * it stands out clearly from the page under it.
 */
@Composable
private fun Modifier.pane(shape: Shape): Modifier = frosted(
    shape, 5.dp,
    Brush.linearGradient(
        if (Appearance.dark) listOf(Color(0xF5223039), Color(0xF5272A3F), Color(0xF5302738))
        else listOf(Color(0xEBF1FBF8), Color(0xE8F1F1FF), Color(0xEBFDF1F7)),
    ),
    shadow = 0.28f,
)

/** Room around a menu for its shadow. */
private val ShadowRoom = 16.dp

/** A menu that opens under the control that holds it, and always keeps clear of the sides of the screen. */
@Composable
fun GlassMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (!expanded) return
    val density = LocalDensity.current
    val position = remember(density) { MenuPosition(with(density) { 16.dp.roundToPx() }, with(density) { ShadowRoom.roundToPx() }) }
    val tallest = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    Popup(popupPositionProvider = position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        OnPane {
            Column(
                Modifier
                    .padding(ShadowRoom)
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 208.dp, max = 300.dp)
                    .heightIn(max = tallest)
                    .pane(RoundedCornerShape(24.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content,
            )
        }
    }
}

/** Places a menu below its control (above when there is no room), lined up with the control's left or right side. */
private class MenuPosition(private val edge: Int, private val room: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        // The popup is the menu plus [room] on every side for its shadow. The menu itself keeps [edge] from the sides.
        val leftMost = edge - room
        val rightMost = (windowSize.width - popupContentSize.width - edge + room).coerceAtLeast(leftMost)
        var x = anchorBounds.left - room
        if (x > rightMost) x = anchorBounds.right - popupContentSize.width + room
        val below = anchorBounds.bottom - room / 2
        val above = anchorBounds.top - popupContentSize.height + room / 2
        val y = when {
            below + popupContentSize.height <= windowSize.height -> below
            above >= 0 -> above
            else -> (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        }
        return IntOffset(x.coerceIn(leftMost, rightMost), y)
    }
}

/** One choice in a [GlassMenu]. The one in use is tinted and ticked. */
@Composable
fun GlassMenuItem(text: String, onClick: () -> Unit, icon: ImageVector? = null, selected: Boolean = false) {
    val colour = if (selected) Teal else Ink
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (selected) TealTint else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = colour, modifier = Modifier.padding(end = 14.dp).size(22.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else null,
            color = colour,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = Teal, modifier = Modifier.padding(start = 12.dp).size(20.dp))
    }
}

/** A picker in the middle of the screen, in the same glass as the menus. */
@Composable
fun GlassDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        OnPane {
            Column(
                Modifier
                    .padding(4.dp)
                    .fillMaxWidth()
                    .pane(RoundedCornerShape(32.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun OnPane(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalGlass provides null, LocalOnPanel provides true, content = content)

/** A small rounded button for one of many short choices, such as a shop's name or a category. */
@Composable
fun ChoiceChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, selected: Boolean = false, action: String? = null) {
    val colour = if (selected) Color.White else Ink
    Row(
        modifier
            .heightIn(min = 48.dp)
            .raised(CircleShape, 3.dp, if (selected) TealFill else Surface)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = colour, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else null, color = colour)
    }
}
