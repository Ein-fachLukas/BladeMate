package com.example.stoppel.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stoppel.app
import com.example.stoppel.data.*
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import com.example.stoppel.R
import com.example.stoppel.ble.LinkState
import kotlinx.coroutines.delay

private enum class Step { HELLO, MODEL, FIND, BLADES }

@Composable
fun Setup() {
    val app = LocalContext.current.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val adding = remember { state.garage.isNotEmpty() && state.blades.isEmpty() && state.shaves.isEmpty() }
    val first = if (adding) Step.MODEL else Step.HELLO
    var step by remember { mutableStateOf(first) }
    fun back() { if (adding && step == Step.MODEL) app.link.change { app.store.removeGear() } else step = when (step) { Step.FIND, Step.BLADES -> { app.link.stopScan(); Step.MODEL }; else -> Step.HELLO } }
    BackHandler(adding || step != Step.HELLO) { back() }

    val c = C
    val inset = WindowInsets.safeDrawing.asPaddingValues()
    val y by animateFloatAsState(when (step) { Step.HELLO -> .36f; Step.FIND -> .42f; else -> .12f }, tween(900), label = "y")
    Column(
        Modifier.fillMaxSize().background(c.back)
            .glow(c.glow, c.glowPower, { Offset(it.width * .5f, it.height * y) }, 330.dp)
            .padding(top = inset.calculateTopPadding(), bottom = inset.calculateBottomPadding()),
    ) {
        Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp)) {
            if (step == Step.HELLO) {
                val english = Lang.current == Language.EN
                Box(Modifier.align(Alignment.CenterEnd).height(44.dp).press(if (english) "Deutsch" else "English") { app.store.settings { it.copy(language = if (english) Language.DE else Language.EN) } }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(if (english) "Deutsch" else "English", color = c.soft, style = Type.Small) }
            }
            if (step != Step.HELLO) IconTap(if (adding && step == first) Icons.Close else Icons.Back, tr("Zurück"), onClick = ::back) }
        AnimatedContent(
            step, Modifier.weight(1f),
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(380)) { it / 3 * side } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(300)) { -it / 4 * side } + fadeOut(tween(180)))
            }, label = "setup",
        ) { page ->
            when (page) {
                Step.HELLO -> Hello(state) { step = Step.MODEL }
                Step.FIND -> Find(state, onDone = { step = Step.BLADES }, onLater = { step = Step.BLADES })
                Step.MODEL -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Headline(if (adding) tr("Welches Gerät kommt dazu?") else tr("Welches Gerät hast du?"), tr("Die Modellnummer steht unten am Griff."))
                    Group { RowItem(tr("Per Bluetooth suchen"), tr("Die App erkennt dein Gerät selbst"), Icons.Search, arrow = true, onClick = { step = Step.FIND }) }
                    ModelSearch { step = if (it.bluetooth) Step.FIND else Step.BLADES }
                    Spacer(Modifier.height(24.dp))
                }
                Step.BLADES -> MyBlades(state) { app.store.settings { it.copy(setup = SETUP) } }
            }
        }
    }
}

@Composable
private fun Headline(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = C.text, style = Type.Title, textAlign = TextAlign.Center)
        Text(text, Modifier.padding(top = 8.dp), C.soft, style = Type.Body, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Hello(state: AppState, onNext: () -> Unit) {
    val app = LocalContext.current.app
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedVisibility(shown, Modifier.weight(1f), enter = slideInVertically(tween(900, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(700))) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
                val h = minOf(maxHeight, 420.dp)
                Image(painterResource(R.drawable.device_silver), null, Modifier.offset(x = -h * .29f, y = h * .06f).height(h * .80f).graphicsLayer { rotationZ = -9f }, contentScale = ContentScale.Fit)
                Image(painterResource(R.drawable.device_intimate), null, Modifier.offset(x = h * .29f, y = h * .06f).height(h * .80f).graphicsLayer { rotationZ = 9f }, contentScale = ContentScale.Fit)
                Image(painterResource(R.drawable.device_pro), null, Modifier.height(h * .97f), contentScale = ContentScale.Fit)
            }
        }
        AnimatedVisibility(shown, enter = slideInVertically(tween(700, 300)) { it / 2 } + fadeIn(tween(600, 300))) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Headline(greeting(state.profile.name), tr("Willkommen bei BladeMate"))
                Field(state.profile.name, tr("Dein Vorname")) { v -> app.store.profile { it.copy(name = v.take(20).trimStart()) } }
                MainButton(tr("Los geht’s"), Modifier.padding(top = 14.dp, bottom = 20.dp), onClick = onNext)
            }
        }
    }
}

