package com.example.hisaab.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// Colour is kept for a few things only: the accent for the main action and the current choice, amber for "needs you",
// red for removing or going over budget. Everything else is neutral and separated by shadow and texture.
// Every colour has a light and a dark value. The dark ones are lighter where they are used for words and icons, and
// stay deep where white words sit on them.

/** Whether the app is drawn dark. It follows the phone's own setting; MainActivity sets it before anything is drawn. */
object Appearance {
    var dark by mutableStateOf(false)
}

private fun pick(light: Long, dark: Long) = Color(if (Appearance.dark) dark else light)

/** The one accent, for words, icons, lines and bars: links, the selected tab. */
val Teal: Color get() = pick(0xFF066A64, 0xFF63D6C8)
val TealTint: Color get() = pick(0xFFDFF0EE, 0xFF1C4A4B)

/** The accent behind white words: the add button and main buttons. */
val TealFill: Color get() = pick(0xFF066A64, 0xFF0F766D)

/** Needs attention. Always with an icon or words, never colour alone. */
val Amber: Color get() = pick(0xFF8F5300, 0xFFF3BC6B)
val AmberTint: Color get() = pick(0xFFFCF0D9, 0xFF473519)

/** Over the budget, and removing things. Always with an icon or words. */
val OverBudgetRed: Color get() = pick(0xFFB3261E, 0xFFFF9F95)
val RedText: Color get() = pick(0xFFB3261E, 0xFFFF9F95)
val RedFill: Color get() = pick(0xFFB3261E, 0xFFB3261E)
val GreenText: Color get() = pick(0xFF1F6B45, 0xFF82D8A8)

val Ink: Color get() = pick(0xFF1B2430, 0xFFEDF0F7)
val InkMuted: Color get() = pick(0xFF545E6E, 0xFFBAC2D2)
val InkFaint: Color get() = pick(0xFF8A919D, 0xFF858EA0)

/** A sunk neutral area: text boxes, icon tiles, tracks. */
val Fill: Color get() = pick(0x101B2A44, 0x17FFFFFF)
val Hairline: Color get() = pick(0x171B2A44, 0x1CFFFFFF)
val TrackGrey: Color get() = pick(0x211B2A44, 0x29FFFFFF)
val DisabledFill: Color get() = pick(0xFFD5D9E0, 0xFF343B4C)

/** A list opened inside a card. */
val InnerPanel: Color get() = pick(0x8CFFFFFF, 0x12FFFFFF)

/** A month that can be picked. */
val MonthTile: Color get() = pick(0xBFFFFFFF, 0x1FFFFFFF)

/** The page behind the cards: a pale (or deep) wash from [PageTop] to [ScreenBackground], under the colours of the aurora. */
val PageTop: Color get() = pick(0xFFEAF1F8, 0xFF0E1822)
val ScreenBackground: Color get() = pick(0xFFE9EBF7, 0xFF131420)
val Surface: Color get() = pick(0xFFFFFFFF, 0xFF232837)
val ShadowTint: Color get() = pick(0xFF1B2A44, 0xFF000000)
