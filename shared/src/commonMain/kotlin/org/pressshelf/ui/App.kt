package org.pressshelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.pressshelf.*
import org.pressshelf.ui.theme.ColorPaletteScreen
import org.pressshelf.ui.theme.MiuixKernelSUTheme
import org.pressshelf.ui.theme.rememberBlurBackdrop
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalActions = staticCompositionLocalOf<DeviceActions> { error("No file or link handler") }

@Composable
fun PressShelf(shelf: Workspace, actions: DeviceActions, desktop: Boolean, pageModifier: Modifier = Modifier) {
    val systemDensity = LocalDensity.current
    val density = remember(systemDensity, shelf.theme.pageScale) {
        Density(systemDensity.density * shelf.theme.pageScale, systemDensity.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides density) {
        MiuixKernelSUTheme(shelf.theme.appSettings()) {
            ShelfContent(shelf, actions, desktop, pageModifier)
        }
    }
}

@Composable
private fun ShelfContent(shelf: Workspace, actions: DeviceActions, desktop: Boolean, pageModifier: Modifier) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Panel).safeDrawingPadding().imePadding()) {
        val wide = desktop && maxWidth >= 850.dp
        CompositionLocalProvider(
            LocalShelf provides shelf,
            LocalActions provides actions,
            LocalWide provides wide,
            LocalShort provides (maxHeight < 460.dp),
            LocalLayoutDirection provides LayoutDirection.Ltr,
        ) {
            when {
                shelf.ready -> Navigation(pageModifier)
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

private val Page.icon get() = when (this) {
    Page.Discover -> Icon.Find
    Page.Handouts -> Icon.Handout
    Page.Saved -> Icon.Saved
    Page.Sources -> Icon.Sources
    Page.Theme -> Icon.Theme
}

@Composable
private fun Navigation(pageModifier: Modifier) {
    val shelf = LocalShelf.current
    val wide = LocalWide.current
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val bottomBar = !wide && !shelf.canGoBack && !typing
    val backdrop = rememberBlurBackdrop(bottomBar && shelf.theme.enableFloatingBottomBar && shelf.theme.enableBlur)
    Column(Modifier.fillMaxSize()) {
        if (shelf.sourcesBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().weight(1f)) {
            if (wide) {
                Sidebar()
                Box(Modifier.fillMaxHeight().width(1.dp).background(Line))
            }
            val pane = Modifier.weight(1f).fillMaxHeight().then(pageModifier)
                .then(if (backdrop == null) Modifier else Modifier.layerBackdrop(backdrop))
                .then(if (shelf.canGoBack && shelf.theme.enableSwipeDismiss) Modifier.edgeBack(shelf) else Modifier)
            Box(pane) {
                if (wide || shelf.canGoBack) PageContent(shelf.page) else ShelfPager(shelf)
            }
        }
        val notice = shelf.notice
        if (notice != null) {
            LaunchedEffect(notice) {
                delay(if (notice.failure) 8000 else 3200)
                shelf.dismiss()
            }
            val foreground = if (notice.failure) MiuixTheme.colorScheme.onError else Panel
            // Reserve space outside the editor. A temporary message must not
            // intercept the next tap on Start handout or Export to DOCX.
            Row(
                Modifier.fillMaxWidth().background(if (notice.failure) DangerText else Ink)
                    .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(notice.text, Modifier.weight(1f).padding(vertical = 8.dp), color = foreground, size = 14)
                IconAction(Icon.Close, "Dismiss", foreground, onClick = shelf::dismiss)
            }
        }
        if (bottomBar) BottomTabs(backdrop)
    }
}

@Composable
private fun Sidebar() {
    val shelf = LocalShelf.current
    Column(
        Modifier.width(214.dp).fillMaxHeight().background(Panel)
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
            val color = if (active) Accent else Muted
            Row(
                Modifier.fillMaxWidth().clip(Edge).background(if (active) Highlight else Panel)
                    .clickable(role = Role.Tab) { shelf.navigate(page) }.semantics { selected = active }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Glyph(page.icon, color)
                Label(page.label, Modifier.weight(1f), color, 15, FontWeight.SemiBold)
                val count = shelf.badge(page)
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
private fun PageContent(page: Page) {
    when (page) {
        Page.Discover -> Discover()
        Page.Saved -> Saved()
        Page.Handouts -> Handouts()
        Page.Sources -> Sources()
        Page.Theme -> ColorPaletteScreen()
    }
}

private val libraryPages = Page.entries.filterNot { it == Page.Theme }

@Composable
private fun ShelfPager(shelf: Workspace) {
    val pager = rememberPagerState(initialPage = libraryPages.indexOf(shelf.page)) { libraryPages.size }
    val fling = PagerDefaults.flingBehavior(pager, snapAnimationSpec = PagerNavigationSpringSpec)
    val mode = shelf.theme.pagerInterceptionMode
    LaunchedEffect(shelf.page) {
        pager.scrollToPage(libraryPages.indexOf(shelf.page))
        snapshotFlow { pager.settledPage }.collect { index ->
            val selected = libraryPages[index]
            if (!shelf.canGoBack && shelf.page != selected) shelf.navigate(selected)
        }
    }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize().pagerGestureOverride(pager, fling, mode),
        userScrollEnabled = mode == 0,
        flingBehavior = fling,
        pageNestedScrollConnection = PagerGestureNestedScrollConnection,
    ) { PageContent(libraryPages[it]) }
}

private fun Modifier.edgeBack(shelf: Workspace) = pointerInput(shelf, shelf.page) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.position.x > 24.dp.toPx()) return@awaitEachGesture
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, dx ->
            if (dx > 0f) change.consume()
        } ?: return@awaitEachGesture
        var distance = start.position.x - down.position.x
        val completed = horizontalDrag(start.id) {
            distance = it.position.x - down.position.x
            it.consume()
        }
        if (completed && distance >= 72.dp.toPx()) shelf.back()
    }
}

private fun Workspace.badge(page: Page): Int = if (!theme.enableNavigationBadge) 0 else when (page) {
    Page.Saved -> saved.size
    Page.Handouts -> drafts.size
    Page.Sources -> subscriptions.size
    else -> 0
}

private val tabIcons = Page.entries.associateWith { page ->
    ImageVector.Builder(page.name, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = PathParser().parsePathString(page.icon.data).toNodes(),
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()
}

@Composable
private fun BottomTabs(backdrop: Backdrop?) {
    val shelf = LocalShelf.current
    val items = Page.entries.map { page ->
        val count = shelf.badge(page)
        GlassNavigationItem(
            icon = tabIcons.getValue(page),
            label = page.shortLabel,
            badge = if (count == 0) null else ({ Badge { Text(if (count > 99) "99+" else count.toString()) } }),
        )
    }
    if (shelf.theme.enableFloatingBottomBar) {
        Box(Modifier.fillMaxWidth().background(Paper).padding(8.dp), contentAlignment = Alignment.Center) {
            GlassNavigationBar(
                items = items, selectedIndex = shelf.page.ordinal,
                onSelect = { shelf.navigate(Page.entries[it]) },
                backdrop = backdrop, defaultWindowInsetsPadding = false,
            )
        }
    } else {
        NavigationBar(defaultWindowInsetsPadding = false) {
            Page.entries.forEach { page ->
                val item = items[page.ordinal]
                NavigationBarItem(
                    selected = shelf.page == page,
                    onClick = { shelf.navigate(page) },
                    icon = item.icon, label = page.shortLabel, badge = item.badge,
                )
            }
        }
    }
}
