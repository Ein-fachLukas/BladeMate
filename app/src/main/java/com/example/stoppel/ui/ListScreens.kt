package com.example.stoppel.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stoppel.app
import com.example.stoppel.data.*

import com.example.stoppel.ble.LinkState
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SheetHost(nav: Nav, sheet: Sheet) {
    val app = LocalContext.current.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val close = { nav.sheet = null }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = close,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = C.surface,
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 8.dp).size(40.dp, 4.dp).background(C.raised, CircleShape)) },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (sheet) {
                is Sheet.OneBlade -> BladeSheet(state, sheet.id, close)
                Sheet.NewBlade -> NewBladeSheet(state, close)
                is Sheet.OneShave -> ShaveSheet(state, sheet.id, { nav.sheet = Sheet.OneShave(it) }, close)
                is Sheet.LogShave -> LogSheet(state, sheet.daysAgo, close) { close(); nav.open(Screen.Shaving) }
                Sheet.Connect -> {
                    ConnectPanel(app, boxed = false)
                    SoftButton(tr("Gerätedaten"), Modifier.fillMaxWidth()) { close(); nav.open(Screen.Connect) }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String, onDelete: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), C.text, style = Type.Head)
        if (onDelete != null) IconTap(Icons.Trash, tr("Entfernen"), tint = C.soft, onClick = onDelete)
    }
}

@Composable
private fun BladeSheet(state: AppState, id: Long, onClose: () -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val blade = state.activeBlades.firstOrNull { it.id == id }
    if (blade == null) { LaunchedEffect(Unit) { onClose() }; return }
    val r = remember(state) { BladeAi.report(state, blade) }
    val part = state.product.category.part
    val current = blade.id == state.currentBlade?.id
    var tuning by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf(false) }
    if (tuning) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Icons.Back, tr("Zurück")) { tuning = false }
            Text(tr("Anpassen"), Modifier.weight(1f).padding(start = 4.dp), C.text, style = Type.Head)
            if (state.activeBlades.size > 1) IconTap(Icons.Trash, tr("Entfernen"), tint = C.soft) { removing = true }
        }
        Text(tr("Benutze ich für"), color = C.soft, style = Type.Small)
        AreaToggle(blade.areas) { app.store.setAreas(blade, it) }
        SlideItem(tr("Stand korrigieren"), "${r.health} %", r.health.toFloat(), 0f..100f, 0) { app.store.setBlade(blade.id, it.roundToInt()) }
        MainButton(tr("Fertig")) { tuning = false }
    } else {
        SheetTitle(blade.label)
        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Ring(r.health, 148.dp, 12.dp, Type.Big)
            Text(if (r.daysLeft <= 0) tr("Jetzt wechseln") else tr("Noch etwa {0}", daysText(r.daysLeft)), Modifier.padding(top = 14.dp), C.text, style = Type.Strong)
            Text(r.signals.firstOrNull() ?: tr("{0} {1}, {2} Minuten", r.shaves, if (r.shaves == 1) tr("Rasur") else tr("Rasuren"), r.usedMinutes), color = C.soft, style = Type.Small, textAlign = TextAlign.Center)
        }
        if (!current) MainButton(tr("Als Nächstes benutzen")) { app.store.use(blade); onClose() }
        val fresh = tr("{0} {1} eingesetzt", state.product.category.partGender, part)
        if (current && r.health < 25) MainButton(fresh) { replacing = true } else SoftButton(fresh, Modifier.fillMaxWidth()) { replacing = true }
        SoftButton(tr("Anpassen"), Modifier.fillMaxWidth(), Icons.Settings) { tuning = true }
    }
    if (replacing) Confirm(tr("{0} gewechselt?", part), tr("{0} startet wieder bei 100 %.", blade.label), tr("Ja, gewechselt"), { replacing = false }) {
        app.store.replaceBlade(blade)
        if (current && app.link.state.value == LinkState.Connected) scope.launch { app.link.resetBlade() }
        onClose()
    }
    if (removing) Confirm(tr("{0} entfernen?", blade.label), tr("Deine Rasuren bleiben im Verlauf."), tr("Entfernen"), { removing = false }) { app.store.removeBlade(blade); onClose() }
}

@Composable
private fun NewBladeSheet(state: AppState, onClose: () -> Unit) {
    val app = LocalContext.current.app
    var areas by remember { mutableStateOf((Area.entries.toSet() - state.activeBlades.flatMap { it.areas }.toSet()).ifEmpty { setOf(Area.BODY) }) }
    val old = state.activeBlades.filter { areas.containsAll(it.areas) }
    SheetTitle(tr("Wofür ist sie?"))
    AreaToggle(areas) { areas = it }
    if (old.isNotEmpty()) Text(tr("Ersetzt {0}", old.joinToString(tr(" und ")) { it.label }), color = C.soft, style = Type.Small)
    MainButton(tr("Hinzufügen")) {
        val same = old.firstOrNull { it.areas == areas }
        old.filter { it != same }.forEach(app.store::removeBlade)
        if (same != null) app.store.replaceBlade(same) else app.store.addBlade(areas)
        onClose()
    }
}

