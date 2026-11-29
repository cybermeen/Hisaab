package com.example.hisaab.ui.theme

import com.example.hisaab.ui.components.ProvideBackdrop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// A light theme only, and no dynamic (wallpaper-based) colour, so the few colours used keep their meaning.
private val LightColorScheme = lightColorScheme(
    primary = Teal,
    onPrimary = Surface,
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
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = { ProvideBackdrop(content) }
    )
}
