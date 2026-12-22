package org.wd_fz.pressshelf.ui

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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.wd_fz.pressshelf.*
import org.wd_fz.pressshelf.ui.navigation.BottomBarDestination
import org.wd_fz.pressshelf.ui.navigation.BottomBarMiuix
import org.wd_fz.pressshelf.ui.navigation.badge
import org.wd_fz.pressshelf.ui.navigation.rememberMainPagerState
import org.wd_fz.pressshelf.ui.theme.ColorPaletteScreen
import org.wd_fz.pressshelf.ui.theme.MiuixKernelSUTheme
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalBarPadding = staticCompositionLocalOf { 0.dp }
internal val LocalActions = staticCompositionLocalOf<DeviceActions> { error("No file or link handler") }

@Composable
fun PressShelf(shelf: Workspace, actions: DeviceActions, desktop: Boolean, systemBack: @Composable (BackMotion) -> Unit = {}) {
    val systemDensity = LocalDensity.current
    val density = remember(systemDensity, shelf.theme.pageScale) {
        Density(systemDensity.density * shelf.theme.pageScale, systemDensity.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides density) {
        MiuixKernelSUTheme(shelf.theme.appSettings()) {
            ShelfContent(shelf, actions, desktop, systemBack)
        }
    }
}

@Composable
private fun ShelfContent(shelf: Workspace, actions: DeviceActions, desktop: Boolean, systemBack: @Composable (BackMotion) -> Unit) {
    // The safe-area margins remain visible through Android's transparent system bars.
    // Match the page beneath them, including the Miuix scaffolds' surface color.
    val edgeColor = when (shelf.page) {
        Page.Discover, Page.Saved -> Paper
        Page.Settings, Page.Theme -> Paper
        else -> Panel
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(edgeColor).safeDrawingPadding().imePadding()) {
        val wide = desktop && maxWidth >= 850.dp
        CompositionLocalProvider(
            LocalShelf provides shelf,
            LocalActions provides actions,
            LocalWide provides wide,
            LocalShort provides (maxHeight < 460.dp),
            LocalLayoutDirection provides LayoutDirection.Ltr,
        ) {
            when {
                shelf.ready -> Navigation(systemBack)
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

private val sidebarPages = listOf(Page.Discover, Page.Saved, Page.Sources, Page.Settings)

@Composable
private fun Navigation(systemBack: @Composable (BackMotion) -> Unit) {
    val shelf = LocalShelf.current
    val wide = LocalWide.current
    Column(Modifier.fillMaxSize()) {
        if (shelf.sourcesBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().weight(1f)) {
            if (wide) {
                Sidebar()
                Box(Modifier.fillMaxHeight().width(1.dp).background(Line))
            }
            val motion = key(shelf.page, shelf.showingDetail, shelf.editing, wide) {
                val scope = rememberCoroutineScope()
                remember(shelf) { BackMotion(shelf, scope, wide) }
            }
            systemBack(motion)
            val pane = Modifier.weight(1f).fillMaxHeight().clipToBounds()
                .then(if (shelf.canGoBack && shelf.theme.enableSwipeDismiss) Modifier.edgeBack(motion) else Modifier)
            CompositionLocalProvider(LocalBackMotion provides motion) {
                Box(pane) {
                    if (shelf.editing && wide) Editor()
                    else if (wide) PageContent(shelf.page)
                    else if (!shelf.canGoBack) ShelfPager(shelf, shelf.page)
                    else if (shelf.page == Page.Sources) {
                        // Reuse the existing filter, query and scroll position for the preview.
                        Sources()
                    } else {
                        BackLayers(preview = {
                            if (shelf.returnReader) Reader() else ShelfPager(shelf, shelf.backTarget)
                        }) { if (shelf.editing) Editor() else PageContent(shelf.page) }
                    }
                }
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
            // intercept the next tap on Export DOCX.
            Row(
                Modifier.fillMaxWidth().background(if (notice.failure) DangerText else Ink)
                    .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(notice.text, Modifier.weight(1f).padding(vertical = 8.dp), color = foreground, size = 14)
                IconAction(Icon.Close, "Dismiss", foreground, onClick = shelf::dismiss)
            }
        }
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
        Action("New article", Modifier.fillMaxWidth(), Icon.Add) { shelf.newArticle() }
        Gap(25)
        sidebarPages.forEach { page ->
            val active = page == shelf.page || (page == Page.Settings && shelf.page == Page.Theme)
            val color = if (active) Accent else Muted
            Row(
                Modifier.fillMaxWidth().clip(Edge).background(if (active) Highlight else Panel)
                    .clickable(role = Role.Tab) { shelf.navigate(page) }.semantics { selected = active }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                if (page == Page.Sources) {
                    Glyph(Icon.Sources, color)
                } else {
                    val destination = BottomBarDestination.entries.first { it.page == page }
                    MiuixIcon(destination.icon, null, Modifier.size(20.dp), tint = color)
                }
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
        Page.Sources -> Sources()
        Page.Settings -> Settings()
        Page.Theme -> ColorPaletteScreen()
    }
}

private val libraryPages = BottomBarDestination.entries.map { it.page }

@Composable
internal fun ShelfPager(shelf: Workspace, page: Page) {
    val pager = rememberPagerState(initialPage = libraryPages.indexOf(page)) { libraryPages.size }
    val mainState = rememberMainPagerState(pager)
    val fling = PagerDefaults.flingBehavior(pager, snapAnimationSpec = PagerNavigationSpringSpec)
    val mode = shelf.theme.pagerInterceptionMode
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val backdrop = rememberLayerBackdrop(backgroundColor = Panel)
    val blur = !typing && shelf.theme.enableBlur && isRuntimeShaderSupported()

    LaunchedEffect(pager.currentPage) { mainState.syncPage() }
    if (!LocalBackPreview.current) LaunchedEffect(page) {
        val target = libraryPages.indexOf(page)
        if (pager.settledPage != target) pager.scrollToPage(target)
        snapshotFlow { pager.settledPage }.collect { index ->
            val selected = libraryPages[index]
            if (!shelf.canGoBack && shelf.page != selected) shelf.navigate(selected)
        }
    }

    Scaffold(
        containerColor = Panel,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!typing) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    BottomBarMiuix(shelf, mainState, backdrop)
                }
            }
        },
    ) { innerPadding ->
        // Let content scroll behind the glass. Only the last item needs extra clearance.
        CompositionLocalProvider(LocalBarPadding provides innerPadding.calculateBottomPadding()) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().pagerGestureOverride(pager, fling, mode)
                    .then(if (blur) Modifier.layerBackdrop(backdrop) else Modifier),
                userScrollEnabled = mode == 0,
                flingBehavior = fling,
                overscrollEffect = null,
                pageNestedScrollConnection = PagerGestureNestedScrollConnection,
            ) { PageContent(libraryPages[it]) }
        }
    }
}

@Composable
internal fun BackLayers(preview: @Composable () -> Unit, content: @Composable () -> Unit) {
    val motion = LocalBackMotion.current
    if (motion.visible) {
        Box(Modifier.fillMaxSize().then(motion.background()).clearAndSetSemantics {}) {
            CompositionLocalProvider(LocalBackPreview provides true) { preview() }
        }
    }
    Box(Modifier.fillMaxSize().then(motion.foreground()).background(Panel)) { content() }
    // Block new taps on both pages while settling without stealing the current pointer stream.
    if (motion.visible) Box(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() }
    })
}

private fun Modifier.edgeBack(motion: BackMotion) = pointerInput(motion) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.position.x > 24.dp.toPx()) return@awaitEachGesture
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, dx ->
            if (dx > 0f) change.consume()
        } ?: return@awaitEachGesture
        var distance = start.position.x - down.position.x
        motion.drag(distance / size.width)
        val completed = horizontalDrag(start.id) {
            distance = it.position.x - down.position.x
            motion.drag(distance / size.width)
            it.consume()
        }
        if (completed && distance >= 72.dp.toPx()) motion.back() else motion.cancel()
    }
}
