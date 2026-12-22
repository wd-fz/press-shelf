// SPDX-License-Identifier: GPL-3.0-only
// Adapted for PressShelf on 2026-12-22 from KernelSU Manager, dc48a9d7.
// See licenses/KernelSU.txt for source paths, credits and changes.

package org.wd_fz.pressshelf.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.materialkolor.dynamiccolor.ColorSpec
import org.wd_fz.pressshelf.ui.LocalWide
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import kotlin.math.roundToInt

@Composable
internal fun ColorPaletteScreenMiuix(
    state: ColorPaletteUiState,
    actions: ColorPaletteScreenActions,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val enableBlurState = state.uiState.enableBlur
    val backdrop = rememberBlurBackdrop(enableBlurState)
    val uiState = state.uiState
    val wide = LocalWide.current

    CompositionLocalProvider(LocalPageBackdrop provides backdrop) {
        Scaffold(
            topBar = {
                GlassTopAppBar(
                    backdrop = backdrop,
                    progressiveBlur = true,
                    expandable = !wide,
                    defaultWindowInsetsPadding = false,
                    title = "Theme",
                    navigationIcon = {
                        GlassIconButton(
                            onClick = actions.onBack
                        ) {
                            val layoutDirection = LocalLayoutDirection.current
                            Icon(
                                modifier = Modifier.size(28.dp).graphicsLayer {
                                    if (layoutDirection == LayoutDirection.Rtl) scaleX = -1f
                                },
                                imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                                contentDescription = "Back",
                                tint = colorScheme.onBackground
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { innerPadding ->
            val showScaleDialog = rememberSaveable { mutableStateOf(false) }

            Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .scrollEndHaptic()
                        .overScrollTopAppBar(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = innerPadding,
                    overscrollEffect = null,
                ) {
                    item(key = "themePreviews") {
                        ThemeModePreviews(state, wide, actions.onSetThemeMode)
                    }
                    item(key = "themePreferences") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        ) {
                            FollowSystemSetting(state.currentColorMode, actions.onSetThemeMode)
                            SwitchPreference(
                                title = "Enable Monet",
                                checked = uiState.miuixMonet,
                                onCheckedChange = {
                                    actions.onSetMiuixMonet(it)
                                }
                            )

                            AnimatedVisibility(
                                visible = uiState.miuixMonet
                            ) {
                                Column {
                                    val colorItems = listOf(
                                        "Default",
                                        "Red",
                                        "Pink",
                                        "Purple",
                                        "Deep Purple",
                                        "Indigo",
                                        "Blue",
                                        "Cyan",
                                        "Teal",
                                        "Green",
                                        "Yellow",
                                        "Amber",
                                        "Orange",
                                        "Brown",
                                        "Blue Grey",
                                        "Sakura",
                                    )
                                    val colorValues = listOf(0) + keyColorOptions
                                    GlassDropdownPreference(
                                        backdrop = LocalPageBackdrop.current,
                                        title = "Key color",
                                        items = colorItems,
                                        selectedIndex = colorValues.indexOf(uiState.keyColor).takeIf { it >= 0 } ?: 0,
                                        onSelectedIndexChange = { index ->
                                            actions.onSetKeyColor(colorValues[index])
                                        }
                                    )

                                    val styles = PaletteStyle.entries
                                    GlassDropdownPreference(
                                        backdrop = LocalPageBackdrop.current,
                                        title = "Color Style",
                                        items = styles.map { it.name },
                                        selectedIndex = state.currentPaletteStyle.ordinal,
                                        onSelectedIndexChange = { index ->
                                            actions.onSetColorStyle(styles[index].name)
                                        },
                                    )

                                    val specs = ColorSpec.SpecVersion.entries.filter {
                                        it.effectiveFor(state.currentPaletteStyle) == it
                                    }
                                    GlassDropdownPreference(
                                        backdrop = LocalPageBackdrop.current,
                                        title = "Color Spec",
                                        items = specs.map { it.name },
                                        selectedIndex = specs.indexOf(state.currentColorSpec).coerceAtLeast(0),
                                        enabled = specs.size > 1,
                                        onSelectedIndexChange = { index ->
                                            actions.onSetColorSpec(specs[index].name)
                                        },
                                    )
                                    SwitchPreference(
                                        title = "Pure black background",
                                        summary = "Use a pure black background in dark mode",
                                        checked = uiState.miuixPureBlack,
                                        onCheckedChange = actions.onSetMiuixPureBlack,
                                    )
                                }
                            }
                        }
                    }
                    item(key = "interface") {
                        ThemeSettingsGroup("Interface") {
                            if (isRuntimeShaderSupported()) {
                                SwitchPreference(
                                    title = "Blur",
                                    summary = "Blur the background of toolbars and the navigation bar.",
                                    checked = uiState.enableBlur,
                                    onCheckedChange = {
                                        actions.onSetEnableBlur(it)
                                    }
                                )
                            }
                            var sliderValue by remember(uiState.pageScale) { mutableFloatStateOf(uiState.pageScale) }
                            ArrowPreference(
                                title = "Page Scale",
                                summary = "Adjust the global display scale.",
                                endActions = {
                                    Text(
                                        text = "${(sliderValue * 100).roundToInt()}%",
                                        color = colorScheme.onSurfaceVariantActions,
                                        fontSize = textStyles.body2.fontSize,
                                    )
                                },
                                onClick = { showScaleDialog.value = true },
                                holdDownState = showScaleDialog.value,
                                bottomAction = {
                                    Slider(
                                        value = sliderValue,
                                        onValueChange = { sliderValue = it },
                                        onValueChangeFinished = { actions.onSetPageScale(sliderValue) },
                                        valueRange = 0.8f..1.1f,
                                        showKeyPoints = true,
                                        keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f),
                                        magnetThreshold = 0.01f,
                                        hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                                    )
                                },
                            )
                        }
                    }
                    item(key = "navigation") {
                        ThemeSettingsGroup("Navigation") {
                            val bottomBarStyles = listOf("Default", "iOS")
                            val bottomBarStyle = if (uiState.enableFloatingBottomBar) 1 else 0
                            GlassDropdownPreference(
                                backdrop = LocalPageBackdrop.current,
                                title = "Bottom bar on small screens",
                                items = bottomBarStyles,
                                selectedIndex = bottomBarStyle,
                                onSelectedIndexChange = { actions.onSetEnableFloatingBottomBar(it == 1) },
                            )
                            SwitchPreference(
                                title = "Navigation badge",
                                summary = "Show saved article and handout counts on the navigation bar.",
                                checked = uiState.enableNavigationBadge,
                                onCheckedChange = actions.onSetEnableNavigationBadge,
                            )
                            if (supportsPredictiveBack) {
                                SwitchPreference(
                                    title = "Predictive back gesture",
                                    summary = "Enable predictive back gesture support.",
                                    checked = uiState.enablePredictiveBack,
                                    onCheckedChange = actions.onSetEnablePredictiveBack,
                                )
                            }
                            SwitchPreference(
                                title = "Swipe back gesture",
                                summary = "Swipe from the edge to return to the previous page.",
                                checked = uiState.enableSwipeDismiss,
                                onCheckedChange = actions.onSetEnableSwipeDismiss,
                            )
                            GlassDropdownPreference(
                                backdrop = LocalPageBackdrop.current,
                                title = "Pager gesture mode",
                                items = listOf(
                                    "Default",
                                    "Cross-axis",
                                ),
                                selectedIndex = uiState.pagerInterceptionMode,
                                onSelectedIndexChange = actions.onSetPagerInterceptionMode,
                            )
                        }
                    }

                    item(key = "articles") {
                        ThemeSettingsGroup("Articles") {
                            var linesValue by remember(uiState.previewMaxLines) { mutableIntStateOf(uiState.previewMaxLines) }
                            BasicComponent(
                                title = "Preview lines",
                                summary = "Limit the length of article previews in Discover.",
                                endActions = {
                                    Text(
                                        text = if (linesValue == 1) "1 line" else "$linesValue lines",
                                        color = colorScheme.onSurfaceVariantActions,
                                        fontSize = textStyles.body2.fontSize,
                                    )
                                },
                                bottomAction = {
                                    Slider(
                                        value = linesValue.toFloat(),
                                        onValueChange = {
                                            linesValue = it.roundToInt()
                                        },
                                        onValueChangeFinished = {
                                            actions.onSetPreviewMaxLines(linesValue)
                                        },
                                        valueRange = 1f..5f,
                                        showKeyPoints = true,
                                        keyPoints = listOf(1f, 2f, 3f, 4f, 5f),
                                        magnetThreshold = 0.25f,
                                        hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                                    )
                                },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
            ScaleDialog(
                show = showScaleDialog.value,
                onDismissRequest = { showScaleDialog.value = false },
                volumeState = { uiState.pageScale },
                onVolumeChange = actions.onSetPageScale,
            )
        }
    }
}

@Composable
private fun ThemeModePreviews(state: ColorPaletteUiState, wide: Boolean, onSetThemeMode: (Int) -> Unit) {
    val isDark = state.currentColorMode.usesDarkColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 12.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ThemeModePreview(
            title = "Light",
            dark = false,
            wide = wide,
            colors = previewMonetColors(state, dark = false),
            selected = !isDark,
            onClick = { onSetThemeMode(ColorMode.LIGHT.value) },
            modifier = Modifier.weight(1f),
        )
        ThemeModePreview(
            title = "Dark",
            dark = true,
            wide = wide,
            colors = previewMonetColors(state, dark = true),
            selected = isDark,
            onClick = { onSetThemeMode(ColorMode.DARK.value) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FollowSystemSetting(mode: ColorMode, onSetThemeMode: (Int) -> Unit) {
    val isDark = mode.usesDarkColors()
    SwitchPreference(
        title = "Follow system",
        checked = mode.isSystem,
        onCheckedChange = { followSystem ->
            val nextMode = if (followSystem) ColorMode.SYSTEM else if (isDark) ColorMode.DARK else ColorMode.LIGHT
            onSetThemeMode(nextMode.value)
        },
    )
}

@Composable
private fun ColorMode.usesDarkColors(): Boolean = isDark || (isSystem && isSystemInDarkTheme())

@Composable
private fun previewMonetColors(state: ColorPaletteUiState, dark: Boolean): Colors? {
    if (!state.uiState.miuixMonet) return null
    val settings = AppSettings(
        colorMode = if (dark) ColorMode.MONET_DARK else ColorMode.MONET_LIGHT,
        keyColor = state.uiState.keyColor,
        paletteStyle = state.currentPaletteStyle,
        colorSpec = state.currentColorSpec,
    )
    val colors = rememberMiuixThemeController(settings, darkTheme = dark).currentColors()
    return if (dark && state.uiState.miuixPureBlack) {
        remember(colors) { colors.withPureBlackBackground() }
    } else {
        colors
    }
}

@Composable
private fun ThemeModePreview(
    title: String,
    dark: Boolean,
    wide: Boolean,
    colors: Colors?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = colorScheme.primary
    Card(
        modifier = modifier.selectable(
            selected = selected,
            interactionSource = null,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        cornerRadius = 26.dp,
        insideMargin = PaddingValues(bottom = 6.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
    ) {
        ThemeModeIllustration(
            dark = dark,
            wide = wide,
            colors = colors,
            modifier = Modifier
                .fillMaxWidth()
                .squircleBorder(3.dp, if (selected) accent else Color.Transparent, 26.dp)
                .padding(6.dp),
        )
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = if (selected) accent else colorScheme.onSurfaceSecondary,
            style = textStyles.body2,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemeModeIllustration(dark: Boolean, wide: Boolean, colors: Colors?, modifier: Modifier = Modifier) {
    val gradient = remember { Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))) }
    val panelColor = if (dark) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.2f)
    val lineColor = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
    Canvas(
        modifier = modifier
            .aspectRatio(if (wide) 2f else 1f)
            .squircleClip(20.dp),
    ) {
        if (colors == null) drawRect(brush = gradient) else drawRect(color = colors.background)

        val illustrationWidth = size.width * if (wide) 0.7f else 1f
        val start = (size.width - illustrationWidth) / 2f
        val unitX = illustrationWidth / 680f
        val unitY = size.height / 680f
        val cornerUnit = minOf(unitX, unitY)
        repeat(2) { panel ->
            val top = 148f + 208f * panel
            val containerColor = if (panel == 0) colors?.secondaryContainerVariant else colors?.surfaceContainer
            val contentColor = if (panel == 0) colors?.onSecondaryContainerVariant else colors?.onSurfaceContainer
            drawRoundRect(
                color = containerColor ?: panelColor,
                topLeft = Offset(start + 48f * unitX, top * unitY),
                size = Size(584f * unitX, 176f * unitY),
                cornerRadius = CornerRadius(44f * cornerUnit),
            )
            repeat(2) { line ->
                drawRoundRect(
                    color = contentColor ?: lineColor,
                    topLeft = Offset(start + 112f * unitX, (top + 52f + 48f * line) * unitY),
                    size = Size((if (line == 0) 460f else 312f) * unitX, 24f * unitY),
                    cornerRadius = CornerRadius(12f * cornerUnit),
                )
            }
        }
    }
}

@Composable
private fun ThemeSettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        SmallTitle(text = title)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
            content = content,
        )
    }
}
