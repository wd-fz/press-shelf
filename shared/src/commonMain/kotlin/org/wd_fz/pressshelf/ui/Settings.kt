// SPDX-License-Identifier: GPL-3.0-only
// Settings layout adapted for PressShelf on 2026-12-22 from KernelSU Manager,
// ui/screen/settings/SettingsMiuix.kt by weishu, dc48a9d7. See licenses/KernelSU.txt.

package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import org.wd_fz.pressshelf.Page
import org.wd_fz.pressshelf.ui.theme.overScrollTopAppBar
import org.wd_fz.pressshelf.ui.theme.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun Settings() {
    val shelf = LocalShelf.current
    val actions = LocalActions.current
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(shelf.theme.enableBlur)
    val mode = shelf.theme.appSettings().colorMode
    val appearance = when {
        mode.isSystem -> "Follow system"
        mode.isDark -> "Dark"
        else -> "Light"
    }
    val enabled = shelf.subscriptions.size

    Scaffold(
        topBar = {
            GlassTopAppBar(
                expandable = !LocalWide.current,
                defaultWindowInsetsPadding = false,
                backdrop = backdrop,
                progressiveBlur = true,
                title = "Settings",
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            LazyColumn(
                modifier = Modifier.focusRestorer().fillMaxSize().scrollEndHaptic()
                    .overScrollTopAppBar(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding(),
                    bottom = LocalBarPadding.current + 16.dp,
                ),
                overscrollEffect = null,
            ) {
                item {
                    SmallTitle("Appearance")
                    Card(Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = "Theme",
                            summary = if (mode.isMonet) "$appearance · Monet · ${shelf.theme.colorStyle}" else appearance,
                            startAction = { MiuixIcon(MiuixIcons.Symbol.Theme.toImageVector(), null) },
                            onClick = { shelf.navigate(Page.Theme) },
                        )
                    }
                }
                item {
                    SmallTitle("Library")
                    Card(Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = "Sources",
                            summary = when (enabled) {
                                0 -> "Choose publications and manage feeds"
                                1 -> "1 source enabled"
                                else -> "$enabled sources enabled"
                            },
                            startAction = { MiuixIcon(MiuixIcons.Symbol.Book.toImageVector(), null) },
                            onClick = { shelf.navigate(Page.Sources) },
                        )
                    }
                }
                item {
                    SmallTitle("About PressShelf")
                    Card(Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = "Source code and licenses",
                            summary = "PressShelf · AGPLv3\nKernelSU components · GPLv3",
                            startAction = { MiuixIcon(MiuixIcons.Symbol.Info.toImageVector(), null) },
                            onClick = { actions.openOriginal("https://github.com/wd-fz/press-shelf#license") },
                        )
                    }
                }
            }
        }
    }
}
