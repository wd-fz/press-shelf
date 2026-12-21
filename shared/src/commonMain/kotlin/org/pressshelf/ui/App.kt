package org.pressshelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.pressshelf.*
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

internal val LocalActions = staticCompositionLocalOf<DeviceActions> { error("No file or link handler") }

@Composable
fun PressShelf(shelf: Workspace, actions: DeviceActions, desktop: Boolean) {
    val colors = remember { lightColorScheme(primary = Teal, primaryVariant = Teal, background = Paper) }
    MiuixTheme(colors = colors) {
        BoxWithConstraints(Modifier.fillMaxSize().background(White).safeDrawingPadding().imePadding()) {
            val wide = desktop && maxWidth >= 850.dp
            CompositionLocalProvider(
                LocalShelf provides shelf,
                LocalActions provides actions,
                LocalWide provides wide,
                LocalShort provides (maxHeight < 460.dp),
                LocalLayoutDirection provides LayoutDirection.Ltr,
            ) {
                when {
                    shelf.ready -> Navigation()
                    shelf.openError != null -> Empty(Icon.Sources, "Library unavailable", shelf.openError.orEmpty()) {
                        Action("Try again", onClick = shelf::open)
                    }
                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

private val Page.icon get() = when (this) {
    Page.Discover -> Icon.Find
    Page.Handouts -> Icon.Handout
    Page.Saved -> Icon.Saved
    Page.Sources -> Icon.Sources
}

@Composable
private fun Navigation() {
    val shelf = LocalShelf.current
    val wide = LocalWide.current
    Column(Modifier.fillMaxSize()) {
        if (shelf.sourcesBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().weight(1f)) {
            if (wide) {
                Sidebar()
                Box(Modifier.fillMaxHeight().width(1.dp).background(Line))
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (shelf.page) {
                    Page.Discover -> Discover()
                    Page.Saved -> Saved()
                    Page.Handouts -> Handouts()
                    Page.Sources -> Sources()
                }
            }
        }
        val notice = shelf.notice
        if (notice != null) {
            LaunchedEffect(notice) {
                delay(if (notice.failure) 8000 else 3200)
                shelf.dismiss()
            }
            // Reserve space outside the editor. A temporary message must not
            // intercept the next tap on Start handout or Export to DOCX.
            Row(
                Modifier.fillMaxWidth().background(if (notice.failure) Rust else Ink)
                    .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(notice.text, Modifier.weight(1f).padding(vertical = 8.dp), color = White, size = 14)
                IconAction(Icon.Close, "Dismiss", White, onClick = shelf::dismiss)
            }
        }
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        if (!wide && !shelf.showingDetail && !typing) BottomTabs()
    }
}

@Composable
private fun Sidebar() {
    val shelf = LocalShelf.current
    Column(
        Modifier.width(214.dp).fillMaxHeight().background(White)
            .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 26.dp),
    ) {
        Row(Modifier.padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandMark()
            Gap(10)
            Heading("PressShelf", size = 22)
        }
        Gap(32)
        Action("New handout", Modifier.fillMaxWidth(), Icon.Add) { shelf.newHandout() }
        Gap(25)
        Page.entries.forEach { page ->
            val active = page == shelf.page
            val color = if (active) Teal else Muted
            Row(
                Modifier.fillMaxWidth().clip(Edge).background(if (active) Mint else White)
                    .clickable(role = Role.Tab) { shelf.navigate(page) }.semantics { selected = active }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Glyph(page.icon, color)
                Label(page.label, Modifier.weight(1f), color, 15, FontWeight.SemiBold)
                val count = when (page) {
                    Page.Saved -> shelf.saved.size
                    Page.Handouts -> shelf.drafts.size
                    Page.Sources -> shelf.subscriptions.size
                    Page.Discover -> 0
                }
                if (count > 0) Label(count.toString(), color = color, size = 13)
            }
            Gap(5)
        }
        Spacer(Modifier.weight(1f))
        Rule()
        Gap(16)
        Row(Modifier.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(Icon.Lock, Muted, 15)
            Gap(8)
            Helper("Stored on this device")
        }
    }
}

@Composable
private fun BottomTabs() {
    val shelf = LocalShelf.current
    Rule()
    Row(Modifier.fillMaxWidth().background(White).padding(horizontal = 5.dp, vertical = 5.dp)) {
        Page.entries.forEach { page ->
            val active = shelf.page == page
            val color = if (active) Teal else Muted
            Column(
                Modifier.weight(1f).clip(Edge).background(if (active) Mint else White)
                    .clickable(role = Role.Tab) { shelf.navigate(page) }.semantics { selected = active }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Glyph(page.icon, color, 22)
                Gap(3)
                Label(page.shortLabel, color = color, weight = FontWeight.SemiBold, size = 12, maxLines = 1)
            }
        }
    }
}
