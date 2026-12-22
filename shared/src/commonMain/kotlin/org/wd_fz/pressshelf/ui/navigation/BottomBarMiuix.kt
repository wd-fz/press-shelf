// SPDX-License-Identifier: GPL-3.0-only
// Adapted for PressShelf on 2026-12-22 from KernelSU Manager, dc48a9d7.
// See licenses/KernelSU.txt for source paths, credits and changes.

package org.wd_fz.pressshelf.ui.navigation

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.wd_fz.pressshelf.Page
import org.wd_fz.pressshelf.Workspace
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Bookmark
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class BottomBarDestination(val page: Page, val icon: ImageVector) {
    Discover(Page.Discover, MiuixIcons.Symbol.HomeScreen.toImageVector()),
    Saved(Page.Saved, MiuixIcons.Symbol.Bookmark.toImageVector()),
    Handouts(Page.Handouts, MiuixIcons.Symbol.Document.toImageVector(weight = SymbolWeights.Max)),
    Settings(Page.Settings, MiuixIcons.Symbol.AppSettings.toImageVector()),
}

internal fun Workspace.badge(page: Page): Int = if (!theme.enableNavigationBadge) 0 else when (page) {
    Page.Saved -> saved.size
    Page.Handouts -> drafts.size
    Page.Sources -> subscriptions.size
    else -> 0
}

@Composable
internal fun BottomBarMiuix(
    shelf: Workspace,
    mainState: MainPagerState,
    backdrop: LayerBackdrop,
    modifier: Modifier = Modifier,
) {
    val floating = shelf.theme.enableFloatingBottomBar
    val blur = shelf.theme.enableBlur && isRuntimeShaderSupported()
    val items = BottomBarDestination.entries.map { destination ->
        val count = shelf.badge(destination.page)
        GlassNavigationItem(
            icon = destination.icon,
            label = destination.page.shortLabel,
            badge = remember<(@Composable () -> Unit)?>(count, floating) {
                if (count == 0) null else ({
                    val colors = MiuixTheme.colorScheme
                    Badge(
                        containerColor = if (floating) colors.primaryContainer else colors.primary,
                        contentColor = if (floating) colors.onPrimaryContainer else colors.onPrimary,
                    ) { Text(count.toString()) }
                })
            }
        )
    }
    val guardedModifier = modifier.pointerInput(Unit) { detectTapGestures { } }
    // PressShelf already consumes the system bar inset at the root.
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    if (!floating) {
        GlassNavigationBar(
            items = items,
            selectedIndex = mainState.selectedPage,
            onSelect = mainState::animateToPage,
            backdrop = backdrop.takeIf { blur },
            defaultWindowInsetsPadding = false,
            modifier = guardedModifier.padding(horizontal = 24.dp)
                .padding(bottom = (24.dp - inset).coerceAtLeast(8.dp)).widthIn(max = 400.dp),
        )
    } else {
        FloatingBottomBar(
            modifier = guardedModifier.padding(start = 28.dp, end = 28.dp, bottom = if (inset != 0.dp) 8.dp else 28.dp),
            selectedIndex = mainState.selectedPage,
            onSelected = mainState::animateToPage,
            backdrop = backdrop,
            tabsCount = items.size,
            isBlurEnabled = blur,
        ) { activateTab ->
            items.forEachIndexed { index, item ->
                FloatingBottomBarItem(
                    selected = mainState.selectedPage == index,
                    onClick = { activateTab(index) },
                    modifier = Modifier.defaultMinSize(minWidth = 76.dp)
                ) {
                    BadgedBox(badge = { item.badge?.invoke() }) {
                        Icon(imageVector = item.icon, contentDescription = item.label)
                    }
                    Text(
                        text = item.label.orEmpty(),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible
                    )
                }
            }
        }
    }
}
