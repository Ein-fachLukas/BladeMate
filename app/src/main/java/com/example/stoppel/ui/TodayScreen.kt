package com.example.stoppel.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stoppel.app
import com.example.stoppel.data.*

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.example.stoppel.ble.LinkState
import com.example.stoppel.ble.Live
import com.example.stoppel.ble.Notice
import com.example.stoppel.ble.Power
import com.example.stoppel.remind.PhilipsApp
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun greeting(name: String): String {
    val hello = when (LocalTime.now().hour) { in 5..10 -> tr("Guten Morgen"); in 11..17 -> tr("Hallo"); else -> tr("Guten Abend") }
    return if (name.isBlank()) hello else "$hello, $name"
}

fun linkGuide(link: LinkState, state: AppState, found: Int, slow: Boolean, searched: Boolean = false): Pair<String, String> = when (link) {
    LinkState.Connected -> tr("Verbunden") to tr("{0} ist bereit.", state.title)
    LinkState.Connecting -> tr("Wird verbunden …") to tr("Lass das Gerät neben dem Handy liegen.")
    LinkState.Pairing -> tr("Kopplung bestätigen") to tr("Tipp in der Anfrage auf Koppeln.")
    LinkState.Scanning -> when {
        found > 1 -> tr("Welches ist deins?") to tr("Tipp es an.")
        found == 1 -> tr("Gerät gefunden") to tr("Leg es neben das Handy oder tipp es an.")
        slow -> tr("Noch nichts gefunden") to wake(state.product.category)
        else -> tr("Suche läuft …") to tr("Schalte dein Gerät kurz ein und leg es neben das Handy.")
    }
    LinkState.Waiting -> if (slow) tr("Noch nicht gefunden") to tr("Schalte es kurz ein und schließ die Philips-App.") else tr("{0} wird gesucht …", state.title) to tr("Schalte es kurz ein.")
    LinkState.TurnedOff -> tr("Bluetooth ist aus") to tr("Ohne Bluetooth findet die App dein Gerät nicht.")
    LinkState.NeedsPermission -> tr("Eine Erlaubnis fehlt") to tr("Android fragt gleich nach Geräten in der Nähe. Tipp auf Zulassen.")
    LinkState.NoBluetooth -> tr("Kein Bluetooth") to tr("Dieses Handy kann sich nicht mit Geräten verbinden.")
    is LinkState.Failed -> tr("Das hat nicht geklappt") to link.message
    LinkState.Idle -> when {
        found > 0 -> tr("Welches ist deins?") to tr("Tipp es an.")
        searched -> tr("Nichts gefunden") to wake(state.product.category)
        state.device.address != null -> tr("Nicht verbunden") to tr("Schalte dein Gerät kurz ein und tipp auf Verbinden.")
        else -> tr("Gerät verbinden") to tr("Schalte es kurz ein und schließ die Philips-App.")
    }
}

private fun wake(category: Category) = tr("Schließ die Philips-App. ") +
    if (category == Category.ONEBLADE) tr("Halt dann die Ein-Taste etwa 10 Sekunden, bis das Licht blau blinkt.") else tr("Halt dann die Ein-Taste etwa 10 Sekunden.")

@Composable
fun rememberSlow(active: Boolean): Boolean {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(active) { slow = false; if (active) { kotlinx.coroutines.delay(8_000); slow = true } }
    return slow
}

fun linkText(link: LinkState, live: Live, known: Boolean): String = when (link) {
    LinkState.Connected -> when (live.power) { Power.CHARGING -> tr("Lädt"); Power.SHAVING -> tr("Läuft"); Power.OFF -> if (live.travelLock == true) tr("Reisesperre an") else tr("Verbunden") }
    LinkState.Connecting -> tr("Verbindet …")
    LinkState.Pairing -> tr("Bestätigen")
    LinkState.Waiting, LinkState.Scanning -> tr("Sucht …")
    LinkState.TurnedOff -> tr("Bluetooth aus")
    LinkState.NeedsPermission -> tr("Erlaubnis fehlt")
    is LinkState.Failed -> tr("Nicht verbunden")
    LinkState.NoBluetooth, LinkState.Idle -> if (known) tr("Nicht verbunden") else tr("Verbinden")
}

