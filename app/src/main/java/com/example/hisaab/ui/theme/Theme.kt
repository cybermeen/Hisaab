package com.example.hisaab.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// The Figma designs only specify a light theme, so there is no dark scheme
// and no dynamic (wallpaper-based) colour.
private val LightColorScheme = lightColorScheme(
    primary = Teal,
    onPrimary = Surface,
    primaryContainer = TealTint,
    onPrimaryContainer = Teal,
    secondary = Berry,
    onSecondary = Surface,
    secondaryContainer = BerryTint,
    onSecondaryContainer = Berry,
    tertiary = Amber,
    tertiaryContainer = AmberTint,
    onTertiaryContainer = Amber,
    background = ScreenBackground,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    onSurfaceVariant = InkMuted,
    outline = InkFaint,
    outlineVariant = Outline,
    error = Berry,
)

@Composable
fun HisaabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
