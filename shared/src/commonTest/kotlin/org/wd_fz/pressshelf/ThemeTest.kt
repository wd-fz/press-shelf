package org.wd_fz.pressshelf

import com.materialkolor.dynamiccolor.ColorSpec.SpecVersion
import org.wd_fz.pressshelf.ui.theme.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemeTest {
    @Test
    fun togglingMonetKeepsLightDarkAndSystemPreferences() {
        for (mode in listOf(ColorMode.SYSTEM, ColorMode.LIGHT, ColorMode.DARK)) {
            val plain = SettingsUiState(themeMode = mode.value, keyColor = keyColorOptions.first(), miuixPureBlack = true)
            val monet = plain.withMiuixMonet(true)
            assertTrue(monet.miuixMonet)
            assertEquals(mode.isSystem, monet.appSettings().colorMode.isSystem)
            assertEquals(mode.isDark, monet.appSettings().colorMode.isDark)
            assertEquals(plain, monet.withMiuixMonet(false))
            assertEquals(ColorMode.MONET_DARK, monet.withThemeMode(2).appSettings().colorMode)
            assertEquals(ColorMode.MONET_SYSTEM, monet.withThemeMode(0).appSettings().colorMode)
        }
    }

    @Test
    fun allKernelSuPaletteStylesChooseSupportedSpecs() {
        assertEquals(15, keyColorOptions.distinct().size)
        assertEquals(10, PaletteStyle.entries.size)
        for (style in PaletteStyle.entries) {
            val expected = when (style) {
                PaletteStyle.Cmf -> SpecVersion.SPEC_2026
                PaletteStyle.Neutral, PaletteStyle.TonalSpot, PaletteStyle.Expressive, PaletteStyle.Vibrant ->
                    SpecVersion.SPEC_2025
                else -> SpecVersion.SPEC_2021
            }
            assertEquals(expected, SpecVersion.SPEC_2025.effectiveFor(style))
            assertEquals(if (style == PaletteStyle.Cmf) SpecVersion.SPEC_2026 else SpecVersion.SPEC_2021,
                SpecVersion.SPEC_2021.effectiveFor(style))
        }
    }

    @Test
    fun invalidThemeSettingsHaveSafeDefaults() {
        val settings = SettingsUiState(
            themeMode = -5, colorStyle = "removed", colorSpec = "?", keyColor = 42,
            pageScale = Float.NaN, previewMaxLines = -1, pagerInterceptionMode = -1,
        ).normalized()
        assertEquals(SettingsUiState(previewMaxLines = 1, pagerInterceptionMode = 0), settings)
        assertEquals(1.1f, settings.copy(pageScale = 230f).normalized().pageScale)
        assertEquals(0.8f, settings.copy(pageScale = 0f).normalized().pageScale)
    }
}
