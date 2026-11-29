package com.example.hisaab.ui.theme

import androidx.compose.ui.graphics.Color

// Colour is kept for a few things only: the accent for the main action and the current choice, amber for "needs you",
// red for removing or going over budget. Everything else is neutral and separated by shadow and texture.

/** The one accent: the add button, main buttons, the selected tab and links. */
val Teal = Color(0xFF066A64)
val TealTint = Color(0xFFDFF0EE)

/** Needs attention. Always with an icon or words, never colour alone. */
val Amber = Color(0xFF8F5300)
val AmberTint = Color(0xFFFCF0D9)

/** Over the budget, and removing things. Always with an icon or words. */
val OverBudgetRed = Color(0xFFB3261E)
val RedText = Color(0xFFB3261E)
val GreenText = Color(0xFF1F6B45)

val Ink = Color(0xFF1B2430)
val InkMuted = Color(0xFF545E6E)
val InkFaint = Color(0xFF8A919D)

/** A sunk neutral area: text boxes, icon tiles, tracks. */
val Fill = Color(0x101B2A44)
val Hairline = Color(0x171B2A44)
val TrackGrey = Color(0x211B2A44)
val DisabledFill = Color(0xFFD5D9E0)

/** The page behind the cards: a pale wash from [PageTop] to [ScreenBackground], under the colours of the aurora. */
val PageTop = Color(0xFFEAF1F8)
val ScreenBackground = Color(0xFFE9EBF7)
val Surface = Color(0xFFFFFFFF)
val ShadowTint = Color(0xFF1B2A44)
