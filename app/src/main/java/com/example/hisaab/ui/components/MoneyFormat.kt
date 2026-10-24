package com.example.hisaab.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.example.hisaab.util.Money

/** The "Always show paisa" setting, available to every screen so amounts are formatted the same way. */
val LocalShowPaisa = compositionLocalOf { true }

@Composable
fun formatMoney(minor: Long): String = Money.format(minor, LocalShowPaisa.current)
