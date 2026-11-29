package com.example.hisaab.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.example.hisaab.ui.components.ProvideBackdrop

// No dynamic (wallpaper-based) colour, so the few colours used keep their meaning.
private fun scheme() = (if (Appearance.dark) darkColorScheme() else lightColorScheme()).copy(
    primary = Teal,
    onPrimary = if (Appearance.dark) Color(0xFF06231F) else Surface,
    primaryContainer = TealTint,
    onPrimaryContainer = Teal,
    secondary = Ink,
    onSecondary = Surface,
    secondaryContainer = TealTint,
    onSecondaryContainer = Teal,
    tertiary = Amber,
    tertiaryContainer = AmberTint,
    onTertiaryContainer = Amber,
    background = ScreenBackground,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    surfaceVariant = Fill,
    onSurfaceVariant = InkMuted,
    surfaceContainer = Surface,
    surfaceContainerHigh = Surface,
    surfaceContainerHighest = Fill,
    surfaceContainerLow = Surface,
    outline = InkFaint,
    outlineVariant = Hairline,
    error = RedText,
)

@Composable
fun HisaabTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme(), typography = Typography) {
        // Words with no colour of their own are black on the light page and must not stay black on the dark one.
        CompositionLocalProvider(LocalContentColor provides if (Appearance.dark) Ink else Color.Black) { ProvideBackdrop(content) }
    }
}
