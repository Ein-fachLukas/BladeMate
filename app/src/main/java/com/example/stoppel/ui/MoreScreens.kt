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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stoppel.app
import com.example.stoppel.data.*
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.font.FontFamily
import com.example.stoppel.Inbox
import com.example.stoppel.StoppelApp
import com.example.stoppel.ble.LinkState
import com.example.stoppel.ble.RawValue
import com.example.stoppel.remind.PhilipsApp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MoreScreen(nav: Nav) {
    val app = LocalContext.current.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val link by app.link.state.collectAsStateWithLifecycle()
    val live by app.link.live.collectAsStateWithLifecycle()
    val s = state.settings
    val c = C
    val on = listOf(s.remindShave, s.remindBlade, s.remindBattery, s.remindClean, s.remindUpdate).count { it }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    LaunchedEffect(nav.tour) {
        when (nav.tour?.let { tourSteps(state).getOrNull(it)?.spot }) {
            Spot.WIDGETS -> list.animateScrollToItem(0)
            Spot.THEME -> list.animateScrollToItem(4, -300)
            else -> Unit
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().background(c.back), list, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 20.dp, bottom = NavSpace + bottom),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("me") {
            Row(Modifier.fillMaxWidth().press(tr("Über mich")) { nav.open(Screen.Beard) }.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
                    val letter = state.profile.name.take(1).uppercase()
                    if (letter.isBlank()) Icon(Icons.User, null, Modifier.size(26.dp), c.onAccent) else Text(letter, color = c.onAccent, style = Type.Head)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(state.profile.name.ifBlank { tr("Dein Name") }, color = c.text, style = Type.Head)
                    Text(tr("Bart und Gewohnheiten"), color = c.soft, style = Type.Small)
                }
                Icon(Icons.Next, null, Modifier.size(18.dp), c.soft)
            }
        }
        item("device") {
            Box(Modifier.press(tr("Mein Gerät")) { nav.open(Screen.Connect) }.fillMaxWidth().height(104.dp).tile().glow(c.glow, c.glowPower, { Offset(it.width * .84f, it.height * .55f) }, 170.dp)) {
                TopImage(state, 210.dp, Modifier.align(Alignment.TopEnd).padding(end = 36.dp, top = 12.dp))
                Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 120.dp)) {
                    Text(state.title, color = c.text, style = Type.Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (state.product.bluetooth) linkText(link, live, true) else tr("Mein Gerät"), color = c.soft, style = Type.Small)
                }
            }
        }
        item("a") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Entry(Icons.Bell, tr("Erinnerungen"), if (on == 0) tr("Aus") else tr("{0} an", on), Modifier.weight(1f)) { nav.open(Screen.Reminders) }
                Entry(Icons.Image, tr("Fotos"), if (state.photos.isEmpty()) tr("Vergleichen") else "${state.photos.size} ${if (state.photos.size == 1) tr("Bild") else tr("Bilder")}", Modifier.weight(1f)) { nav.open(Screen.Photos) }
            }
        }
        item("b") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Entry(Icons.Grid, "Widgets", tr("Startbildschirm"), Modifier.weight(1f).spot(Spot.WIDGETS)) { nav.open(Screen.Widgets) }
                Entry(Icons.Download, tr("Daten"), tr("Import, Sicherung"), Modifier.weight(1f)) { nav.open(Screen.Backup) }
            }
        }
        item("look") { Section(tr("Aussehen")) }
        item("theme") {
            Row(Modifier.spot(Spot.THEME), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemeMode.entries.forEach { m -> ThemeCard(m, m == s.theme, Modifier.weight(1f)) { app.store.settings { it.copy(theme = m) } } }
            }
        }
        item("lang") { Section(tr("Sprache")) }
        item("language") { Choice(Language.entries.map { it to it.label }, s.language) { v -> app.store.settings { it.copy(language = v) } } }
        item("end") {
            Group(Modifier.padding(top = 4.dp)) {
                RowItem(tr("Startseite anordnen"), null, Icons.Grid, arrow = true, onClick = { nav.arranging = true; nav.home++ })
                Line()
                RowItem(tr("Hilfe"), null, Icons.Help, arrow = true, onClick = { nav.open(Screen.Help) })
                Line()
                RowItem(tr("Über BladeMate"), null, Icons.Info, arrow = true, onClick = { nav.open(Screen.About) })
            }
        }
    }
}