class HomeActions(
    val open: (Screen) -> Unit = {},
    val sheet: (Sheet) -> Unit = {},
    val history: () -> Unit = {},
    val use: (Blade) -> Unit = {},
    val cards: (List<HomeCard>) -> Unit = {},
    val cleaned: () -> Unit = {},
    val rate: (Shave, Cut) -> Unit = { _, _ -> },
    val arrange: (Boolean) -> Unit = {},
    val update: () -> Unit = {},
)

@Composable
fun TodayScreen(nav: Nav, onHistory: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val link by app.link.state.collectAsStateWithLifecycle()
    val live by app.link.live.collectAsStateWithLifecycle()
    val actions = remember(state.product.category) {
        HomeActions(
            open = nav::open, sheet = { nav.sheet = it }, history = onHistory, use = app.store::use,
            cards = { list -> app.store.settings { it.copy(cards = list) } },
            cleaned = { app.store.edit { it.copy(lastCleaned = System.currentTimeMillis()) } },
            rate = { s, cut -> app.store.put(s.copy(cut = if (s.cut == cut) null else cut)) },
            arrange = { nav.arranging = it },
            update = { context.startActivity(PhilipsApp.intent(context, state.product.category)) },
        )
    }
    androidx.activity.compose.BackHandler(nav.arranging) { nav.arranging = false }
    val steps = remember(state.settings, state.blades) { tourSteps(state) }
    Home(state, link, live, nav.arranging, nav.tour?.let { steps.getOrNull(it)?.spot }, actions)
}

@Composable
fun Home(state: AppState, link: LinkState, live: Live, arranging: Boolean, tour: Spot?, act: HomeActions) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val reports = remember(state.shaves, state.blades, state.profile, state.device.headRemaining, state.settings.product, state.settings.bladeId) { BladeAi.reports(state) }
    val c = C
    val list = rememberLazyListState()
    val order = remember { mutableStateListOf<HomeCard>() }
    LaunchedEffect(state.settings.cards) { if (order.toList() != state.settings.cards) { order.clear(); order.addAll(state.settings.cards) } }
    val done by rememberUpdatedState { act.cards(order.toList()) }
    val mover = remember { Mover(list, order) { done() } }
    val tick = rememberTick()
    LaunchedEffect(tour) {
        when (tour) {
            Spot.HERO, Spot.LINK -> list.animateScrollToItem(0)
            Spot.QUICK, Spot.BLADES -> {
                val at = order.filter { it != HomeCard.TODAY || state.lastShave?.let { s -> dayOf(s.start) } == java.time.LocalDate.now() }.indexOf(if (tour == Spot.QUICK) HomeCard.QUICK else HomeCard.BLADES)
                if (at >= 0) list.animateScrollToItem(2 + at, -400)
            }
            else -> Unit
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().background(c.back).moveCards(mover, arranging) { tick(); act.arrange(true) }, list,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = NavSpace + bottom),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("head") {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (arranging) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Startseite"), color = c.text, style = Type.Title)
                        Text(tr("Halten und ziehen"), color = c.soft, style = Type.Small)
                    }
                    Box(Modifier.height(44.dp).press(tr("Fertig")) { act.arrange(false) }.background(c.accent, CircleShape).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) { Text(tr("Fertig"), color = c.onAccent, style = Type.Strong) }
                } else {
                    Column(Modifier.weight(1f)) {
                        val name = state.profile.name
                        if (name.isNotBlank()) Text(greeting(""), color = c.soft, style = Type.Small)
                        Text(name.ifBlank { greeting("") }, color = c.text, style = Type.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (state.product.bluetooth) Box(Modifier.spot(Spot.LINK)) { LinkButton(link, linkText(link, live, state.device.address != null)) { act.sheet(Sheet.Connect) } }
                }
            }
        }
        item("hero") { Box(Modifier.spot(Spot.HERO)) { Hero(state, link, live, act) } }
        val update = if (state.product.bluetooth) Firmware.update(state.device.software) else null
        if (!arranging && (live.notices.isNotEmpty() || update != null)) item("notices") {
            Group {
                if (update != null) RowItem(tr("Update {0} ist da", update), tr("In der Philips-App laden"), Icons.Download, arrow = true, onClick = act.update)
                live.notices.forEach { NoticeRow(it) }
            }
        }
        val today = state.lastShave?.takeIf { dayOf(it.start) == java.time.LocalDate.now() }
        items(if (arranging || today != null) order.toList() else order.filter { it != HomeCard.TODAY }, key = { it.name }) { card ->
            val moving = mover.key == card.name
            Box(
                (if (moving) Modifier.zIndex(1f) else Modifier.animateItem())
                    .graphicsLayer { translationY = if (moving) mover.shift() else 0f; val s = if (moving) 1.03f else if (arranging) .97f else 1f; scaleX = s; scaleY = s },
            ) {
                when (card) {
                    HomeCard.QUICK -> Box(Modifier.spot(Spot.QUICK)) { QuickCard(state, act) }
                    HomeCard.BLADES -> Box(Modifier.spot(Spot.BLADES)) { BladeCard(state, reports, act) }
                    HomeCard.TODAY -> TodayCard(state, today, act)
                    HomeCard.FACTS -> Facts(state, act)
                    HomeCard.NEXT -> NextCard(state, act)
                    HomeCard.CARE -> CareCard(state, act)
                }
                if (arranging) {
                    Box(Modifier.matchParentSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {})
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(36.dp).press(tr("{0} ausblenden", card.label)) { order.remove(card); act.cards(order.toList()) }
                            .background(c.text, CircleShape), contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Close, tr("{0} ausblenden", card.label), Modifier.size(18.dp), c.back) }
                }
            }
        }
        val hidden = HomeCard.entries - order.toSet()
        if (arranging && hidden.isNotEmpty()) item("hidden") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Section(tr("Ausgeblendet"))
                Group { hidden.forEachIndexed { i, card -> if (i > 0) Line(); RowItem(card.label, icon = Icons.Plus, onClick = { order.add(card); act.cards(order.toList()) }) } }
            }
        }
    }
}

