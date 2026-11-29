package com.example.hisaab.ui.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.example.hisaab.ui.theme.RedFill
import com.example.hisaab.ui.theme.TealFill
import com.example.hisaab.ui.theme.TealTint
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.DisabledFill
import com.example.hisaab.ui.theme.Fill
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.Hairline
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.theme.Teal

val ScreenPadding = 16.dp

/** Space kept free at the bottom of a screen for the floating tab bar, so nothing ends up hidden behind it. */
val LocalBottomInset = compositionLocalOf { 0.dp }

private val Pill = CircleShape

/** The main action of a screen, in the accent colour. One or two per screen at most. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    ButtonBody(
        text, onClick, modifier.fillMaxWidth(), enabled, icon,
        if (enabled) Modifier.raised(Pill, 4.dp, TealFill) else Modifier.clip(Pill).background(DisabledFill),
        if (enabled) Color.White else Ink,
    )
}

/** Every other action: a raised neutral button. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) =
    ButtonBody(
        text, onClick, modifier.fillMaxWidth(), enabled, icon,
        if (enabled) Modifier.raised(Pill) else Modifier.clip(Pill).background(DisabledFill),
        if (enabled) Ink else InkMuted,
    )

/** Removing something ("Not mine", "Delete"): neutral button, red words, kept apart from the main action. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) =
    ButtonBody(text, onClick, modifier.fillMaxWidth(), true, icon, Modifier.raised(Pill), RedText)

/** The final confirmation of something that cannot be undone: solid red. */
@Composable
fun DangerFilledButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    ButtonBody(text, onClick, modifier.fillMaxWidth(), true, null, Modifier.raised(Pill, 4.dp, RedFill), Color.White)

/** A compact button that sits beside text, for "Fix", "Allow" or "Set". */
@Composable
fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true) =
    ButtonBody(
        text, onClick, modifier.widthIn(min = 72.dp), true, null,
        if (primary) Modifier.raised(Pill, 3.dp, TealFill) else Modifier.raised(Pill),
        if (primary) Color.White else Ink, height = 48.dp,
    )

@Composable
private fun ButtonBody(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    icon: ImageVector?,
    fill: Modifier,
    contentColor: Color,
    height: Dp = 54.dp,
) {
    Box(
        modifier = modifier
            .heightIn(min = height)
            .then(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = contentColor, textAlign = TextAlign.Center)
        }
    }
}

/** A round glass button holding one icon: back, settings, edit. */
@Composable
fun RoundButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Ink, size: Dp = 48.dp) {
    Box(
        modifier
            .size(size)
            .glass(CircleShape, 6.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.48f)) }
}

/** The title of a screen. With [onBack] it has a round back button; without, it is a large tab title. */
@Composable
fun HisaabTopBar(title: String, onBack: (() -> Unit)?, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .padding(horizontal = ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBack != null) RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
        Text(
            title,
            style = if (onBack == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing?.invoke()
    }
}

/** A screen with an optional [topBar] floating over a scrolling body with the standard side padding. */
@Composable
fun ScreenColumn(modifier: Modifier = Modifier, topBar: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    GlassScreen(modifier, topBar = { topBar?.invoke() }) { top ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding),
        ) {
            Spacer(Modifier.height((if (topBar == null) 0.dp else top) + 6.dp))
            content()
            Spacer(Modifier.height(16.dp + LocalBottomInset.current))
        }
    }
}

/** A raised card. Pass [onClick] to make the whole card a button. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .raised()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick) else Modifier),
    ) { CompositionLocalProvider(LocalOnPanel provides true) { content() } }
}

@Composable
fun RowDivider() = HorizontalDivider(color = Hairline, modifier = Modifier.padding(horizontal = 16.dp))

/** An icon on a sunk neutral tile. */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Ink, size: Dp = 42.dp, background: Color = Fill) {
    Box(modifier.size(size).clip(RoundedCornerShape(size / 3)).background(background), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.54f))
    }
}

/**
 * One line of a list card: icon, title, optional second line, and what is on the right. A row that opens something shows
 * a chevron; a row without one (and without a switch or button) cannot be tapped.
 */
@Composable
fun ListRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color = InkMuted,
    titleColor: Color = Ink,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 68.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = onClick != null) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(icon, tint = titleColor)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = subtitleColor)
        }
        if (trailing != null) trailing()
        else if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = InkMuted)
    }
}