@Composable
private fun Entry(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.press(title, onClick = onClick).tile().padding(16.dp)) {
        Icon(icon, null, Modifier.size(24.dp), C.accentText)
        Text(title, Modifier.padding(top = 18.dp), C.text, style = Type.Strong, maxLines = 1)
        Text(text, color = C.soft, style = Type.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

@Composable
private fun ThemeCard(mode: ThemeMode, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val light = Color(0xFFF1F4F2)
    val dark = Color(0xFF0A0B0A)
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.press(mode.label, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(76.dp).clip(shape).background(if (mode == ThemeMode.DARK) dark else light).border(if (on) 2.dp else 1.dp, if (on) C.accentText else C.line, shape)) {
            if (mode == ThemeMode.SYSTEM) drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(size.width * .62f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(size.width * .38f, size.height); close() }, dark)
            val r = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
            val bar = when (mode) { ThemeMode.LIGHT -> dark; ThemeMode.DARK -> light; ThemeMode.SYSTEM -> Color(0xFF8A8F8C) }
            drawRoundRect(bar, Offset(12.dp.toPx(), 14.dp.toPx()), androidx.compose.ui.geometry.Size(size.width * .42f, 7.dp.toPx()), r)
            drawRoundRect(bar.copy(alpha = .22f), Offset(12.dp.toPx(), 32.dp.toPx()), androidx.compose.ui.geometry.Size(size.width - 24.dp.toPx(), 26.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
        }
        Text(mode.label, Modifier.padding(top = 7.dp), if (on) C.text else C.soft, style = Type.Small)
    }
}

@Composable
fun ConnectPanel(app: StoppelApp, boxed: Boolean = true) {
    val context = LocalContext.current
    val link by app.link.state.collectAsStateWithLifecycle()
    val found by app.link.found.collectAsStateWithLifecycle()
    val state by app.store.state.collectAsStateWithLifecycle()
    var refused by remember { mutableStateOf(false) }
    val known = state.device.address != null
    val blocked = refused && !app.link.hasPermission()

    fun go() = if (known) app.link.resume() else app.link.scan()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) go() else refused = true }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { go() }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { if (refused && app.link.hasPermission()) { refused = false; go() }; onPauseOrDispose { } }
    fun start(action: () -> Unit) = if (app.link.hasPermission()) action() else permission.launch(app.link.permissions())

    Column((if (boxed) Modifier.tile().padding(18.dp) else Modifier).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val slow = rememberSlow((link == LinkState.Scanning && found.isEmpty()) || link == LinkState.Waiting)
        val (title, text) = linkGuide(link, state, found.size, slow)
        Text(title, color = C.text, style = Type.Head)
        Text(if (blocked) tr("Erlaube in den Einstellungen unter Berechtigungen „Geräte in der Nähe“.") else text, Modifier.padding(bottom = 4.dp), C.soft, style = Type.Body)
        val wide = Modifier.fillMaxWidth()
        when (link) {
            LinkState.Connected -> SoftButton(tr("Trennen"), wide, Icons.BluetoothOff) { app.link.stop() }
            LinkState.Connecting, LinkState.Pairing -> SoftButton(tr("Abbrechen"), wide) { app.link.stop() }
            LinkState.Waiting -> { SoftButton(tr("Anderes Gerät suchen"), wide, Icons.Search) { app.link.scan(other = true) }; SoftButton(tr("Abbrechen"), wide) { app.link.stop() } }
            LinkState.Scanning -> SoftButton(tr("Suche beenden"), wide) { app.link.stopScan() }
            LinkState.TurnedOff -> MainButton(tr("Bluetooth einschalten")) { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            LinkState.NoBluetooth -> Unit
            else -> if (blocked) MainButton(tr("Einstellungen öffnen")) {
                context.startActivity(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            } else {
                if ((link as? LinkState.Failed)?.unpair == true) SoftButton(tr("Bluetooth-Einstellungen"), wide, Icons.Settings) { context.startActivity(Intent(SystemSettings.ACTION_BLUETOOTH_SETTINGS)) }
                if (known) MainButton(if (link is LinkState.Failed) tr("Noch mal versuchen") else tr("Verbinden")) { start(app.link::resume) } else MainButton(tr("Gerät suchen")) { start { app.link.scan() } }
                if (known && link is LinkState.Failed) SoftButton(tr("Anderes Gerät suchen"), wide, Icons.Search) { start { app.link.scan(other = true) } }
            }
        }
    }
    if (found.isNotEmpty() && (link == LinkState.Scanning || link == LinkState.Idle)) Group {
        found.forEachIndexed { i, f ->
            if (i > 0) Line()
            RowItem(Catalog.find(f.name)?.short ?: f.name, "${f.name.removePrefix("Philips ")}, ${f.where.replaceFirstChar { it.lowercase() }}", arrow = true, onClick = { app.link.choose(f) })
        }
    }
}

@Composable
fun ConnectScreen(nav: Nav) {
    val context = LocalContext.current
    val app = context.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val live by app.link.live.collectAsStateWithLifecycle()
    var forgetting by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val d = state.device
    if (picking) {
        androidx.activity.compose.BackHandler { picking = false }
        Page(tr("Welches Gerät hast du?"), { picking = false }) { item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { ModelSearch { picking = false } } } }
        return
    }
    var removing by remember { mutableStateOf(false) }
    Page(tr("Mein Gerät"), nav::back) {
        if (state.product.bluetooth) item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { ConnectPanel(app) } }
        val rows = listOfNotNull(
            (live.model ?: d.model)?.let { tr("Modell") to it },
            live.travelLock?.let { tr("Reisesperre") to if (it) tr("An") else tr("Aus") },
            (live.headRemaining ?: d.headRemaining)?.let { tr("{0} laut Gerät", state.product.category.part) to "$it %" },
            (live.charges ?: d.charges)?.let { tr("Ladevorgänge") to "$it" },
            (live.turns ?: d.turns)?.let { tr("Einschaltungen") to "$it" },
            (live.motorMinutes ?: d.motorMinutes)?.let { tr("Motorlaufzeit") to "$it min" },
            (live.software ?: d.software ?: live.firmware ?: d.firmware)?.let { "Software" to it },
        )
        if (rows.isNotEmpty()) item { Group { rows.forEachIndexed { i, (k, v) -> if (i > 0) Line(); RowItem(k, value = v) } } }
        item {
            Group {
                RowItem(tr("Name und Bild"), onClick = { nav.open(Screen.Look) }, arrow = true)
                Line()
                RowItem(tr("Modell ändern"), state.product.name, onClick = { picking = true }, arrow = true)
                if (state.product.bluetooth) {
                    Line()
                    RowItem(tr("Nach Update sehen"), null, onClick = { context.startActivity(PhilipsApp.intent(context, state.product.category)) }, arrow = true)
                    Line()
                    RowItem(tr("Diagnose"), null, onClick = { nav.open(Screen.Diagnose) }, arrow = true)
                }
                if (d.address != null) { Line(); RowItem(tr("Verbindung vergessen"), tint = C.bad, onClick = { forgetting = true }) }
            }
        }
        item { Section(tr("Weitere Geräte")) }
        item {
            Group {
                state.garage.sortedBy { it.gear }.forEach { g ->
                    RowItem(g.title, tr("Antippen zum Wechseln"), onClick = { app.link.change { app.store.activate(g.gear) } }, arrow = true)
                    Line()
                }
                RowItem(tr("Gerät hinzufügen"), icon = Icons.Plus, onClick = { nav.back(); app.link.change { app.store.addGear() } })
                if (state.garage.isNotEmpty()) { Line(); RowItem(tr("{0} entfernen", state.title), icon = Icons.Trash, tint = C.bad, onClick = { removing = true }) }
            }
        }
    }
    if (removing) Confirm(tr("{0} entfernen?", state.title), tr("Klingen und Rasuren dieses Geräts werden gelöscht."), tr("Entfernen"), { removing = false }) { nav.back(); app.link.change { app.store.removeGear() } }
    if (forgetting) Confirm(tr("Verbindung vergessen?"), tr("Dein Verlauf bleibt. Zum Verbinden musst du es neu suchen."), tr("Vergessen"), { forgetting = false }) { app.link.forget() }
}