@Composable
private fun Find(state: AppState, onDone: () -> Unit, onLater: () -> Unit) {
    val app = LocalContext.current.app
    val link by app.link.state.collectAsStateWithLifecycle()
    val found by app.link.found.collectAsStateWithLifecycle()
    var refused by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> refused = !r.values.all { it }; if (!refused) app.link.scan() }
    val context = LocalContext.current
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { app.link.scan() }
    var searched by remember { mutableStateOf(false) }
    fun search() = when {
        refused && !app.link.hasPermission() -> context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
        !app.link.hasPermission() -> permission.launch(app.link.permissions())
        link == LinkState.TurnedOff -> enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        else -> app.link.scan()
    }
    val busy = link in listOf(LinkState.Scanning, LinkState.Connecting, LinkState.Pairing, LinkState.Waiting)
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { if (refused && app.link.hasPermission()) { refused = false; app.link.scan() }; onPauseOrDispose { } }
    LaunchedEffect(Unit) { if (!busy && link != LinkState.Connected) { if (app.link.hasPermission()) app.link.scan() else permission.launch(app.link.permissions()) } }
    LaunchedEffect(link) { if (link == LinkState.Scanning) { refused = false; searched = true } }
    LaunchedEffect(link) { if (link == LinkState.Connected) { delay(1_200); onDone() } }

    val slow = rememberSlow((link == LinkState.Scanning && found.isEmpty()) || link == LinkState.Waiting)
    val (title, text) = linkGuide(link, state, found.size, slow, searched)
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Headline(title, if (refused) tr("Erlaube in den Einstellungen unter Berechtigungen „Geräte in der Nähe“.") else text)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (busy) Radar()
            val seen = when (link) {
                LinkState.Connected, LinkState.Connecting, LinkState.Pairing -> state.product
                else -> found.firstOrNull()?.let { Catalog.find(it.name) }
            }
            AnimatedContent(seen, transitionSpec = { (fadeIn(tween(500)) + scaleIn(tween(500), .92f)) togetherWith fadeOut(tween(250)) }, label = "seen") { p ->
                ProductImage(p?.image ?: Category.ONEBLADE.outline, p?.photo == null, null, Modifier.padding(vertical = 14.dp).heightIn(max = 290.dp).fillMaxHeight())
            }
        }
        if (link == LinkState.Scanning || link == LinkState.Idle) found.take(3).forEach { f ->
            Row(Modifier.padding(bottom = 10.dp).fillMaxWidth().tile().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Catalog.find(f.name)?.short ?: f.name, color = C.text, style = Type.Strong)
                    Text("${f.name.removePrefix("Philips ")}, ${f.where.replaceFirstChar { it.lowercase() }}", color = C.soft, style = Type.Small)
                }
                Box(Modifier.height(44.dp).press(tr("Verbinden")) { app.link.choose(f) }.background(C.accent, CircleShape).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { Text(tr("Verbinden"), color = C.onAccent, style = Type.Strong) }
            }
        }
        if (link == LinkState.Connected) MainButton(tr("Weiter"), onClick = onDone)
        else if (!busy) MainButton(if (link == LinkState.TurnedOff) tr("Bluetooth einschalten") else if (refused) tr("Einstellungen öffnen") else if (link is LinkState.Failed || searched) tr("Noch mal suchen") else tr("Gerät suchen"), onClick = ::search)
        Box(Modifier.height(60.dp).press(tr("Später verbinden"), onClick = { app.link.stopScan(); onLater() }).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            if (link != LinkState.Connected) Text(tr("Später verbinden"), color = C.text, style = Type.Strong)
        }
    }
}

