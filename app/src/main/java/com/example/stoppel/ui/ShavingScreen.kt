package com.example.stoppel.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stoppel.app
import com.example.stoppel.data.*
import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import com.example.stoppel.ble.LinkState
import com.example.stoppel.ble.Power
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private class Session {
    var startedAt by mutableLongStateOf(0L)
    var elapsed by mutableLongStateOf(0L)
    var manual by mutableStateOf(false)
    val speeds = ArrayList<Int>()
    var circles = 0
    var strokes = 0
    var samples = 0
    var good = 0
    val seconds get() = (elapsed / 1000).toInt()
}

@Composable
fun ShavingScreen(nav: Nav) {
    val app = LocalContext.current.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val link by app.link.state.collectAsStateWithLifecycle()
    val live by app.link.live.collectAsStateWithLifecycle()
    val session = remember { Session() }
    val connected = link == LinkState.Connected
    val deviceOn = connected && live.power == Power.SHAVING
    val running = deviceOn || session.manual
    val feedback = live.feedback.takeIf { deviceOn }
    val latest by rememberUpdatedState(feedback)
    val now by rememberUpdatedState(live)
    val blade = state.currentBlade

    val steps = remember(blade?.areas) { Guide.steps(blade?.areas ?: setOf(Area.FACE)) }
    val each = (state.usualMinutes * 60_000L / steps.size.coerceAtLeast(1)).coerceAtLeast(15_000L)
    val at = (session.elapsed / each).toInt().coerceAtMost(steps.lastIndex)
    val tick = rememberTick()
    LaunchedEffect(at) { if (at > 0 && state.settings.guide) tick() }

    KeepAwake()
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        if (session.startedAt == 0L) session.startedAt = System.currentTimeMillis()
        var mark = SystemClock.elapsedRealtime()
        while (true) {
            delay(200)
            val time = SystemClock.elapsedRealtime()
            session.elapsed += time - mark
            mark = time
            if (now.power == Power.SHAVING) {
                now.speed?.let(session.speeds::add)
                when (now.motion) { 1 -> session.circles++; 2 -> session.strokes++ }
            }
            latest?.let { session.samples++; if (it.good) session.good++ }
        }
    }
    LaunchedEffect(deviceOn) { if (deviceOn) session.manual = false }

    fun finish() {
        if (session.seconds < 5) { nav.back(); return }
        val shave = Shave(
            id = session.startedAt, start = session.startedAt, seconds = session.seconds, bladeId = blade?.id,
            paceScore = if (session.samples >= 25) (session.good * 100f / session.samples).roundToInt() else null,
            motionScore = if (session.circles + session.strokes >= 25) session.circles * 100 / (session.circles + session.strokes) else Technique.steady(session.speeds),
        )
        app.store.finish(shave)
        nav.back()
    }

    var leaving by remember { mutableStateOf(false) }
    fun leave() { if (session.seconds >= 20) leaving = true else nav.back() }
    BackHandler { leave() }
    if (leaving) Dialog(tr("Rasur beenden?"), tr("Speichern"), { leaving = false }, { leaving = false; finish() }) {
        SoftButton(tr("Verwerfen"), Modifier.fillMaxWidth(), Icons.Trash, C.bad) { leaving = false; nav.back() }
    }

    val c = C
    val glow by animateColorAsState(if (feedback?.good == false) c.warn else c.glow, tween(500), label = "glow")
    val power by animateFloatAsState(if (running) .55f else .20f, tween(700), label = "power")
    Column(
        Modifier.fillMaxSize().glow(glow, power * if (c.dark) 1f else .8f, { Offset(it.width / 2, it.height * .30f) }, 340.dp).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Icons.Back, tr("Zurück"), onClick = ::leave)
            Text(tr("Rasur"), Modifier.weight(1f), c.text, style = Type.Strong, textAlign = TextAlign.Center)
            Spacer(Modifier.width(48.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(stopwatch(session.seconds), color = c.text, style = Type.Huge)
        Text(
            feedback?.text ?: when { running -> tr("Läuft"); session.elapsed > 0 -> tr("Pause"); connected -> tr("Gerät einschalten"); else -> tr("Bereit") },
            color = if (feedback?.good == false) c.warn else c.soft, style = Type.Strong,
        )
        Box(Modifier.padding(top = 22.dp).height(16.dp).width(220.dp), contentAlignment = Alignment.CenterStart) {
            if (feedback != null) {
                val at by animateFloatAsState(feedback.position.coerceIn(0f, 1f), spring(stiffness = 120f), label = "at")
                Box(Modifier.fillMaxWidth().height(6.dp).background(c.raised, CircleShape))
                Box(Modifier.offset(x = 204.dp * at).size(16.dp).background(if (feedback.good) c.accent else c.warn, CircleShape))
            }
        }
        if (state.settings.guide && steps.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                steps.indices.forEach { i -> Meter(if (session.elapsed == 0L) 0f else ((session.elapsed - i * each).toFloat() / each).coerceIn(0f, 1f), c.accent, Modifier.weight(1f), 5.dp) }
            }
            Text(steps[at].title, Modifier.padding(top = 18.dp), c.text, style = Type.Head)
            Text(steps[at].tip, Modifier.padding(top = 4.dp), c.soft, style = Type.Body, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (session.elapsed == 0L) {
                Box(Modifier.align(Alignment.CenterHorizontally)) { Chip(if (state.settings.guide) tr("Anleitung an") else tr("Anleitung aus"), state.settings.guide) { app.store.settings { it.copy(guide = !it.guide) } } }
                if (state.activeBlades.size > 1) {
                    Row(Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        state.activeBlades.forEach { b -> Chip(b.label, b.id == blade?.id) { app.store.use(b) } }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp), Arrangement.spacedBy(12.dp)) {
            if (deviceOn) MainButton(tr("Fertig"), icon = Icons.Check, onClick = ::finish)
            else {
                MainButton(if (running) tr("Pause") else if (session.elapsed > 0) tr("Weiter") else tr("Starten"), Modifier.weight(1f), if (running) Icons.Pause else Icons.Play) {
                    session.manual = !session.manual
                }
                if (session.elapsed > 0) SoftButton(tr("Fertig"), Modifier.height(54.dp).weight(1f), Icons.Check, onClick = ::finish)
            }
        }
    }
}

@Composable
fun KeepAwake() {
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