private fun copy(context: Context, text: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("BladeMate", text))

@Composable
fun DiagnoseScreen(nav: Nav) {
    val context = LocalContext.current
    val app = context.app
    val log by app.link.log.collectAsStateWithLifecycle()
    val link by app.link.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val rows = remember { mutableStateListOf<RawValue>() }
    var busy by remember { mutableStateOf(false) }
    val mono = Type.Small.copy(fontFamily = FontFamily.Monospace)
    Page(tr("Diagnose"), nav::back) {
        item {
            Group {
                RowItem(tr("Protokoll kopieren"), tr("Hilft, wenn die Verbindung hakt"), Icons.Copy, onClick = { copy(context, (log + rows.map { "${it.service} ${it.id} ${it.flags} ${it.hex}" }).joinToString("\n")) })
                Line()
                RowItem(if (busy) tr("Lese …") else tr("Alle Werte auslesen"), tr("Ändert nichts am Gerät"), Icons.Table, onClick = {
                    if (!busy && link == LinkState.Connected) scope.launch { busy = true; rows.clear(); app.link.inspect { rows += it }; busy = false }
                })
            }
        }
        if (log.isEmpty()) item { Note(tr("Noch nichts aufgezeichnet.")) }
        items(log.takeLast(60)) { Text(it, Modifier.padding(horizontal = 4.dp), C.soft, style = mono) }
        items(rows) { r -> Text("${r.service} ${r.id} ${r.flags}  ${r.hex ?: "–"}", Modifier.padding(horizontal = 4.dp), C.text, style = mono) }
    }
}

