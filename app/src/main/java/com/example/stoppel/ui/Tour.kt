package com.example.stoppel.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.stoppel.data.tr
import com.example.stoppel.data.AppState
import com.example.stoppel.data.HomeCard

enum class Spot(val page: Int) { HERO(1), LINK(1), QUICK(1), BLADES(1), MONTH(0), WIDGETS(2), THEME(2), NAV(1), DEVICES(1) }

enum class Gesture { TAP, HOLD, SWIPE, DRAG }

val LocalSpots = staticCompositionLocalOf<SnapshotStateMap<Spot, Rect>> { SnapshotStateMap() }

@Composable
fun Modifier.spot(spot: Spot): Modifier {
    val spots = LocalSpots.current
    return onGloballyPositioned { spots[spot] = it.boundsInRoot() }
}

class TourStep(val spot: Spot?, val icon: ImageVector, val title: String, val text: String, val gesture: Gesture = Gesture.TAP, val x: Float = .5f, val y: Float = .5f)

fun tourSteps(state: AppState): List<TourStep> = buildList {
    val bt = state.product.bluetooth
    val cards = state.settings.cards
    val name = state.profile.name
    add(TourStep(null, Icons.Play, if (name.isBlank()) tr("Willkommen!") else "Hi $name!", tr("Ich zeig dir in einer Minute, was die App kann.")))
    if (bt) add(TourStep(Spot.HERO, Icons.Trimmer, tr("Dein Gerät"), tr("Akku und Rasuren, die noch gehen."), x = .72f))
    else add(TourStep(Spot.HERO, Icons.Plus, tr("Rasur eintragen"), tr("Nach dem Rasieren hier tippen. Fertig."), x = .2f, y = .82f))
    if (bt) add(TourStep(Spot.LINK, Icons.Bluetooth, tr("Verbindung"), tr("Farbig heißt verbunden.")))
    if (HomeCard.BLADES in cards) add(
        if (state.activeBlades.size > 1) TourStep(Spot.BLADES, Icons.ActionBlade, tr("Nächste Klinge"), tr("Vor der Rasur auswählen, den Rest zählt die App."), x = .25f, y = .86f)
        else TourStep(Spot.BLADES, Icons.ActionBlade, tr("Deine Klinge"), tr("So lange hält sie noch. Mit dem Plus kommt eine zweite dazu."), x = .94f, y = .12f),
    )
    if (HomeCard.QUICK in cards) add(TourStep(Spot.QUICK, Icons.Grid, tr("Karten verschieben"), tr("Halten, ziehen, loslassen."), Gesture.DRAG))
    add(TourStep(Spot.MONTH, Icons.Clock, tr("Verlauf"), tr("Farbig heißt rasiert. Tipp auf einen Tag."), y = .6f))
    add(TourStep(Spot.WIDGETS, Icons.Grid, "Widgets", tr("Für deinen Startbildschirm, in acht Formen.")))
    add(TourStep(Spot.THEME, Icons.Sun, tr("Aussehen"), tr("Hell, dunkel oder wie dein Handy."), x = .83f, y = .4f))
    add(TourStep(Spot.NAV, Icons.ListIcon, tr("Wischen"), tr("Zieh mit dem Finger über die Leiste."), Gesture.SWIPE))
    add(TourStep(Spot.DEVICES, Icons.Trimmer, tr("Mehrere Geräte"), tr("Symbol in der Mitte halten."), Gesture.HOLD))
    add(TourStep(null, Icons.Check, tr("Das war’s!"), tr("Die Tour findest du später in der Hilfe.")))
}