private class Mover(val list: LazyListState, val order: MutableList<HomeCard>, val onDone: () -> Unit) {
    var key by mutableStateOf<String?>(null)
    private var top by mutableFloatStateOf(0f)

    private fun info(k: String?) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k }
    private fun movable(k: Any) = order.any { it.name == k }

    fun at(y: Float): String? {
        val inside = y + list.layoutInfo.viewportStartOffset
        return list.layoutInfo.visibleItemsInfo.firstOrNull { inside >= it.offset && inside < it.offset + it.size && movable(it.key) }?.key as String?
    }

    fun start(k: String) { top = info(k)?.offset?.toFloat() ?: return; key = k }

    fun drag(dy: Float) {
        val me = info(key) ?: return
        top += dy
        val end = top + me.size
        val target = list.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != key && movable(it.key) && (it.offset > me.offset && end > it.offset + it.size / 2f || it.offset < me.offset && top < it.offset + it.size / 2f)
        }
        if (target != null) {
            val from = order.indexOfFirst { it.name == key }
            val to = order.indexOfFirst { it.name == target.key }
            if (from >= 0 && to >= 0) {
                list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
                order.add(to, order.removeAt(from))
            }
        }
        val view = list.layoutInfo
        if (top < view.viewportStartOffset + 220) list.dispatchRawDelta(-14f) else if (end > view.viewportEndOffset - 220) list.dispatchRawDelta(14f)
    }

    fun shift(): Float = info(key)?.let { top - it.offset } ?: 0f
    fun stop() { if (key != null) { key = null; onDone() } }
}

@Composable
private fun Modifier.moveCards(mover: Mover, arranging: Boolean, onStart: () -> Unit): Modifier {
    val begin by rememberUpdatedState(onStart)
    val quick by rememberUpdatedState(arranging)
    return pointerInput(mover) {
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            val key = mover.at(down.position.y) ?: return@awaitEachGesture
            val early = withTimeoutOrNull(if (quick) 180L else viewConfiguration.longPressTimeoutMillis + 100) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (early != null) return@awaitEachGesture
            begin()
            mover.start(key)
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val dy = change.position.y - change.previousPosition.y
                    change.consume()
                    if (!change.pressed) break
                    mover.drag(dy)
                }
            } finally { mover.stop() }
        }
    }
}

