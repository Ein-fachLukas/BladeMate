package com.example.stoppel.ui

import com.example.stoppel.data.tr
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.DpSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stoppel.Inbox
import com.example.stoppel.app
import com.example.stoppel.ble.Power
import com.example.stoppel.widget.WidgetsScreen
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Connect : Screen
    data object Shaving : Screen
    data object Mirror : Screen
    data object Photos : Screen
    data object Import : Screen
    data object Backup : Screen
    data object Look : Screen
    data object Reminders : Screen
    data object Beard : Screen
    data object Help : Screen
    data object Diagnose : Screen
    data object Widgets : Screen
    data object About : Screen
}

sealed interface Sheet {
    data class OneBlade(val id: Long) : Sheet
    data object NewBlade : Sheet
    data class OneShave(val id: Long) : Sheet
    data object Connect : Sheet
    data class LogShave(val daysAgo: Int = 0) : Sheet
}

class Nav {
    var sheet by mutableStateOf<Sheet?>(null)
    var arranging by mutableStateOf(false)
    var home by mutableStateOf(0)
    var menu by mutableStateOf(false)
    val stack = mutableStateListOf<Screen>()
    var tour by mutableStateOf<Int?>(null)
    val spots = androidx.compose.runtime.snapshots.SnapshotStateMap<Spot, androidx.compose.ui.geometry.Rect>()
    fun startTour() { sheet = null; stack.clear(); arranging = false; tour = 0 }
    fun open(screen: Screen) { if (stack.lastOrNull() != screen) stack += screen }
    fun back() { stack.removeLastOrNull() }
}

@Composable
fun AppRoot() {
    val app = LocalContext.current.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val live by app.link.live.collectAsStateWithLifecycle()
    val inbox by app.inbox.collectAsStateWithLifecycle()
    val nav = remember { Nav() }
    val pager = rememberPagerState(1) { 3 }
    val saved = rememberSaveableStateHolder()

    val lang = com.example.stoppel.data.Lang.resolve(state.settings.language, androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language)
    com.example.stoppel.data.Lang.current = lang
    AppTheme(state.settings.theme, state.product.tint) { androidx.compose.runtime.key(lang) {
        CompositionLocalProvider(LocalSpots provides nav.spots) {
            AnimatedContent(state.ready, Modifier.fillMaxSize().background(C.back), transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(300)) }, label = "setup") { ready ->
                if (!ready) {
                    Setup()
                    return@AnimatedContent
                }
                LaunchedEffect(live.power) {
                    val busy = nav.stack.any { it == Screen.Shaving || it == Screen.Mirror || it == Screen.Diagnose }
                    if (live.power == Power.SHAVING && !busy) { nav.sheet = null; nav.open(Screen.Shaving) }
                }
                LaunchedEffect(inbox) {
                    when (inbox) {
                        Inbox.StartShave -> { app.inbox.value = null; if (nav.stack.none { it == Screen.Shaving }) nav.open(Screen.Shaving) }
                        Inbox.LogShave -> { app.inbox.value = null; nav.sheet = Sheet.LogShave() }
                        is Inbox.File -> nav.open(Screen.Import)
                        null -> Unit
                    }
                }
                BackHandler(nav.stack.isNotEmpty()) { nav.back() }
                nav.sheet?.let { SheetHost(nav, it) }
                LaunchedEffect(state.settings.toured) { if (!state.settings.toured && nav.stack.isEmpty()) { app.store.settings { it.copy(toured = true) }; nav.startTour() } }
                AnimatedContent(
                    nav.stack.lastOrNull() to nav.stack.size,
                    transitionSpec = {
                        val forward = targetState.second >= initialState.second
                        val move = tween<androidx.compose.ui.unit.IntOffset>(300, easing = FastOutSlowInEasing)
                        if (forward) slideInHorizontally(move) { it } togetherWith slideOutHorizontally(move) { -it / 4 }
                        else (slideInHorizontally(move) { -it / 4 } togetherWith slideOutHorizontally(move) { it }).apply { targetContentZIndex = -1f }
                    },
                    label = "screen",
                ) { (screen, depth) ->
                    Box(Modifier.fillMaxSize().background(C.back)) {
                        saved.SaveableStateProvider("$depth$screen") {
                            when (screen) {
                                null -> Tabs(nav, pager)
                                Screen.Connect -> ConnectScreen(nav)
                                Screen.Shaving -> ShavingScreen(nav)
                                Screen.Mirror -> MirrorScreen(nav)
                                Screen.Photos -> PhotosScreen(nav)
                                Screen.Import -> ImportScreen(nav)
                                Screen.Backup -> BackupScreen(nav)
                                Screen.Look -> LookScreen(nav)
                                Screen.Reminders -> RemindersScreen(nav)
                                Screen.Beard -> BeardScreen(nav)
                                Screen.Help -> HelpScreen(nav)
                                Screen.Diagnose -> DiagnoseScreen(nav)
                                Screen.Widgets -> WidgetsScreen(nav)
                                Screen.About -> AboutScreen(nav)
                            }
                        }
                    }
                }
            }
        }
    } }
}

