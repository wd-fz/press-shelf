// SPDX-License-Identifier: GPL-3.0-only
// Adapted for PressShelf on 2026-12-22 from KernelSU Manager, dc48a9d7.
// See licenses/KernelSU.txt for source paths, credits and changes.

package org.wd_fz.pressshelf.ui.theme

import androidx.compose.runtime.Immutable
import com.materialkolor.dynamiccolor.ColorSpec
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class SettingsUiState(
    val themeMode: Int = 0,
    val miuixPureBlack: Boolean = false,
    val keyColor: Int = 0,
    val colorStyle: String = PaletteStyle.TonalSpot.name,
    val colorSpec: String = ColorSpec.SpecVersion.SPEC_2025.name,
    val enablePredictiveBack: Boolean = false,
    val enableSwipeDismiss: Boolean = true,
    val pagerInterceptionMode: Int = 1,
    val enableBlur: Boolean = true,
    val enableFloatingBottomBar: Boolean = false,
    val enableNavigationBadge: Boolean = true,
    val pageScale: Float = 1.0f,
    val previewMaxLines: Int = 4,
) {
    val miuixMonet: Boolean get() = ColorMode.fromValue(themeMode).isMonet

    fun normalized() = copy(
        themeMode = ColorMode.fromValue(themeMode).value,
        keyColor = keyColor.takeIf { it in keyColorOptions } ?: 0,
        colorStyle = PaletteStyle.entries.firstOrNull { it.name == colorStyle }?.name ?: PaletteStyle.TonalSpot.name,
        colorSpec = ColorSpec.SpecVersion.entries.firstOrNull { it.name == colorSpec && it != ColorSpec.SpecVersion.SPEC_2026 }?.name
            ?: ColorSpec.SpecVersion.SPEC_2025.name,
        pageScale = if (pageScale.isFinite()) pageScale.coerceIn(0.8f, 1.1f) else 1f,
        previewMaxLines = previewMaxLines.coerceIn(1, 5),
        pagerInterceptionMode = if (pagerInterceptionMode == 1) 1 else 0,
    )

    fun withThemeMode(mode: Int): SettingsUiState {
        val colorMode = ColorMode.fromValue(mode)
        return copy(themeMode = if (miuixMonet) colorMode.toMonetMode() else colorMode.toNonMonetMode())
    }

    fun withMiuixMonet(enabled: Boolean): SettingsUiState {
        val colorMode = ColorMode.fromValue(themeMode)
        return copy(themeMode = if (enabled) colorMode.toMonetMode() else colorMode.toNonMonetMode())
    }

    fun appSettings() = AppSettings(
        colorMode = ColorMode.fromValue(themeMode),
        keyColor = keyColor,
        paletteStyle = PaletteStyle.valueOf(colorStyle),
        colorSpec = ColorSpec.SpecVersion.valueOf(colorSpec),
        miuixPureBlack = miuixPureBlack,
    )
}