private sealed interface ImportState {
    data object Start : ImportState
    data object Busy : ImportState
    data class Found(val entries: List<Import.Entry>) : ImportState
    data class Unknown(val outline: List<String>) : ImportState
    data class Done(val added: Int) : ImportState
}

@Composable
fun ImportScreen(nav: Nav) {
    val context = LocalContext.current
    val app = context.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val inbox by app.inbox.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var now by remember { mutableStateOf<ImportState>(ImportState.Start) }

    fun open(uri: Uri) {
        now = ImportState.Busy
        scope.launch {
            now = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    val r = Import.read(bytes)
                    if (r.entries.isEmpty()) ImportState.Unknown(r.outline) else ImportState.Found(r.entries)
                }.getOrElse { ImportState.Unknown(emptyList()) }
            }
        }
    }
    LaunchedEffect(inbox) { (inbox as? Inbox.File)?.let { app.inbox.value = null; open(it.uri) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) open(it) }

    Page(tr("Daten holen"), nav::back) {
        when (val n = now) {
            ImportState.Start -> {
                item {
                    Group {
                        listOf(
                            tr("Philips-App öffnen") to tr("Im Profil den Datenexport antippen."),
                            tr("Gerät auswählen und warten") to tr("Das kann etwas dauern."),
                            tr("Datei teilen") to tr("Teilen antippen und BladeMate wählen."),
                        ).forEachIndexed { i, (a, b) ->
                            if (i > 0) Line()
                            Row(Modifier.padding(vertical = 13.dp)) {
                                Text("${i + 1}", Modifier.width(28.dp), C.accentText, style = Type.Strong)
                                Column { Text(a, color = C.text, style = Type.Strong); Text(b, color = C.soft, style = Type.Body) }
                            }
                        }
                    }
                }
                item { MainButton(tr("Philips-App öffnen")) { context.startActivity(PhilipsApp.intent(context, state.product.category)) } }
                item { SoftButton(tr("Datei auswählen"), Modifier.fillMaxWidth(), Icons.Download) { pick.launch(arrayOf("*/*")) } }
            }
            ImportState.Busy -> item { Note(tr("Lese die Datei …")) }
            is ImportState.Found -> {
                item {
                    Row(Modifier.fillMaxWidth().tile().padding(18.dp)) {
                        Stat("${n.entries.size}", if (n.entries.size == 1) tr("Rasur") else tr("Rasuren"), Modifier.weight(1f))
                        Stat("${n.entries.sumOf { it.seconds } / 60} min", tr("insgesamt"), Modifier.weight(1f))
                    }
                }
                item {
                    Group {
                        val sample = n.entries.takeLast(4).reversed()
                        sample.forEachIndexed { i, e -> if (i > 0) Line(); RowItem("${dayName(e.start)}, ${clock(e.start)}", value = "${stopwatch(e.seconds)} min") }
                    }
                }
                item { Note(tr("Sieht das richtig aus?")) }
                item { MainButton(tr("Übernehmen"), icon = Icons.Check) { now = ImportState.Done(app.store.merge(n.entries)) } }
                item { SoftButton(tr("Andere Datei"), Modifier.fillMaxWidth()) { now = ImportState.Start } }
            }
            is ImportState.Unknown -> {
                item { Note(tr("In dieser Datei habe ich keine Rasuren erkannt."), C.text) }
                if (n.outline.isNotEmpty()) {
                    item { Note(tr("Du kannst den Aufbau kopieren und weitergeben, dann lässt sich der Import anpassen. Kopiert werden nur Feldnamen, keine persönlichen Werte.")) }
                    item { SoftButton(tr("Aufbau kopieren"), Modifier.fillMaxWidth(), Icons.Copy) { copy(context, n.outline.joinToString("\n")) } }
                }
                item { SoftButton(tr("Andere Datei"), Modifier.fillMaxWidth()) { now = ImportState.Start } }
            }
            is ImportState.Done -> {
                item { Note(if (n.added == 0) tr("Alles war schon da.") else tr("{0} {1} übernommen.", n.added, if (n.added == 1) tr("Rasur") else tr("Rasuren")), C.accentText) }
                item { MainButton(tr("Fertig")) { nav.back() } }
            }
        }
    }
}