@Composable
private fun ShaveSheet(state: AppState, id: Long, onOther: (Long) -> Unit, onClose: () -> Unit) {
    val app = LocalContext.current.app
    val shave = state.shaves.firstOrNull { it.id == id }
    if (shave == null) { LaunchedEffect(Unit) { onClose() }; return }
    var asking by remember { mutableStateOf(false) }
    fun change(edit: (Shave) -> Shave) = app.store.put(edit(shave))
    SheetTitle(dayName(shave.start) + if (shave.byHand) "" else ", ${clock(shave.start)}") { asking = true }
    val sameDay = state.shaves.filter { dayOf(it.start) == dayOf(shave.start) }
    if (sameDay.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { sameDay.forEach { s -> Chip(clock(s.start), s.id == id) { onOther(s.id) } } }
    Row(Modifier.fillMaxWidth()) {
        Stat(stopwatch(shave.seconds), tr("Minuten"), Modifier.weight(1f))
        shave.paceScore?.let { Stat("$it %", if (state.product.category == Category.SHAVER) tr("Druck") else tr("Tempo"), Modifier.weight(1f)) }
        shave.motionScore?.let { Stat("$it %", tr("Bewegung"), Modifier.weight(1f)) }
        if (shave.paceScore == null) shave.avgCurrentMa?.let { Stat("$it mA", tr("Motorlast"), Modifier.weight(1f)) }
    }
    Text(tr("Schnitt"), color = C.soft, style = Type.Small)
    Choice(Cut.entries.map { it to it.label }, shave.cut) { v -> change { it.copy(cut = v) } }
    Text(tr("Haut danach"), color = C.soft, style = Type.Small)
    Choice(Skin.entries.map { it to it.label }, shave.skin) { v -> change { it.copy(skin = v) } }
    if (state.activeBlades.size > 1) {
        Text(state.product.category.part, color = C.soft, style = Type.Small)
        Choice(state.activeBlades.map { it.id to it.label }, shave.bladeId) { v -> change { it.copy(bladeId = v) } }
    }
    MainButton(tr("Fertig"), Modifier.padding(top = 6.dp), onClick = onClose)
    if (asking) Confirm(tr("Rasur löschen?"), tr("Sie zählt dann auch für die KI nicht mehr."), tr("Löschen"), { asking = false }) { onClose(); app.store.remove(id) }
}

@Composable
fun PercentPicker(value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Ring(value, 84.dp, 8.dp, Type.Strong)
        Column(Modifier.padding(start = 18.dp)) { SlideItem(tr("Noch übrig"), "$value %", value.toFloat(), 0f..100f, 0) { onChange(it.roundToInt()) } }
    }
}