@Composable
fun Tour(state: AppState, steps: List<TourStep>, index: Int, opened: Boolean, onIndex: (Int) -> Unit, onEnd: () -> Unit) {
    val step = steps.getOrNull(index) ?: return
    val c = C
    val spots = LocalSpots.current
    val density = LocalDensity.current
    val tick = rememberTick()
    val next = { tick(); if (index < steps.lastIndex) onIndex(index + 1) else onEnd() }
    val time = remember(index) { Animatable(0f) }
    LaunchedEffect(index) {
        kotlinx.coroutines.delay(450)
        while (true) { time.snapTo(0f); time.animateTo(1f, tween(if (step.gesture == Gesture.HOLD) 4_600 else 2_300, easing = LinearEasing)) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = tr("Weiter"), onClick = next)) {
        val high = constraints.maxHeight.toFloat()
        val wide = constraints.maxWidth.toFloat()
        val seen = step.spot?.let { spots[it] }?.takeIf { it.left < wide && it.right > 0 && it.width > 0 && it.height > 0 }
        val goal = with(density) { seen?.inflate(8.dp.toPx()) } ?: Rect(Offset(wide / 2, high / 2), 0f)
        val hole by animateRectAsState(goal, spring(dampingRatio = .82f, stiffness = 230f), label = "hole")
        val corner by animateFloatAsState(with(density) { if (step.spot == Spot.LINK || step.spot == Spot.NAV) goal.height / 2 else 36.dp.toPx() }, tween(300), label = "corner")
        val dim by animateFloatAsState(if (step.spot == null) .86f else .70f, tween(400), label = "dim")
        Box(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawBehind {
                drawRect(Color.Black.copy(alpha = dim))
                if (hole.width > 1f) {
                    drawRoundRect(Color.Black, hole.topLeft, hole.size, CornerRadius(corner), blendMode = BlendMode.Clear)
                    for (i in 1..5) { val g = i * 3.dp.toPx(); drawRoundRect(c.accent.copy(alpha = .20f - i * .034f), Offset(hole.left - g, hole.top - g), Size(hole.width + 2 * g, hole.height + 2 * g), CornerRadius(corner + g), style = Stroke(3.dp.toPx())) }
                    drawRoundRect(c.accent, hole.topLeft, hole.size, CornerRadius(corner), style = Stroke(1.5.dp.toPx()))
                }
            },
        )
        if (seen != null) Box(Modifier.fillMaxSize().drawBehind { if (!opened) finger(step, hole, time.value, c.accent) })

        if (step.spot == null) Cover(state, step, index == 0, next, onEnd)
        else {
            val need = with(density) { 200.dp.toPx() }
            val place = when {
                step.spot == Spot.DEVICES -> Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 90.dp)
                high - goal.bottom > need -> Modifier.align(Alignment.TopCenter).padding(top = with(density) { goal.bottom.coerceAtLeast(0f).toDp() } + 22.dp)
                goal.top > need -> Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (high - goal.top).coerceAtLeast(0f).toDp() } + 22.dp)
                else -> Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
            }
            AnimatedContent(
                step, place.padding(horizontal = 24.dp).widthIn(max = 400.dp),
                transitionSpec = { (fadeIn(tween(280, 140)) + scaleIn(spring(dampingRatio = .75f, stiffness = 350f), .9f)) togetherWith fadeOut(tween(120)) }, label = "bubble",
            ) { s -> Bubble(s, steps.indexOf(s), steps.size, next, { if (index > 0) onIndex(index - 1) }, onEnd) }
        }
    }
}

@Composable
private fun Bubble(step: TourStep, index: Int, count: Int, onNext: () -> Unit, onBack: () -> Unit, onEnd: () -> Unit) {
    val c = C
    Column(Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(30.dp)).padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                for (i in 1 until count - 1) Box(Modifier.weight(1f).height(4.dp).background(if (i <= index) c.accentText else c.raised, CircleShape))
            }
            IconTap(Icons.Close, tr("Tour beenden"), Modifier.padding(start = 6.dp), c.soft, onEnd)
        }
        Row(Modifier.padding(top = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(step.icon, null, Modifier.size(24.dp), c.onAccent) }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(step.title, color = c.text, style = Type.Head)
                Text(step.text, Modifier.padding(top = 2.dp), c.soft, style = Type.Small)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconTap(Icons.Back, tr("Zurück"), tint = c.soft, onClick = onBack)
            Row(Modifier.height(46.dp).press(tr("Weiter"), onClick = onNext).background(c.accent, CircleShape).padding(start = 22.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Weiter"), color = c.onAccent, style = Type.Strong)
                Icon(Icons.Next, null, Modifier.padding(start = 6.dp).size(18.dp), c.onAccent)
            }
        }
    }
}