@Composable
private fun LinkButton(link: LinkState, label: String, onClick: () -> Unit) {
    val c = C
    val on = link == LinkState.Connected
    val busy = link in listOf(LinkState.Scanning, LinkState.Connecting, LinkState.Pairing, LinkState.Waiting)
    val fill by animateColorAsState(if (on) c.accent else c.surface, tween(500), label = "link")
    val turn = if (busy) rememberInfiniteTransition(label = "turn").animateFloat(0f, 360f, infiniteRepeatable(tween(1_200, easing = LinearEasing)), label = "turn") else null
    Box(
        Modifier.size(48.dp).press(label, onClick = onClick).semantics { contentDescription = label }.drawBehind {
            drawCircle(fill)
            val w = 2.5.dp.toPx()
            if (!on) drawCircle(c.line, size.minDimension / 2 - w / 2, style = Stroke(w))
            if (turn != null) drawArc(c.accent, turn.value, 90f, false, Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), style = Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }, contentAlignment = Alignment.Center,
    ) { Icon(if (on || busy) Icons.Bluetooth else Icons.BluetoothOff, null, Modifier.size(21.dp), if (on) c.onAccent else if (busy) c.text else c.soft) }
}

@Composable
private fun QuickCard(state: AppState, act: HomeActions) = Row(Modifier.fillMaxWidth().tile().padding(horizontal = 6.dp)) {
    Quick(Icons.ActionShave, tr("Rasieren"), Modifier.weight(1f)) { act.open(Screen.Shaving) }
    Quick(Icons.ActionBlade, state.product.category.part, Modifier.weight(1f)) { act.sheet(state.currentBlade?.let { Sheet.OneBlade(it.id) } ?: Sheet.NewBlade) }
    Quick(Icons.ActionMirror, tr("Spiegel"), Modifier.weight(1f)) { act.open(Screen.Mirror) }
    Quick(Icons.Image, tr("Fotos"), Modifier.weight(1f)) { act.open(Screen.Photos) }
}

@Composable
private fun TodayCard(state: AppState, shave: Shave?, act: HomeActions) {
    val c = C
    if (shave == null) return Group { RowItem(tr("Heutige Rasur"), tr("Erscheint, wenn du dich rasiert hast"), Icons.ThumbsUp) }
    val usual = remember(state.shaves) { state.shaves.filter { it.id != shave.id }.takeLast(7).map { it.seconds }.average().let { if (it.isNaN()) 0 else it.roundToInt() } }
    val v = Technique.verdict(shave, state.product.category, usual)
    val shaver = state.product.category == Category.SHAVER
    Column(Modifier.press(tr("Heutige Rasur")) { act.sheet(Sheet.OneShave(shave.id)) }.fillMaxWidth().tile().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (shave.byHand) tr("Heute") else tr("Heute, {0}", clock(shave.start)), color = c.soft, style = Type.Small)
                Text(v.title, color = c.text, style = Type.Head)
            }
            Thumb(Icons.ThumbsUp, tr("Schnitt war gut"), shave.cut == Cut.SMOOTH) { act.rate(shave, Cut.SMOOTH) }
            Spacer(Modifier.width(8.dp))
            Thumb(Icons.ThumbsDown, tr("Schnitt war schlecht"), shave.cut == Cut.PULLS) { act.rate(shave, Cut.PULLS) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(16.dp)) {
            Measure(tr("Dauer"), stopwatch(shave.seconds), if (usual > 0) shave.seconds / (usual * 1.5f) else null, Modifier.weight(1f))
            shave.paceScore?.let { Measure(if (shaver) tr("Druck") else tr("Tempo"), "$it %", it / 100f, Modifier.weight(1f)) }
            shave.motionScore?.let { Measure(tr("Bewegung"), "$it %", it / 100f, Modifier.weight(1f)) }
        }
        val hint = v.tip ?: if (state.product.bluetooth && shave.paceScore == null) tr("Tempo und Bewegung misst die App, wenn dein Handy beim Rasieren daneben liegt.") else null
        if (hint != null) Text(hint, Modifier.padding(top = 14.dp), c.soft, style = Type.Small)
    }
}