@Composable
private fun Tabs(nav: Nav, pager: PagerState) {
    val state by LocalContext.current.app.store.state.collectAsStateWithLifecycle()
    val haze = remember { HazeState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(nav.home) { if (nav.home > 0) pager.scrollToPage(1) }
    BackHandler(pager.currentPage != 1) { scope.launch { pager.animateScrollToPage(1) } }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize().hazeSource(haze), beyondViewportPageCount = 2, userScrollEnabled = !nav.arranging && !nav.menu) { page ->
            when (page) {
                0 -> HistoryScreen(nav)
                1 -> TodayScreen(nav) { scope.launch { pager.animateScrollToPage(0) } }
                else -> MoreScreen(nav)
            }
        }
        val steps = remember(state.settings, state.blades) { tourSteps(state) }
        nav.tour?.let { at ->
            BackHandler { nav.tour = null }
            LaunchedEffect(at) { steps.getOrNull(at)?.let { val page = it.spot?.page ?: 1; if (pager.currentPage != page) pager.animateScrollToPage(page) } }
        }
        var showing by remember { mutableStateOf(false) }
        LaunchedEffect(nav.tour) {
            showing = false
            if (nav.tour?.let { steps.getOrNull(it)?.spot } == Spot.DEVICES) while (true) { kotlinx.coroutines.delay(1_500); showing = true; kotlinx.coroutines.delay(2_600); showing = false; kotlinx.coroutines.delay(500) }
        }
        val shown = nav.menu || showing
        val open by animateFloatAsState(if (shown) 1f else 0f, spring(dampingRatio = .78f, stiffness = 320f), label = "menu")
        val app = LocalContext.current.app
        if (open > .01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = open.coerceIn(0f, 1f) }.background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .38f)).clickable(remember { MutableInteractionSource() }, null, enabled = nav.menu, onClickLabel = tr("Schließen")) { nav.menu = false })
        BackHandler(nav.menu) { nav.menu = false }
        if (!nav.arranging) PillNav(
            open = open.coerceAtLeast(0f), size = DpSize(MenuWidth, menuHeight(state.gears.size)), onHold = { nav.menu = true },
            menu = {
                DeviceMenu(state, onPick = { id -> nav.menu = false; if (id != state.gear) app.link.change { app.store.activate(id) } }) { nav.menu = false; app.link.change { app.store.addGear() } }
            },
            items = listOf(NavItem(tr("Verlauf"), Icons.Clock), NavItem(tr("Mein Gerät"), Icons.Trimmer), NavItem(tr("Mehr"), Icons.ListIcon)),
            position = { (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 2f) },
            haze = haze,
            onDrag = { at -> val p = at.roundToInt(); scope.launch { pager.scrollToPage(p, (at - p).coerceIn(-.5f, .5f)) } },
            onSelect = { scope.launch { pager.animateScrollToPage(it, animationSpec = spring(dampingRatio = .9f, stiffness = 500f)) } },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp).spot(Spot.NAV).spot(Spot.DEVICES),
        )
        nav.tour?.let { at -> Tour(state, steps, at, showing, { nav.tour = it }) { nav.tour = null } }
    }
}

val NavSpace = 88.dp