@Composable
fun HistoryScreen(nav: Nav) {
    val app = LocalContext.current.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val habits = remember(state.shaves) { Habits.read(state.shaves) }
    val labels = remember(state.blades) { state.blades.associate { it.id to it.label } }
    val last = remember(state.shaves) { state.shaves.sortedByDescending { it.start }.take(3) }

    Page(tr("Verlauf"), bottom = NavSpace, action = { IconTap(Icons.Plus, tr("Rasur eintragen")) { nav.sheet = Sheet.LogShave() } }) {
        item("month") { Box(Modifier.spot(Spot.MONTH)) { Month(state) { nav.sheet = it } } }
        if (last.isEmpty()) {
            item { SoftButton(tr("Aus der Philips-App holen"), Modifier.fillMaxWidth(), Icons.Download) { nav.open(Screen.Import) } }
            return@Page
        }
        if (habits != null) item("habits") {
            Row(Modifier.fillMaxWidth().tile().padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
                val rhythm = habits.everyDays?.let { if (it < 1.3) tr("Täglich") else tr("Alle {0} Tage", "%.1f".format(Lang.locale, it).removeSuffix(",0").removeSuffix(".0")) }
                val usual = habits.weekday?.getDisplayName(java.time.format.TextStyle.FULL, Lang.locale) ?: habits.daytime?.replaceFirstChar { it.uppercase() }
                rhythm?.let { Fact(tr("Rhythmus"), it, Modifier.weight(1f)) }
                usual?.let { Fact(tr("Meistens"), it, Modifier.weight(1f)) }
                Fact(tr("Dauer"), "${stopwatch(habits.averageSeconds)} min", Modifier.weight(1f))
            }
        }
        item("shaves") {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
                last.forEach { s ->
                    Column(Modifier.weight(1f).fillMaxHeight().press(tr("Rasur {0}", dayName(s.start))) { nav.sheet = Sheet.OneShave(s.id) }.tile(RoundedCornerShape(24.dp)).padding(14.dp)) {
                        Text(dayName(s.start), color = C.soft, style = Type.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stopwatch(s.seconds), Modifier.padding(top = 4.dp), C.text, style = Type.Head, maxLines = 1)
                        labels[s.bladeId]?.takeIf { labels.size > 1 }?.let { Text(it, color = C.soft, style = Type.Tiny, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                repeat(3 - last.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Text(label, color = C.soft, style = Type.Tiny, maxLines = 1)
    Text(value, Modifier.padding(top = 2.dp), C.text, style = Type.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Month(state: AppState, onSheet: (Sheet) -> Unit) {
    val c = C
    val today = LocalDate.now()
    var first by remember { mutableStateOf(today.withDayOfMonth(1)) }
    val byDay = remember(state.shaves) { state.shaves.groupBy { dayOf(it.start) } }
    val next = remember(state.shaves, today) { Rhythm.next(state.shaves, today) }
    val here = remember(byDay, first) { byDay.count { (d, _) -> d.year == first.year && d.month == first.month } }
    Column(Modifier.fillMaxWidth().tile().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 6.dp)) {
                Text(first.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Lang.locale)), color = c.text, style = Type.Strong)
                Text(when (here) { 0 -> tr("Keine Rasur"); 1 -> tr("1 Rasurtag"); else -> tr("{0} Rasurtage", here) }, color = c.soft, style = Type.Small)
            }
            IconTap(Icons.Back, tr("Voriger Monat")) { first = first.minusMonths(1) }
            IconTap(Icons.Next, tr("Nächster Monat"), tint = if (first < today.withDayOfMonth(1)) c.text else c.soft.copy(alpha = .4f)) { if (first < today.withDayOfMonth(1)) first = first.plusMonths(1) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) { listOf(tr("Mo"), tr("Di"), tr("Mi"), tr("Do"), tr("Fr"), tr("Sa"), tr("So")).forEach { Text(it, Modifier.weight(1f), c.soft, style = Type.Tiny, textAlign = TextAlign.Center) } }
        Habits.month(first).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { d ->
                    val done = d?.let { byDay[it] }
                    val past = d != null && !d.isAfter(today)
                    Box(Modifier.weight(1f).height(46.dp).then(if (past) Modifier.press("${d?.dayOfMonth}.") {
                        val s = done?.lastOrNull()
                        onSheet(if (s != null) Sheet.OneShave(s.id) else Sheet.LogShave(java.time.temporal.ChronoUnit.DAYS.between(d, today).toInt()))
                    } else Modifier), contentAlignment = Alignment.Center) {
                        if (d != null) Box(
                            Modifier.size(38.dp).background(if (done != null) c.accent else if (d == today) c.raised else Color.Transparent, CircleShape)
                                .then(if (d == next && done == null) Modifier.border(2.dp, c.accentText, CircleShape) else Modifier), contentAlignment = Alignment.Center,
                        ) { Text("${d.dayOfMonth}", color = if (done != null) c.onAccent else if (past) c.text else c.soft, style = Type.Small) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogSheet(state: AppState, daysAgo: Int, onClose: () -> Unit, onTimer: () -> Unit) {
    val app = LocalContext.current.app
    var days by remember { mutableIntStateOf(daysAgo) }
    var minutes by remember { mutableIntStateOf(state.usualMinutes) }
    var blade by remember { mutableStateOf(state.currentBlade?.id) }
    var cut by remember { mutableStateOf<Cut?>(null) }
    SheetTitle(tr("Rasur eintragen"))
    Choice(listOf(0 to tr("Heute"), 1 to tr("Gestern"), 2 to tr("Früher")), days.coerceAtMost(2)) { days = it }
    if (days >= 2) SlideItem(tr("Wann"), tr("Vor {0} Tagen", days), days.toFloat(), 2f..maxOf(30f, daysAgo.toFloat()), 0) { days = it.roundToInt() }
    SlideItem(tr("Dauer"), "$minutes min", minutes.toFloat(), 1f..30f, 28) { minutes = it.roundToInt() }
    if (state.activeBlades.size > 1) {
        Text(state.product.category.part, color = C.soft, style = Type.Small)
        Choice(state.activeBlades.map { it.id to it.label }, blade) { blade = it }
    }
    Text(tr("Wie war der Schnitt?"), color = C.soft, style = Type.Small)
    Choice(Cut.entries.map { it to it.label }, cut) { cut = if (cut == it) null else it }
    MainButton(tr("Eintragen"), Modifier.padding(top = 6.dp), Icons.Check) {
        val at = System.currentTimeMillis() - days * 86_400_000L - minutes * 60_000L
        app.store.put(Shave(id = at, start = at, seconds = minutes * 60, bladeId = blade, cut = cut, byHand = true))
        onClose()
    }
    SoftButton(tr("Lieber mitstoppen"), Modifier.fillMaxWidth(), onClick = onTimer)
}