@Composable
private fun Measure(label: String, value: String, level: Float?, modifier: Modifier) = Column(modifier) {
    Text(value, color = C.text, style = Type.Number, maxLines = 1)
    Text(label, color = C.soft, style = Type.Small, maxLines = 1)
    if (level != null) Meter(level.coerceIn(0f, 1f), C.accent, Modifier.padding(top = 8.dp).fillMaxWidth(), 5.dp)
}

@Composable
private fun Thumb(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(44.dp).press(label, onClick = onClick).semantics { selected = on; contentDescription = label }.background(if (on) C.accent else C.raised, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), if (on) C.onAccent else C.text)
    }

@Composable
private fun BladeCard(state: AppState, reports: Map<Long, BladeAi.Report>, act: HomeActions) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Sparkles, null, Modifier.size(17.dp), C.accentText)
        Text(tr("Klingen-KI"), Modifier.weight(1f).padding(start = 8.dp), C.text, style = Type.Strong)
        IconTap(Icons.Plus, tr("Hinzufügen"), Modifier.size(40.dp)) { act.sheet(Sheet.NewBlade) }
    }
    Blades(state, reports, act)
}

@Composable
private fun Facts(state: AppState, act: HomeActions) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val c = C
    val last = state.lastShave
    Column(Modifier.weight(1f).press(tr("Letzte Rasur")) { if (last == null) act.sheet(Sheet.LogShave()) else act.sheet(Sheet.OneShave(last.id)) }.tile().height(122.dp).padding(16.dp)) {
        Text(tr("Letzte Rasur"), color = c.soft, style = Type.Small)
        Text(last?.let { stopwatch(it.seconds) } ?: "–", Modifier.padding(top = 4.dp), c.text, style = Type.Number)
        Text(last?.let { dayName(it.start) } ?: tr("Noch keine"), color = c.soft, style = Type.Small, maxLines = 1)
    }
    val week = remember(state.shaves) { weekMinutes(state.shaves) }
    Column(Modifier.weight(1f).press(tr("Diese Woche")) { act.history() }.tile().height(122.dp).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(tr("Diese Woche"), color = c.soft, style = Type.Small)
            Text("${week.sum().roundToInt()} min", color = c.text, style = Type.Small)
        }
        Spacer(Modifier.weight(1f))
        Bars(week.map { Bar("", it) }, Modifier.fillMaxWidth(), 50.dp, 6.dp, labels = false)
    }
}

@Composable
private fun NextCard(state: AppState, act: HomeActions) {
    val c = C
    val today = java.time.LocalDate.now()
    val next = remember(state.shaves, today) { Rhythm.next(state.shaves, today) }
    val shaved = remember(state.shaves) { state.shaves.map { dayOf(it.start) }.toSet() }
    val days = next?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }
    Column(Modifier.press(tr("Nächste Rasur")) { act.history() }.fillMaxWidth().tile().padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
            Text(tr("Nächste Rasur"), color = c.soft, style = Type.Small)
            Text(
                when (days) { null -> tr("Lerne noch"); 0L -> tr("Heute"); 1L -> tr("Morgen"); else -> next.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Lang.locale) },
                color = if (days == null) c.soft else c.text, style = Type.Strong,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween) {
            for (i in -3L..3L) {
                val d = today.plusDays(i)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Lang.locale).take(2), color = if (i == 0L) c.text else c.soft, style = Type.Tiny)
                    Box(
                        Modifier.padding(top = 6.dp).size(34.dp).background(if (d in shaved) c.accent else c.raised.copy(alpha = if (i < 0) .5f else 1f), CircleShape)
                            .then(if (d == next && d !in shaved) Modifier.border(2.5.dp, c.accentText, CircleShape) else Modifier), contentAlignment = Alignment.Center,
                    ) { Text("${d.dayOfMonth}", color = if (d in shaved) c.onAccent else if (i < 0) c.soft else c.text, style = Type.Tiny) }
                }
            }
        }
    }
}