@Composable
fun BackupScreen(nav: Nav) {
    val context = LocalContext.current
    val app = context.app
    val store = app.store
    val state by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var wiping by remember { mutableStateOf(false) }
    fun write(uri: Uri?, text: () -> String) {
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text().toByteArray()) } }.isSuccess }
            message = if (ok) tr("Datei gespeichert.") else tr("Speichern hat nicht geklappt.")
        }
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { write(it) { Codec.encode(store.state.value) } }
    val table = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { write(it) { "\uFEFF" + store.csv() } }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull() }
            message = if (text != null && text.contains("\"shaves\"") && store.import(text)) tr("Sicherung eingelesen.") else tr("Das ist keine Sicherung dieser App.")
        }
    }
    Page(tr("Daten"), nav::back) {
        message?.let { item { Note(it, C.accentText) } }
        item { MainButton(tr("Aus der Philips-App holen"), icon = Icons.Download) { nav.open(Screen.Import) } }
        item {
            Group {
                RowItem(tr("Sicherung speichern"), null, Icons.Upload, onClick = { backup.launch(tr("blademate-sicherung.json")) })
                Line()
                RowItem(tr("Sicherung einlesen"), null, Icons.Download, onClick = { restore.launch(arrayOf("*/*")) })
                Line()
                RowItem(tr("Als Tabelle speichern"), null, Icons.Table, onClick = { table.launch(tr("rasuren.csv")) })
            }
        }
        if (state.product.bluetooth) item {
            Group { SwitchItem(tr("Rasuren vom Gerät holen"), tr("Danach bekommt die Philips-App sie nicht mehr."), state.settings.importHistory) { v -> store.settings { it.copy(importHistory = v) } } }
        }
        item { Group { RowItem(tr("Alles löschen"), icon = Icons.Trash, tint = C.bad, onClick = { wiping = true }) } }
    }
    if (wiping) Confirm(tr("Wirklich alles löschen?"), tr("Verlauf, Fotos und Einstellungen sind dann weg."), tr("Alles löschen"), { wiping = false }) { app.link.stop(); nav.stack.clear(); store.wipe() }
}

@Composable
fun LookScreen(nav: Nav) {
    val context = LocalContext.current
    val store = context.app.store
    val state by store.state.collectAsStateWithLifecycle()
    val s = state.settings
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.Default) { Photos.saveDevice(context, uri, store.devicePhoto) }
            message = when { result == null -> tr("Das Bild ließ sich nicht öffnen."); result.cut -> tr("Dein Foto ist freigestellt."); else -> tr("Zum Freistellen war der Hintergrund zu unruhig. Am besten klappt ein weißes Blatt.") }
            if (result != null) store.settings { it.copy(ownPhoto = true) }
        }
    }
    fun choose() = photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    Page(tr("Name und Bild"), nav::back) {
        item { Section("Name") }
        item { Field(s.deviceName, state.product.short) { v -> store.settings { it.copy(deviceName = v.take(28)) } } }
        item { Section(tr("Gerätebild")) }
        item {
            Column(Modifier.fillMaxWidth().tile().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                DeviceImage(state, Modifier.height(180.dp))
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
                    SoftButton(tr("Eigenes Foto"), Modifier.weight(1f), Icons.Image, onClick = ::choose)
                    if (s.ownPhoto) SoftButton("Standard", Modifier.weight(1f)) { store.settings { it.copy(ownPhoto = false) } }
                }
                message?.let { Text(it, Modifier.padding(top = 12.dp), C.accentText, style = Type.Small) }
            }
        }
    }
}

