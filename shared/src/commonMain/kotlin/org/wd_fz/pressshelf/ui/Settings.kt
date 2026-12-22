// SPDX-License-Identifier: GPL-3.0-only
// Settings layout adapted for PressShelf on 2026-12-22 from KernelSU Manager,
// ui/screen/settings/SettingsMiuix.kt by weishu, dc48a9d7. See licenses/KernelSU.txt.

package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import org.wd_fz.pressshelf.archives
import top.yukonga.miuix.kmp.preference.SwitchPreference
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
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
    val prefs = shelf.prefs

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
                modifier = Modifier.testTag("settings-list").focusRestorer().fillMaxSize().scrollEndHaptic()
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
                    SmallTitle("Search and privacy")
                    Card(Modifier.fillMaxWidth()) {
                        SwitchPreference(title = "Online requests",
                            summary = "Search enabled archives, refresh feeds and load articles from publishers when opened. Switch off for local reading.",
                            checked = prefs.online, onCheckedChange = { shelf.configure(prefs.copy(online = it)) })
                        archives.forEach { a ->
                            SwitchPreference(title = a.name, summary = a.coverage,
                                checked = a.id !in prefs.disabled, onCheckedChange = {
                                    shelf.configure(prefs.copy(disabled = if (it) prefs.disabled - a.id else prefs.disabled + a.id))
                                })
                        }
                    }
                }
                item {
                    SmallTitle("Optional search")
                    Card(Modifier.fillMaxWidth()) { BraveSettings() }
                }
                item {
                    SmallTitle("Local index")
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Helper("Refresh due feeds on launch and while running")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0, 6, 12, 24).forEach { hours ->
                                    Choice(if (hours == 0) "Manual" else "${hours}h", prefs.interval == hours) {
                                        shelf.configure(prefs.copy(interval = hours))
                                    }
                                }
                            }
                            Helper("Expire links after last seen · Saved articles are kept")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(7, 30, 90, 365).forEach { days ->
                                    Choice("${days}d", prefs.retention == days) { shelf.configure(prefs.copy(retention = days)) }
                                }
                            }
                        }
                        if (actions.scheduling) SwitchPreference(title = "Background refresh",
                            summary = "Automatic schedule only · Unmetered network and battery not low",
                            checked = prefs.background, onCheckedChange = { shelf.configure(prefs.copy(background = it)) })
                    }
                }
                item {
                    SmallTitle("Reading")
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) { ReadingPreferences() }
                    }
                }
                item {
                    SmallTitle("Editable backup")
                    Card(Modifier.fillMaxWidth()) {
                        ArrowPreference(title = "Export backup", summary = "Articles, originals, edits and bookmarks · Unencrypted JSON",
                            onClick = { shelf.backup(actions.saveBackup) })
                        ArrowPreference(title = "Import backup", summary = "Add missing articles without overwriting existing ones",
                            onClick = actions.importBackup)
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

@Composable
internal fun ReadingPreferences() {
    val shelf = LocalShelf.current
    val prefs = shelf.prefs
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(16, 18, 21, 24).forEach { size ->
            Choice("$size", prefs.font == size) { shelf.configure(prefs.copy(font = size)) }
        }
        Choice("Serif", prefs.serif) { shelf.configure(prefs.copy(serif = !prefs.serif)) }
    }
}

@Composable
private fun BraveSettings() {
    val shelf = LocalShelf.current
    val vault = LocalActions.current.credential
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf("") }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Helper("Brave Search · Your own API token. Each manual search costs one request. Credentials stay in protected storage on this device.")
        Field(token, "API token", "Enter a new token", secret = true) { token = it }
        fun store(value: String) {
            if (vault != null) scope.launch {
                try {
                    vault(value)
                    token = ""
                    shelf.notify(if (value.isBlank()) "Token removed" else "Token saved")
                } catch (_: Exception) { shelf.notify("Protected storage unavailable.", true) }
            }
        }
        Row {
            Action("Save token", enabled = token.isNotBlank() && vault != null, compact = true) { store(token.trim()) }
            Action("Clear", kind = Kind.Quiet, compact = true) { store("") }
        }
    }
}