@Composable
private fun CareCard(state: AppState, act: HomeActions) {
    val c = C
    val since = state.shaves.count { it.start > state.lastCleaned }
    val clean = state.lastCleaned > 0 && since == 0
    Row(Modifier.fillMaxWidth().tile().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Droplets, null, Modifier.size(22.dp), if (clean) c.accentText else c.soft)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(if (clean) tr("Sauber") else tr("Ausspülen"), color = c.text, style = Type.Strong)
            Text(if (state.lastCleaned == 0L) tr("Noch nie abgehakt") else tr("Zuletzt {0}", ago(state.lastCleaned)), color = c.soft, style = Type.Small)
        }
        if (!clean) Pill(tr("Erledigt"), false, Modifier.width(104.dp)) { act.cleaned() }
    }
}

@Composable
private fun Hero(state: AppState, link: LinkState, live: Live, act: HomeActions) {
    val c = C
    val connected = link == LinkState.Connected
    val battery = live.battery ?: state.device.battery
    val low = battery != null && battery <= 15 && live.power != Power.CHARGING && state.product.bluetooth
    val glow by animateColorAsState(if (low) c.bad else c.glow, tween(900), label = "glow")
    Box(
        Modifier.press(tr("Mein Gerät")) { act.open(Screen.Connect) }.fillMaxWidth().height(if (state.product.bluetooth) 180.dp else 198.dp).tile(RoundedCornerShape(32.dp))
            .glow(glow, c.glowPower * if (state.product.bluetooth && !connected) .75f else 1f, { Offset(it.width * .78f, it.height * .54f) }, 215.dp),
    ) {
        TopImage(state, 306.dp, Modifier.align(Alignment.TopEnd).padding(end = 40.dp, top = 16.dp))
        Column(Modifier.fillMaxHeight().padding(start = 20.dp, top = 18.dp, bottom = 18.dp)) {
            Text(state.title, Modifier.widthIn(max = 190.dp), c.text, style = Type.Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (state.product.bluetooth && !connected) Text(linkText(link, live, state.device.address != null), color = c.soft, style = Type.Small, maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (!state.product.bluetooth) { SinceShave(state, act); return@Column }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(battery?.toString() ?: "–", color = c.text, style = HeroNumber)
                Text("%", Modifier.padding(start = 5.dp, bottom = 6.dp), c.soft, style = Type.Head)
            }
            Meter((battery ?: 0) / 100f, if (low) c.bad else c.accent, Modifier.padding(top = 8.dp, bottom = 8.dp).width(130.dp))
            Text(
                when {
                    battery == null -> tr("Akku unbekannt")
                    connected && live.power == Power.CHARGING -> tr("Lädt")
                    else -> Technique.shavesLeft(battery, state.usualSeconds).let { if (it == 0) tr("Bald laden") else if (it == 1) tr("Noch 1 Rasur") else tr("Noch etwa {0} Rasuren", it) }
                }, color = c.soft, style = Type.Small, maxLines = 1,
            )
        }
    }
}

private val HeroNumber = Type.Big.copy(fontSize = Type.Number.fontSize * 1.5f, lineHeight = Type.Number.fontSize * 1.55f)

@Composable
private fun SinceShave(state: AppState, act: HomeActions) {
    val c = C
    val days = state.lastShave?.let { java.time.temporal.ChronoUnit.DAYS.between(dayOf(it.start), java.time.LocalDate.now()).toInt().coerceAtLeast(0) }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(if (days == null) tr("Los!") else if (days == 0) tr("Heute") else "$days", color = c.text, style = HeroNumber)
        if (days != null && days > 0) Text(if (days == 1) tr("Tag") else tr("Tage"), Modifier.padding(start = 6.dp, bottom = 6.dp), c.soft, style = Type.Strong)
    }
    Text(when (days) { null -> tr("Trag deine erste Rasur ein"); 0 -> tr("rasiert"); else -> tr("seit deiner Rasur") }, Modifier.widthIn(max = 180.dp).padding(bottom = 10.dp), c.soft, style = Type.Small, maxLines = 1)
    Row(
        Modifier.height(40.dp).press(tr("Rasur eintragen")) { act.sheet(Sheet.LogShave()) }.background(c.accent, CircleShape).padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Plus, null, Modifier.size(18.dp), c.onAccent)
        Text(tr("Eintragen"), Modifier.padding(start = 6.dp), c.onAccent, style = Type.Small)
    }
}

