package com.example.stoppel.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stoppel.app
import com.example.stoppel.data.tr
import com.example.stoppel.data.AppState
import com.example.stoppel.ui.*
import kotlin.math.roundToInt

class WidgetSettings : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val kind = WidgetHost.kindOf(this, id)
        val size = WidgetHost.sizes(this, AppWidgetManager.getInstance(this).getAppWidgetOptions(id), kind).first()
        setContent {
            val state by app.store.state.collectAsStateWithLifecycle()
            AppTheme(state.settings.theme, state.product.tint) {
                Editor(state, WidgetHost.options(this, id), kind, size) { o ->
                    WidgetHost.save(this, id, o)
                    val context = applicationContext
                    Thread { WidgetHost.draw(context, intArrayOf(id), kind) }.start()
                    setResult(Activity.RESULT_OK, result)
                    finish()
                }
            }
        }
    }
}

@Composable
private fun Editor(state: AppState, start: Options, kind: Kind, size: SizeF, onDone: (Options) -> Unit) {
    var o by remember { mutableStateOf(start) }
    val c = C
    val night = isSystemInDarkTheme()
    Column(Modifier.fillMaxSize().background(c.back).statusBarsPadding().navigationBarsPadding()) {
        val dark = o.night ?: night
        Box(
            Modifier.padding(16.dp).fillMaxWidth().height(230.dp).background(Brush.linearGradient(if (dark) listOf(Color(0xFF3A4654), Color(0xFF1B2129)) else listOf(Color(0xFFC6D5E0), Color(0xFFE9DFD2))), RoundedCornerShape(32.dp)).padding(18.dp),
            contentAlignment = Alignment.Center,
        ) { WidgetImage(state, o, kind, size, dark) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (kind != Kind.BLADES && kind != Kind.LARGE) {
                Section(tr("Form"))
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                    FormTile(null, o.form == null) { o = o.copy(form = null) }
                    Form.entries.forEach { f -> FormTile(f, o.form == f) { o = o.copy(form = f) } }
                }
            }
            if (kind != Kind.BLADES) {
                Section(tr("Inhalt"))
                Choice((if (state.product.bluetooth) Show.entries else Show.entries - Show.BATTERY).map { it to if (it == Show.BLADE) state.product.category.part else it.label }, o.show) { s -> o = o.copy(show = if (o.show == s) null else s) }
            }
            Section(tr("Stil"))
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Chip(tr("Automatisch ({0})", WidgetHost.os.label), o.os == null) { o = o.copy(os = null) }
                Os.entries.forEach { v -> Chip(v.label, o.os == v) { o = o.copy(os = v) } }
            }
            Section(tr("Farbe"))
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Chip(tr("Automatisch"), o.paint == null) { o = o.copy(paint = null) }
                (if (Build.VERSION.SDK_INT >= 31) Paint.entries else Paint.entries - Paint.PHONE).forEach { v -> Chip(v.label, o.paint == v) { o = o.copy(paint = v) } }
            }
            Section(tr("Hell oder dunkel"))
            Choice(listOf<Pair<Boolean?, String>>(null to tr("Wie Handy"), false to tr("Hell"), true to tr("Dunkel")), o.night) { v -> o = o.copy(night = v) }
            Group { SlideItem(tr("Deckkraft"), "${o.opacity} %", o.opacity.toFloat(), 0f..100f, 0) { v -> o = o.copy(opacity = v.roundToInt()) } }
            Spacer(Modifier.height(8.dp))
        }
        MainButton(tr("Übernehmen"), Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) { onDone(o) }
    }
}

@Composable
private fun FormTile(form: Form?, on: Boolean, onClick: () -> Unit) {
    val c = C
    val ink = if (on) c.accent else c.soft
    Column(Modifier.width(76.dp).press(form?.label ?: tr("Automatisch"), onClick = onClick).semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).background(if (on) c.raised else c.surface, RoundedCornerShape(24.dp)).padding(15.dp), contentAlignment = Alignment.Center) {
            if (form == null) Text("Auto", color = if (on) c.accentText else c.text, style = Type.Strong)
            else Canvas(Modifier.fillMaxSize()) {
                val p = Shapes.of(form, 0f, 0f, size.width, size.height, size.width * .28f, 2.4f).pts
                drawPath(Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }, ink)
            }
        }
        Text(form?.label ?: tr("Passend"), Modifier.padding(top = 6.dp), if (on) c.text else c.soft, style = Type.Tiny, maxLines = 1)
    }
}

@Composable
private fun WidgetImage(state: AppState, o: Options, kind: Kind, size: SizeF, night: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val picture = remember(state, o, kind, size, night) { WidgetHost.preview(context, state, o, kind, size, night).asImageBitmap() }
    Image(picture, tr("Vorschau"), modifier.widthIn(max = size.width.dp).heightIn(max = size.height.dp).aspectRatio(size.width / size.height, matchHeightConstraintsFirst = size.height > size.width * .7f), contentScale = ContentScale.Fit)
}

private val names get() = mapOf(
    Kind.OVERVIEW to (tr("Übersicht") to tr("Akku, Klinge und Startknopf")), Kind.SHAPE to (tr("Form") to tr("Ein Wert, acht Formen")), Kind.BAR to (tr("Leiste") to tr("Schmal, passt überall hin")),
    Kind.LARGE to (tr("Alles") to tr("Mit Klingen, Woche und letzter Rasur")), Kind.BLADES to (tr("Klingen") to tr("Antippen wählt die nächste")),
)

@Composable
fun WidgetsScreen(nav: Nav) {
    val context = LocalContext.current
    val state by context.app.store.state.collectAsStateWithLifecycle()
    val manager = AppWidgetManager.getInstance(context)
    var message by remember { mutableStateOf<String?>(null) }
    val can = remember { manager.isRequestPinAppWidgetSupported }
    Page("Widgets", nav::back) {
        item { Note(tr("Passt sich an {0} an. Halt ein Widget auf dem Startbildschirm gedrückt, um Form, Farbe und Inhalt zu ändern.", WidgetHost.os.label)) }
        Kind.entries.forEach { kind ->
            item(kind.name) {
                Column(Modifier.fillMaxWidth().tile().padding(18.dp)) {
                    WidgetImage(state, Options(), kind, WidgetHost.standard(kind), C.dark, Modifier.align(Alignment.CenterHorizontally))
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val (title, text) = names.getValue(kind)
                        Column(Modifier.weight(1f)) {
                            Text(title, color = C.text, style = Type.Strong)
                            Text(text, color = C.soft, style = Type.Small)
                        }
                        if (can) SoftButton(tr("Hinzufügen")) { pin(context, kind) }
                    }
                }
            }
        }
        item("tile") {
            Group {
                RowItem(tr("Schnelleinstellungen"), message ?: tr("Rasur starten, ohne die App zu suchen"), Icons.ActionShave, arrow = true, onClick = {
                    ShaveTile.add(context) { added -> message = if (added) tr("Kachel ist hinzugefügt.") else tr("Zieh die Schnelleinstellungen herunter, tipp auf Bearbeiten und zieh BladeMate nach oben.") }
                })
            }
        }
        if (!can) item { Note(tr("Halt eine freie Stelle auf dem Startbildschirm gedrückt und wähl dort Widgets, dann BladeMate.")) }
    }
}

private fun pin(context: Context, kind: Kind) {
    AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, WidgetHost.providers.getValue(kind)), null, null)
}
