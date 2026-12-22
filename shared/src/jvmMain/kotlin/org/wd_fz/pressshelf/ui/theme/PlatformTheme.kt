package org.wd_fz.pressshelf.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
internal actual fun systemSeedColor(dark: Boolean): Color = Color(0xFF096653)

@Composable
internal actual fun ApplySystemBarTheme(dark: Boolean) = Unit

internal actual val supportsPredictiveBack: Boolean = false