@Composable
private fun Quick(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.press(label, onClick = onClick).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(24.dp), C.text)
        Text(label, Modifier.padding(top = 5.dp), C.text, style = Type.Tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Pill(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.height(40.dp).press(text, onClick = onClick).semantics { selected = on }.background(if (on) C.accent else C.raised, CircleShape), contentAlignment = Alignment.Center) {
        Text(text, Modifier.padding(horizontal = 6.dp), if (on) C.onAccent else C.text, style = Type.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

@Composable
private fun Blades(state: AppState, reports: Map<Long, BladeAi.Report>, act: HomeActions) {
    val list = state.activeBlades
    val one = list.singleOrNull()
    if (one != null) {
        val r = reports[one.id] ?: return
        Row(Modifier.press(one.label) { act.sheet(Sheet.OneBlade(one.id)) }.fillMaxWidth().tile().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Ring(r.health, 76.dp, 7.dp, Type.Head)
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                Text(one.label, color = C.text, style = Type.Strong)
                Text(leftText(r), color = if (r.daysLeft <= 0) C.bad else C.soft, style = Type.Body)
            }
            Icon(Icons.Next, null, Modifier.size(18.dp), C.soft)
        }
        return
    }
    Row(if (list.size > 2) Modifier.horizontalScroll(rememberScrollState()) else Modifier, Arrangement.spacedBy(12.dp)) {
        list.forEach { blade ->
            val r = reports[blade.id] ?: return@forEach
            val on = blade.id == state.currentBlade?.id
            Column((if (list.size > 2) Modifier.width(156.dp) else Modifier.weight(1f)).press(blade.label) { act.sheet(Sheet.OneBlade(blade.id)) }.tile().padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Ring(r.health, 64.dp, 6.dp, Type.Strong)
                    Icon(Icons.Next, null, Modifier.size(17.dp), C.soft)
                }
                Text(blade.label, Modifier.padding(top = 10.dp), C.text, style = Type.Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(leftText(r), color = if (r.daysLeft <= 0) C.bad else C.soft, style = Type.Small, maxLines = 1)
                Pill(if (on) tr("Als Nächstes") else tr("Auswählen"), on, Modifier.padding(top = 12.dp).fillMaxWidth()) { act.use(blade) }
            }
        }
    }
}

private fun leftText(r: BladeAi.Report) = if (r.daysLeft <= 0) tr("Jetzt wechseln") else tr("Noch {0}", daysText(r.daysLeft))

@Composable
private fun NoticeRow(notice: Notice) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    RowItem(notice.title, notice.text, Icons.Warning, tint = C.warn, end = if (notice != Notice.CLEAN) null else ({
        SoftButton(tr("Erledigt")) {
            app.store.edit { it.copy(lastCleaned = System.currentTimeMillis()) }
            scope.launch { app.link.clear(notice) }
        }
    }))
}

@Composable
fun rememberPhoto(path: String?, version: Any? = null, maxSize: Int = 1600): ImageBitmap? {
    val image by produceState<ImageBitmap?>(null, path, version) {
        value = if (path == null) null else withContext(Dispatchers.IO) { Photos.load(path, maxSize)?.asImageBitmap() }
    }
    return image
}

@Composable
fun DeviceImage(state: AppState, modifier: Modifier = Modifier) {
    val app = LocalContext.current.app
    val own = rememberPhoto(app.store.devicePhoto.path.takeIf { state.settings.ownPhoto }, app.store.devicePhoto.lastModified())
    if (own != null) Image(own, state.title, modifier.widthIn(max = 150.dp), contentScale = ContentScale.Fit)
    else ProductImage(state.product.image, state.product.photo == null, state.title, modifier)
}

@Composable
fun ProductImage(image: Int, drawn: Boolean, label: String?, modifier: Modifier) =
    Image(painterResource(image), label, modifier, contentScale = ContentScale.Fit, colorFilter = if (drawn) ColorFilter.tint(C.text.copy(alpha = .78f)) else null)

@Composable
fun TopImage(state: AppState, height: Dp, modifier: Modifier = Modifier) =
    Box(modifier.fillMaxHeight().wrapContentHeight(Alignment.Top, unbounded = true)) { DeviceImage(state, Modifier.height(height)) }
