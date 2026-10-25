package com.example.hisaab.ui.components

import com.example.hisaab.ui.theme.BarDark
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.hisaab.data.capture.CaptureStatus
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.ButtonGlow
import com.example.hisaab.ui.theme.DisabledFill
import com.example.hisaab.ui.theme.FieldBorder
import com.example.hisaab.ui.theme.GreenSoft
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.RedSoft
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.theme.Teal

val ScreenPadding = 16.dp
private val ButtonShape = RoundedCornerShape(12.dp)

/** The main call to action: teal with a soft glow at the right edge, as in the Figma. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val fill = if (enabled) Modifier.background(Brush.horizontalGradient(0f to Teal, 0.82f to Teal, 1f to ButtonGlow)) else Modifier.background(DisabledFill)
    ButtonBody(text, onClick, modifier, enabled, icon, fill, if (enabled) Color.White else InkMuted)
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) =
    ButtonBody(text, onClick, modifier, enabled, icon, Modifier.background(PanelBlue), if (enabled) InkNavy.copy(alpha = 0.8f) else InkMuted.copy(alpha = 0.5f))

/** A quiet button with red text for "Not mine" style actions, kept apart from the confirming one (IR14). */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, soft: Boolean = false, icon: ImageVector? = null) =
    ButtonBody(text, onClick, modifier, true, icon, Modifier.background(if (soft) RedSoft else Color.White), RedText)

/** The final, destructive confirmation (for example "Delete all data"): solid red with white text. */
@Composable
fun DangerFilledButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    ButtonBody(text, onClick, modifier, true, null, Modifier.background(RedText), Color.White)

@Composable
private fun ButtonBody(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: ImageVector?,
    fill: Modifier,
    contentColor: Color,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(ButtonShape)
            .then(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = contentColor)
        }
    }
}

/** The dark-teal title bar from the v2 designs. Everything on it is white so it stays readable. */
@Composable
fun HisaabTopBar(title: String, onBack: (() -> Unit)?, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BarDark)
            .heightIn(min = 64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = Color.White, modifier = Modifier.weight(1f))
        if (trailing != null) Box(Modifier.padding(end = 12.dp)) { trailing() }
    }
}

/** A screen with an optional fixed [topBar] and a scrolling body with the standard side padding. */
@Composable
fun ScreenColumn(modifier: Modifier = Modifier, topBar: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize()) {
        topBar?.invoke()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding),
            content = {
                Spacer(Modifier.height(14.dp))
                content()
            },
        )
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, border: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .then(if (border) Modifier.border(BorderStroke(1.dp, FieldBorder), RoundedCornerShape(16.dp)) else Modifier),
        content = content,
    )
}

/** A grey-blue note with an icon, used for explanations and hints. */
@Composable
fun InfoBox(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Outlined.Info, tint: Color = InkMuted, background: Color = PanelBlue) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    }
}

enum class PillKind { Good, Warning, Danger, Neutral }

/** A small status label. Colour always comes with an icon and a word, never alone (accessibility). */
@Composable
fun StatusPill(text: String, kind: PillKind, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val (background, content) = when (kind) {
        PillKind.Good -> GreenSoft to GreenText
        PillKind.Warning -> AmberTint to Amber
        PillKind.Danger -> RedSoft to RedText
        PillKind.Neutral -> Color.White to InkMuted
    }
    val glyph = icon ?: when (kind) {
        PillKind.Good -> Icons.Outlined.CheckCircle
        PillKind.Warning -> Icons.Outlined.WarningAmber
        PillKind.Danger -> Icons.Outlined.ErrorOutline
        PillKind.Neutral -> Icons.Outlined.Info
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .then(if (kind == PillKind.Neutral) Modifier.border(BorderStroke(1.dp, FieldBorder), RoundedCornerShape(20.dp)) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(glyph, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = content)
    }
}

/** The capture status chip (IR1), shared by Home and other screens. */
@Composable
fun CaptureStatusChip(status: CaptureStatus, text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val kind = if (status == CaptureStatus.ACTIVE) PillKind.Good else PillKind.Warning
    val clickable = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    StatusPill(text, kind, modifier = modifier.then(clickable).semantics { contentDescription = "Capture status: $text" })
}

@Composable
fun HisaabSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, description: String, modifier: Modifier = Modifier) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.semantics { contentDescription = description },
        colors = SwitchDefaults.colors(
            checkedTrackColor = Teal,
            checkedThumbColor = Color.White,
            checkedBorderColor = Teal,
            uncheckedTrackColor = PanelBlue,
            uncheckedThumbColor = InkNavy,
            uncheckedBorderColor = FieldBorder,
        ),
    )
}

/** A filled grey-blue text field as drawn in the Figma. */
@Composable
fun HisaabTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leading: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    filled: Boolean = true,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(Teal),
        modifier = modifier,
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(shape)
                    .background(if (filled) PanelBlue else Color.White)
                    .border(BorderStroke(1.dp, FieldBorder), shape)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (leading != null) Icon(leading, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = textStyle, color = InkMuted)
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier)
}
