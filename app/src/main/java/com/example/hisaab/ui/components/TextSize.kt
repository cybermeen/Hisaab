package com.example.hisaab.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

/** True when the phone's text is set so large that things placed side by side no longer fit. */
@Composable
fun hugeText(): Boolean = LocalDensity.current.fontScale >= 1.5f
