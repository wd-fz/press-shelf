// SPDX-License-Identifier: GPL-3.0-only
// Adapted for PressShelf on 2026-12-22 from KernelSU Manager, dc48a9d7.
// See licenses/KernelSU.txt for source paths, credits and changes.

package org.wd_fz.pressshelf.ui.theme

import androidx.compose.runtime.Composable
import org.wd_fz.pressshelf.ui.LocalShelf
import org.wd_fz.pressshelf.ui.LocalBackMotion

@Composable
internal fun ColorPaletteScreen() {
    val shelf = LocalShelf.current
    val uiState = shelf.theme
    val settings = uiState.appSettings()
    val state = ColorPaletteUiState(
        uiState = uiState,
        currentColorMode = settings.colorMode,
        currentPaletteStyle = settings.paletteStyle,
        currentColorSpec = settings.colorSpec.effectiveFor(settings.paletteStyle),
    )
    val actions = ColorPaletteScreenActions(
        onBack = LocalBackMotion.current::back,
        onSetThemeMode = { shelf.updateTheme { withThemeMode(it) } },
        onSetMiuixMonet = { shelf.updateTheme { withMiuixMonet(it) } },
        onSetMiuixPureBlack = { shelf.updateTheme { copy(miuixPureBlack = it) } },
        onSetKeyColor = { shelf.updateTheme { copy(keyColor = it) } },
        onSetColorStyle = { shelf.updateTheme { copy(colorStyle = it) } },
        onSetColorSpec = { shelf.updateTheme { copy(colorSpec = it) } },
        onSetEnableBlur = { shelf.updateTheme { copy(enableBlur = it) } },
        onSetEnableFloatingBottomBar = { shelf.updateTheme { copy(enableFloatingBottomBar = it) } },
        onSetEnableNavigationBadge = { shelf.updateTheme { copy(enableNavigationBadge = it) } },
        onSetEnablePredictiveBack = { shelf.updateTheme { copy(enablePredictiveBack = it) } },
        onSetEnableSwipeDismiss = { shelf.updateTheme { copy(enableSwipeDismiss = it) } },
        onSetPagerInterceptionMode = { shelf.updateTheme { copy(pagerInterceptionMode = it) } },
        onSetPageScale = { shelf.updateTheme { copy(pageScale = it) } },
        onSetPreviewMaxLines = { shelf.updateTheme { copy(previewMaxLines = it) } },
    )
    ColorPaletteScreenMiuix(state, actions)
}