@Composable
private fun Radar() {
    val t by rememberInfiniteTransition(label = "radar").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "radar")
    val color = C.accent
    Box(Modifier.fillMaxSize().drawBehind {
        repeat(3) { i ->
            val p = (t + i / 3f) % 1f
            drawCircle(color.copy(alpha = (1 - p) * .8f), size.minDimension * (.18f + .42f * p), style = Stroke(1.5.dp.toPx()))
        }
    })
}

@Composable
fun ModelSearch(onPick: (Product) -> Unit) {
    val app = LocalContext.current.app
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(app.store.state.value.product.category) }
    val blank = query.isBlank()
    val hits = remember(query, kind) { Catalog.search(query).let { l -> if (blank) l.filter { it.second.category == kind } else l } }
    Field(query, tr("Modellnummer, zum Beispiel QP4530"), code = true) { query = it.take(24) }
    if (blank) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Category.entries.forEach { k -> Chip(k.label, k == kind) { kind = k } } }
    if (hits.isEmpty()) {
        Note(tr("Dieses Modell kenne ich nicht. Prüf die Nummer oder wähl dein Gerät aus der Liste."))
        SoftButton(tr("Liste zeigen"), Modifier.fillMaxWidth()) { query = "" }
    } else Group {
        hits.forEachIndexed { i, (label, product) ->
            if (i > 0) Line()
            Row(Modifier.fillMaxWidth().press(label) { app.store.settings { it.copy(product = product.id) }; if (!product.bluetooth) app.link.off(); onPick(product) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) { ProductImage(product.image, product.photo == null, null, Modifier.height(60.dp)) }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(label, color = C.text, style = Type.Strong)
                    Text(if (label == product.name) product.models else product.name, color = C.soft, style = Type.Small)
                    Text(if (product.bluetooth) tr("Verbindet sich per Bluetooth") else tr("Ohne Bluetooth, du trägst selbst ein"), color = if (product.bluetooth) C.accentText else C.soft, style = Type.Small)
                }
                Icon(Icons.Next, null, Modifier.size(18.dp), C.soft)
            }
        }
    }
}

@Composable
private fun MyBlades(state: AppState, onDone: () -> Unit) {
    val app = LocalContext.current.app
    val live by app.link.live.collectAsStateWithLifecycle()
    val c = state.product.category
    val reports = remember(state.blades, state.shaves) { BladeAi.reports(state) }
    LaunchedEffect(Unit) { if (state.activeBlades.isEmpty()) app.store.addBlade(setOf(if (c == Category.BODY) Area.BODY else Area.FACE)) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Headline(if (c.part == tr("Klinge")) tr("Wie gut ist deine Klinge?") else tr("Wie gut ist dein {0}?", c.part), (live.headRemaining ?: state.device.headRemaining)?.let { tr("Dein Gerät meldet {0} %.", it) } ?: if (state.product.bluetooth) tr("Stell den Wert aus der Philips-App ein.") else tr("Neu eingesetzt? Dann lass 100 %. Sonst schätz grob."))
            state.activeBlades.forEachIndexed { i, blade ->
                Column(Modifier.fillMaxWidth().tile().padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Benutze ich für"), Modifier.weight(1f), C.text, style = Type.Strong)
                        if (i > 0) IconTap(Icons.Trash, tr("Entfernen"), tint = C.soft) { app.store.removeBlade(blade) }
                    }
                    AreaToggle(blade.areas, Modifier.padding(top = 10.dp, bottom = 18.dp)) { app.store.setAreas(blade, it) }
                    PercentPicker(reports[blade.id]?.health ?: 100) { app.store.setBlade(blade.id, it) }
                }
            }
            SoftButton(tr("Noch eine {0}", if (c.part == tr("Klinge")) tr("Klinge") else tr("dazu")), Modifier.fillMaxWidth(), Icons.Plus) {
                app.store.addBlade((Area.entries.toSet() - state.activeBlades.flatMap { it.areas }.toSet()).ifEmpty { setOf(Area.BODY) })
            }
            Spacer(Modifier.height(8.dp))
        }
        MainButton(tr("Fertig"), Modifier.padding(vertical = 14.dp), onClick = onDone)
    }
}