@Composable
private fun Cover(state: AppState, step: TourStep, first: Boolean, onNext: () -> Unit, onEnd: () -> Unit) {
    val dark = colors(true, state.product.tint)
    val rise = remember(first) { Animatable(0f) }
    LaunchedEffect(first) { rise.animateTo(1f, spring(dampingRatio = .72f, stiffness = 90f)) }
    val float by rememberInfiniteTransition(label = "float").animateFloat(-1f, 1f, infiniteRepeatable(tween(2_400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float")
    Column(
        Modifier.fillMaxSize().glow(dark.glow, dark.glowPower, { Offset(it.width / 2, it.height * .36f) }, 320.dp).systemBarsPadding().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 40.dp, bottom = 20.dp), contentAlignment = Alignment.Center) {
            val motion = Modifier.graphicsLayer { translationY = (1 - rise.value) * 260.dp.toPx() + float * 6.dp.toPx(); alpha = rise.value.coerceIn(0f, 1f); rotationZ = (1 - rise.value) * -12f }
            if (first) DeviceImage(state, motion.heightIn(max = 380.dp).fillMaxHeight())
            else Box(
                motion.size(132.dp).drawBehind {
                    drawCircle(dark.accent)
                    val a = Offset(size.width * .30f, size.height * .52f); val b = Offset(size.width * .44f, size.height * .66f); val e = Offset(size.width * .71f, size.height * .37f)
                    drawLine(dark.onAccent, a, b, 9.dp.toPx(), StrokeCap.Round); drawLine(dark.onAccent, b, e, 9.dp.toPx(), StrokeCap.Round)
                },
            )
        }
        Text(step.title, color = dark.text, style = Type.Title, textAlign = TextAlign.Center)
        Text(step.text, Modifier.padding(top = 8.dp), dark.soft, style = Type.Body, textAlign = TextAlign.Center)
        Box(Modifier.padding(top = 26.dp).fillMaxWidth().height(56.dp).press(step.title, onClick = onNext).background(dark.accent, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (first) tr("Zeig mir alles") else tr("Loslegen"), color = dark.onAccent, style = Type.Strong)
        }
        Box(Modifier.height(60.dp).then(if (first) Modifier.press(tr("Später"), onClick = onEnd) else Modifier).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) { if (first) Text(tr("Später"), color = dark.soft, style = Type.Strong) }
    }
}

private fun ramp(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

private fun DrawScope.finger(step: TourStep, hole: Rect, t: Float, accent: Color) {
    val r = 17.dp.toPx()
    var at = Offset(hole.left + hole.width * step.x, hole.top + hole.height * step.y)
    var press = 0f
    var ring = 0f
    var wave = -1f
    val k = if (step.gesture == Gesture.HOLD) t * 3f else t
    var show = ramp(k, 0f, .12f) * (1 - ramp(k, .88f, 1f))
    when (step.gesture) {
        Gesture.TAP -> { press = ramp(t, .30f, .42f) * (1 - ramp(t, .50f, .62f)); wave = (t - .46f) / .36f; at += Offset(0f, (1 - ramp(t, 0f, .30f)) * 34.dp.toPx()) }
        Gesture.HOLD -> { press = ramp(k, .14f, .26f); ring = ramp(k, .26f, .90f) }
        Gesture.SWIPE -> {
            press = ramp(t, .10f, .20f) * (1 - ramp(t, .84f, .92f))
            val go = ramp(t, .22f, .50f) - ramp(t, .54f, .82f)
            at = Offset(hole.left + hole.width * (.20f + .60f * go), hole.center.y)
        }
        Gesture.DRAG -> { press = ramp(t, .10f, .20f) * (1 - ramp(t, .84f, .92f)); ring = ramp(t, .18f, .40f) * (1 - ramp(t, .46f, .54f)); at += Offset(0f, 74.dp.toPx() * ramp(t, .44f, .80f)) }
    }
    if (wave in 0f..1f) drawCircle(accent.copy(alpha = (1 - wave) * .8f), r * (1 + wave * 1.9f), at, style = Stroke(3.dp.toPx()))
    val size = r * (1.15f - .25f * press)
    drawCircle(Color.Black.copy(alpha = .28f * show), size * 1.18f, at + Offset(0f, 3.dp.toPx()))
    drawCircle(Color.White.copy(alpha = .94f * show), size, at)
    drawCircle(accent.copy(alpha = show), size * (.45f + .25f * press), at)
    if (ring > 0f) { val q = size + 8.dp.toPx(); drawArc(accent.copy(alpha = show), -90f, 360f * ring, false, at - Offset(q, q), Size(q * 2, q * 2), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round)) }
}