/** A short note with an icon. */
@Composable
fun InfoBox(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Outlined.Info, tint: Color = InkMuted, background: Color = Fill) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
    }
}

enum class PillKind { Good, Warning, Danger, Neutral }

/** The state of a payment: an icon and a word, with no box around them. Colour is only an extra cue. */
@Composable
fun StatusLine(text: String, kind: PillKind, modifier: Modifier = Modifier) {
    val colour = when (kind) {
        PillKind.Good -> GreenText
        PillKind.Warning, PillKind.Danger -> Amber
        PillKind.Neutral -> InkMuted
    }
    val icon = when (kind) {
        PillKind.Good -> Icons.Outlined.CheckCircle
        PillKind.Warning -> Icons.Outlined.WarningAmber
        PillKind.Danger -> Icons.Outlined.ErrorOutline
        PillKind.Neutral -> Icons.Outlined.Info
    }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colour, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = colour)
    }
}

@Composable
fun HisaabSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, description: String, modifier: Modifier = Modifier) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.semantics { contentDescription = description },
        colors = SwitchDefaults.colors(
            checkedTrackColor = TealFill,
            checkedThumbColor = Color.White,
            checkedBorderColor = TealFill,
            uncheckedTrackColor = Fill,
            uncheckedThumbColor = InkMuted,
            uncheckedBorderColor = InkMuted,
        ),
    )
}

/** A row of choices where exactly one is picked, such as Month, 6 months, Year. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    @Composable
    fun Choice(i: Int, place: Modifier) {
        val on = i == selected
        Box(
            place
                .heightIn(min = 48.dp)
                .then(if (on) Modifier.raised(Pill, 4.dp, TealTint) else Modifier.clip(Pill))
                .selectable(selected = on, role = Role.Tab) { onSelect(i) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                options[i],
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                color = if (on) Teal else Ink,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = if (hugeText()) 16.dp else 0.dp),
            )
        }
    }
    // With very large text the choices cannot share one line, so they take their own width and wrap.
    if (hugeText()) {
        FlowRow(modifier.fillMaxWidth().frosted(RoundedCornerShape(28.dp), 4.dp).padding(4.dp).selectableGroup(), horizontalArrangement = Arrangement.SpaceEvenly) {
            options.indices.forEach { Choice(it, Modifier) }
        }
    } else {
        Row(modifier.fillMaxWidth().frosted(Pill, 4.dp).padding(4.dp).selectableGroup()) {
            options.indices.forEach { Choice(it, Modifier.weight(1f)) }
        }
    }
}

/** A text box: a sunk neutral area on a card, or a raised white one ([filled] false) on the page. */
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
    val shape = RoundedCornerShape(18.dp)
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
                    .heightIn(min = 54.dp)
                    .then(if (filled) Modifier.clip(shape).background(Fill) else Modifier.control(shape))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (leading != null) Icon(leading, contentDescription = null, tint = InkMuted, modifier = Modifier.size(22.dp))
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
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(start = 4.dp).semantics { heading() })
}

/** A section title with an optional link on the right, such as "See all". */
@Composable
fun SectionHeader(title: String, link: String? = null, onLink: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(title, Modifier.weight(1f))
        if (link != null) {
            Row(
                Modifier.heightIn(min = 48.dp).clip(Pill).clickable(role = Role.Button, onClick = onLink).padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(link, style = MaterialTheme.typography.labelLarge, color = Teal)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Teal, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** The payments Hisaab is unsure about: how many, the money not yet counted and one clear button. Home and Activity. */
@Composable
fun ToCheckCard(count: Int, amountMinor: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .raised(elevation = 6.dp)
            .clickable(role = Role.Button, onClickLabel = "Check them", onClick = onClick)
            .padding(14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(AmberTint), contentAlignment = Alignment.Center) {
            Text("$count", style = MaterialTheme.typography.titleLarge, color = Amber)
        }
        Column(Modifier.weight(1f)) {
            Text("To check", style = MaterialTheme.typography.titleMedium)
            Text("${formatMoney(amountMinor)} not counted", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Box(Modifier.heightIn(min = 44.dp).raised(Pill, 3.dp, TealFill).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Text("Check", style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}