@Composable
fun RemindersScreen(nav: Nav) {
    val store = LocalContext.current.app.store
    val state by store.state.collectAsStateWithLifecycle()
    val s = state.settings
    val rhythm = remember(state.shaves) { Rhythm.next(state.shaves) != null }
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { denied = !it }
    fun set(on: Boolean, change: (com.example.stoppel.data.Settings) -> com.example.stoppel.data.Settings) {
        store.settings(change)
        if (on && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    Page(tr("Erinnerungen"), nav::back) {
        if (denied) item { Note(tr("Benachrichtigungen sind für die App gesperrt. Erlaube sie in den Android-Einstellungen."), C.warn) }
        item {
            Group {
                SwitchItem(tr("Rasur"), if (rhythm) tr("Nach deinem Rhythmus") else null, s.remindShave) { v -> set(v) { it.copy(remindShave = v) } }
                if (s.remindShave && !rhythm) SlideItem(tr("Abstand"), daysText(s.shaveEveryDays), s.shaveEveryDays.toFloat(), 1f..14f, 12) { v -> store.settings { it.copy(shaveEveryDays = v.roundToInt()) } }
                Line()
                SwitchItem(tr("{0} wechseln", state.product.category.part), null, s.remindBlade) { v -> set(v) { it.copy(remindBlade = v) } }
                Line()
                SwitchItem(tr("Reinigen"), null, s.remindClean) { v -> set(v) { it.copy(remindClean = v) } }
                if (state.product.bluetooth) {
                    Line()
                    SwitchItem(tr("Akku fast leer"), null, s.remindBattery) { v -> set(v) { it.copy(remindBattery = v) } }
                    Line()
                    SwitchItem(tr("Geräte-Update"), tr("Mit Link zur Philips-App"), s.remindUpdate) { v -> set(v) { it.copy(remindUpdate = v) } }
                }
            }
        }
        item { Group { SlideItem(tr("Uhrzeit"), tr("gegen {0} Uhr", s.remindHour), s.remindHour.toFloat(), 6f..22f, 15) { v -> store.settings { it.copy(remindHour = v.roundToInt()) } } } }
    }
}

@Composable
fun BeardScreen(nav: Nav) {
    val store = LocalContext.current.app.store
    val state by store.state.collectAsStateWithLifecycle()
    val p = state.profile
    Page(tr("Über mich"), nav::back) {
        item { Section("Name") }
        item { Field(p.name, tr("Vorname")) { v -> store.profile { it.copy(name = v.take(20).trimStart()) } } }
        item { Section(tr("Barthaare")) }
        item { Choice(listOf(0 to tr("Fein"), 1 to "Normal", 2 to tr("Kräftig")), p.thickness) { v -> store.profile { it.copy(thickness = v) } } }
        item { Section(tr("Bartdichte")) }
        item { Choice(listOf(0 to tr("Licht"), 1 to "Normal", 2 to tr("Dicht")), p.density) { v -> store.profile { it.copy(density = v) } } }
        item { Group { SlideItem(tr("Rasuren pro Woche"), "${p.shavesPerWeek}", p.shavesPerWeek.toFloat(), 1f..7f, 5) { v -> store.profile { it.copy(shavesPerWeek = v.roundToInt()) } } } }
    }
}

private val topics get() = listOf(
    tr("Reinigen") to tr("Ausschalten, Schneidteil abnehmen und mit warmem Wasser ausspülen. Abschütteln und an der Luft trocknen lassen. Nicht abreiben."),
    tr("Wie benutze ich die App ohne Handy im Bad?") to tr("Tipp auf der Hauptseite bei der passenden Klinge auf Auswählen. Rasier dich dann ganz normal. Dein Gerät merkt sich die Rasur, und beim nächsten Verbinden holt die App sie ab und zählt sie für die richtige Klinge."),
    tr("Mein Gerät hat kein Bluetooth") to tr("Dann trägst du deine Rasuren selbst ein. Tipp auf der Hauptseite auf Eintragen. Die App schlägt deine übliche Dauer vor, meistens reicht also ein Tipp. Verlauf, Klingen-KI und Erinnerungen funktionieren genauso. Nur den Akku sieht die App nicht."),
    tr("Mehrere Geräte benutzen") to tr("Halt in der Leiste unten das mittlere Symbol gedrückt. Dort wechselst du das Gerät oder fügst eins hinzu. Jedes hat eigene Klingen, Rasuren und eine eigene Verbindung."),
    tr("Was macht die Klingen-KI?") to tr("Sie schätzt, wie viel deine Klinge noch hergibt. Dafür zählt sie deine Rasuren und lernt aus deinen Bewertungen. Spätestens nach vier Monaten rät sie zum Wechsel, wie Philips es empfiehlt. Scherköpfe halten bis zu zwei Jahre. Stimmt der Wert nicht, tipp die Klinge an und dann auf Anpassen."),
    tr("OneBlade-Klinge wechseln") to tr("Ausschalten, die alte Klinge an den Seiten fassen und nach oben abziehen. Die neue aufsetzen, bis sie einrastet. Danach die Klinge antippen und auf Neue Klinge eingesetzt gehen."),
    tr("Richtig führen") to tr("Flach auflegen, langsam gegen die Wuchsrichtung, wenig Druck. Für Kanten senkrecht ansetzen."),
    tr("Gereizte Haut") to tr("Nach dem Duschen ist das Haar weicher. Jede Stelle höchstens zwei Mal abfahren und danach kalt abspülen. Bleibt die Haut länger gerötet, frag in einer Hautarztpraxis nach."),
    tr("Verbindet sich nicht") to tr("Leg das Gerät neben das Handy und schalte es kurz ein. Klappt es nicht: Dein Gerät merkt sich nur ein Handy. Schließ die Philips-App ganz und entferne das Gerät in den Bluetooth-Einstellungen. Lösch dann die Kopplung am Gerät. OneBlade: Ein-Taste etwa 10 Sekunden halten, bis das Licht blau blinkt. Shaver 7000: etwa 10 Sekunden, bis das Hinweissymbol vier Mal leuchtet. Bei Rasierern mit Menü die Kopplung im Bluetooth-Menü löschen."),
)

@Composable
fun HelpScreen(nav: Nav) {
    var open by remember { mutableStateOf<String?>(null) }
    Page(tr("Hilfe"), nav::back) {
        item {
            Group {
                topics.forEachIndexed { i, (title, text) ->
                    if (i > 0) Line()
                    Column(Modifier.press { open = if (open == title) null else title }.fillMaxWidth().padding(vertical = 15.dp)) {
                        Text(title, color = C.text, style = Type.Strong)
                        AnimatedVisibility(open == title) { Text(text, Modifier.padding(top = 6.dp), C.soft, style = Type.Body) }
                    }
                }
            }
        }
        item {
            Group {
                RowItem(tr("Tour ansehen"), tr("Zeigt dir die App in einer Minute"), Icons.Play, onClick = { nav.startTour() })
            }
        }
    }
}

@Composable
fun AboutScreen(nav: Nav) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    Page(tr("Über BladeMate"), nav::back) {
        item { Group { RowItem("Version", value = version); Line(); RowItem(tr("Konto, Internet, Werbung"), value = tr("Keins davon")); Line(); RowItem(tr("Deine Daten"), value = tr("Nur auf dem Handy")) } }
        item { Section(tr("Unabhängiges Projekt")) }
        item { Column(Modifier.fillMaxWidth().tile().padding(18.dp)) { Text(tr("BladeMate kommt nicht von Philips und ist nicht mit Philips verbunden. Viele Funktionen sind an die offizielle OneBlade-App angelehnt. Philips und OneBlade sind Marken von Koninklijke Philips N.V. Die Rechte an den Gerätebildern liegen bei Philips."), color = C.text, style = Type.Body) } }
        item { Section(tr("Lizenzen")) }
        item { Group { RowItem("BladeMate", "Open Source, MIT"); Line(); RowItem("philips_shaver", tr("Bluetooth-Kennungen, mtheli, MIT")); Line(); RowItem("Figtree", tr("Schrift, SIL Open Font License")); Line(); RowItem("Lucide", tr("Symbole, ISC")); Line(); RowItem("Haze", tr("Unschärfe, Chris Banes, Apache 2.0")) } }
        item { Text(tr("Diese App ist mit AI gebaut."), Modifier.fillMaxWidth().padding(top = 8.dp), C.soft, style = Type.Tiny, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}
