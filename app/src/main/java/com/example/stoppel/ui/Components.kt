package com.example.stoppel.ui

import com.example.stoppel.data.tr
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun rememberTick(): () -> Unit {
    val view = LocalView.current
    return remember(view) { { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } }
}

@Composable
fun Modifier.press(label: String? = null, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val amount by animateFloatAsState(if (pressed) 1f else 0f, spring(stiffness = Spring.StiffnessMedium), label = "press")
    val tick = rememberTick()
    return this
        .graphicsLayer { val s = 1 - .03f * amount; scaleX = s; scaleY = s; alpha = 1 - .25f * amount }
        .clickable(source, null, enabled, label, Role.Button) { tick(); onClick() }
}

fun Modifier.glow(color: Color, strength: Float, center: (androidx.compose.ui.geometry.Size) -> Offset, radius: Dp): Modifier = drawBehind {
    val at = center(size)
    val r = radius.toPx()
    val stops = Array(13) { i ->
        val x = i / 12f
        x to color.copy(alpha = strength * (1 - x * x) * (1 - x * x) * (1 - x * .4f))
    }
    drawCircle(Brush.radialGradient(*stops, center = at, radius = r), r, at)
}

data class NavItem(val label: String, val icon: ImageVector)

@Composable
fun PillNav(
    items: List<NavItem>, position: () -> Float, haze: HazeState, onDrag: (Float) -> Unit, onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
    open: Float = 0f, size: androidx.compose.ui.unit.DpSize = androidx.compose.ui.unit.DpSize.Zero, onHold: () -> Unit = {}, menu: @Composable () -> Unit = {},
) {
    val pitch = 56.dp
    var held by remember { mutableStateOf(false) }
    val tick = rememberTick()
    val drag by rememberUpdatedState(onDrag)
    val select by rememberUpdatedState(onSelect)
    val hold by rememberUpdatedState(onHold)
    val lift by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = .6f, stiffness = 500f), label = "lift")
    val current by remember { derivedStateOf { position().roundToInt().coerceIn(items.indices) } }
    val c = C
    val base = if (c.dark) Color(0xFF1F1F1F) else Color.White
    val bar = androidx.compose.ui.unit.DpSize(pitch * items.size + 16.dp, 56.dp)
    val shape = RoundedCornerShape(androidx.compose.ui.unit.lerp(28.dp, 34.dp, open.coerceIn(0f, 1f)))
    Box(
        modifier
            .graphicsLayer { val s = 1 + .035f * lift; scaleX = s; scaleY = s }
            .shadow(if (c.dark) 0.dp else 14.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x33000000))
            .size(bar.width + (size.width - bar.width) * open, bar.height + (size.height - bar.height) * open)
            .then(
                Modifier.clip(shape).hazeEffect(
                        haze,
                        HazeStyle(backgroundColor = c.back, tints = listOf(HazeTint(base.copy(alpha = if (c.dark) .84f else .72f))), blurRadius = 30.dp, noiseFactor = .035f, fallbackTint = HazeTint(base.copy(alpha = .96f))),
                ),
            )
            .border(
                1.3.dp,
                if (c.dark) Brush.verticalGradient(0f to Color(0x2BFFFFFF), .22f to Color(0x12FFFFFF), 1f to Color(0x03FFFFFF))
                else Brush.verticalGradient(0f to Color.White, .3f to Color(0x66FFFFFF), 1f to Color(0x12000000)),
                shape,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (open > .02f) Box(
            Modifier.wrapContentSize(Alignment.BottomCenter, unbounded = true)
                .graphicsLayer { val p = ((open - .35f) / .65f).coerceIn(0f, 1f); alpha = p; val s = .90f + .10f * p; scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f) },
        ) { menu() }
        if (open < .5f) Box(Modifier.size(bar).graphicsLayer { alpha = (1 - open * 2.4f).coerceIn(0f, 1f) }
            .pointerInput(items.size) {
                val step = pitch.toPx()
                val edge = 8.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val began = System.currentTimeMillis()
                    var x = down.position.x
                    var moved = false
                    var last = current
                    held = true
                    fun at() = ((x - edge) / step - .5f).coerceIn(0f, items.lastIndex.toFloat())
                    val middle = at().roundToInt() == 1
                    var waiting = middle
                    var opened = false
                    while (true) {
                        val event = if (waiting) withTimeoutOrNull((420 - (System.currentTimeMillis() - began)).coerceAtLeast(1)) { awaitPointerEvent() } else awaitPointerEvent()
                        if (event == null) { opened = true; break }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        x = change.position.x
                        if (!moved && abs(x - down.position.x) > viewConfiguration.touchSlop) { moved = true; waiting = false }
                        if (moved) {
                            change.consume()
                            drag(at())
                            val now = at().roundToInt()
                            if (now != last) { last = now; tick() }
                        }
                        if (!change.pressed) break
                    }
                    held = false
                    tick()
                    if (opened) {
                        hold()
                        do { val rest = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); rest.changes.forEach { it.consume() } } while (rest.changes.any { it.pressed })
                    } else select(at().roundToInt())
                }
            },
        ) {
        Box(
            Modifier.offset { IntOffset((4.dp + pitch * position()).roundToPx(), 4.dp.roundToPx()) }.size(64.dp, 48.dp)
                .graphicsLayer { val s = 1 + .08f * lift; scaleX = s; scaleY = s }
                .background(if (c.dark) Color(0xFF363636) else Color(0xFFE2E7E4), CircleShape),
        )
        Row(Modifier.padding(horizontal = 8.dp)) {
            items.forEachIndexed { i, item ->
                val on = i == current
                val tint by animateColorAsState(if (on) c.text else Color(if (c.dark) 0xFFA3A3A5 else 0xFF6B716E), label = "tint")
                Box(
                    Modifier.size(pitch, 56.dp).semantics(mergeDescendants = true) {
                        role = Role.Tab; selected = on; contentDescription = item.label
                        onClick { select(i); true }
                        if (i == 1) onLongClick(tr("Geräte zeigen")) { hold(); true }
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(item.icon, null, Modifier.size(22.dp), tint) }
            }
        }
        }
    }
}

@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    bottom: Dp = 32.dp,
    action: @Composable RowScope.() -> Unit = {},
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val collapsed by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 90 } }
    val bar by animateFloatAsState(if (collapsed) 1f else 0f, tween(180), label = "bar")
    val c = C
    val head = if (onBack != null) 56.dp else 12.dp
    Column(Modifier.fillMaxSize().background(c.back)) {
        Box(Modifier.weight(1f)) {
            LazyColumn(
                Modifier.fillMaxSize(), state,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + head, bottom = if (footer != null) 24.dp else bottom + nav),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item("title") {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), c.text, style = Type.Title)
                        if (onBack == null) action()
                    }
                }
                content()
            }
            Row(
                Modifier.fillMaxWidth().drawBehind { drawRect(c.back.copy(alpha = .96f * bar)); drawLine(c.line.copy(alpha = bar), Offset(0f, size.height), Offset(size.width, size.height)) }
                    .padding(top = top).height(if (onBack != null) 56.dp else 48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) IconTap(Icons.Back, tr("Zurück"), onClick = onBack) else Spacer(Modifier.width(48.dp))
                Text(title, Modifier.weight(1f).graphicsLayer { alpha = bar }, c.text, style = Type.Strong, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (onBack != null) Row(Modifier.width(48.dp)) { action() } else Spacer(Modifier.width(48.dp))
            }
        }
        footer?.let { Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = nav + 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = it) }
    }
}

@Composable
fun IconTap(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = C.text, onClick: () -> Unit) {
    Box(modifier.size(48.dp).press(label, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint) }
}

val GroupShape = RoundedCornerShape(28.dp)

@Composable
fun Modifier.tile(shape: androidx.compose.ui.graphics.Shape = GroupShape): Modifier {
    val c = C
    return if (c.dark) clip(shape).background(c.surface).border(1.dp, Brush.verticalGradient(0f to Color(0x1CFFFFFF), .4f to Color(0x0AFFFFFF), 1f to Color(0x05FFFFFF)), shape)
    else shadow(9.dp, shape, ambientColor = Color(0x12000000), spotColor = Color(0x1F1A2A20)).clip(shape).background(c.surface)
}

@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().tile().padding(horizontal = 18.dp, vertical = 4.dp), content = content)

@Composable
fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))

@Composable
fun Section(text: String) = Text(text, Modifier.padding(start = 4.dp, top = 12.dp), C.soft, style = Type.Small)

@Composable
fun Note(text: String, color: Color = C.soft) = Text(text, Modifier.padding(horizontal = 4.dp), color, style = Type.Small)

@Composable
fun RowItem(
    title: String,
    text: String? = null,
    icon: ImageVector? = null,
    value: String? = null,
    tint: Color = C.text,
    arrow: Boolean = false,
    onClick: (() -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
) {
    Row(
        (if (onClick != null) Modifier.press(onClick = onClick) else Modifier).fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(40.dp).background(C.raised, CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = tint, style = Type.Strong)
            if (text != null) Text(text, color = C.soft, style = Type.Small)
        }
        if (value != null) Text(value, Modifier.padding(start = 12.dp), C.soft, style = Type.Small, textAlign = TextAlign.End)
        if (end != null) { Spacer(Modifier.width(14.dp)); end() }
        if (arrow) Icon(Icons.Next, null, Modifier.padding(start = 6.dp).size(18.dp), C.soft)
    }
}

@Composable
fun SwitchItem(title: String, text: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val tick = rememberTick()
    Row(
        Modifier.fillMaxWidth().toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch) { tick(); onChange(it) }.heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, color = C.text, style = Type.Strong)
            if (text != null) Text(text, color = C.soft, style = Type.Small)
        }
        Switch(
            on, null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = C.accent, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
                uncheckedTrackColor = C.raised, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
fun SlideItem(title: String, value: String, position: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(title, color = C.text, style = Type.Strong)
            Text(value, color = C.soft, style = Type.Strong)
        }
        Slider(
            position, onChange, Modifier.semantics { contentDescription = title }, valueRange = range, steps = steps,
            colors = SliderDefaults.colors(thumbColor = C.accent, activeTrackColor = C.accent, inactiveTrackColor = C.raised, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
    }
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(54.dp).press(enabled = enabled, onClick = onClick).background(if (enabled) C.accent else C.raised, CircleShape),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        val tint = if (enabled) C.onAccent else C.soft
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint); Spacer(Modifier.width(10.dp)) }
        Text(text, color = tint, style = Type.Strong)
    }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, tint: Color = C.text, onClick: () -> Unit) {
    Row(modifier.height(48.dp).press(onClick = onClick).background(C.raised, CircleShape).padding(horizontal = 20.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint); Spacer(Modifier.width(8.dp)) }
        Text(text, color = tint, style = Type.Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T?, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val tick = rememberTick()
    Row(modifier.fillMaxWidth().background(C.raised, CircleShape).padding(4.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            val fill by animateColorAsState(if (on) C.text else Color.Transparent, tween(160), label = "fill")
            Box(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(fill).selectable(on, role = Role.RadioButton) { tick(); onSelect(value) }, contentAlignment = Alignment.Center) {
                Text(label, Modifier.padding(horizontal = 4.dp), if (on) C.back else C.text, style = Type.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) = Text(
    text, Modifier.press(onClick = onClick).semantics { selected = on }.background(if (on) C.text else C.raised, CircleShape).padding(horizontal = 16.dp, vertical = 12.dp),
    if (on) C.back else C.text, style = Type.Small, maxLines = 1,
)

@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, single: Boolean = true, code: Boolean = false, onChange: (String) -> Unit) {
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().background(C.surface, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 16.dp),
        textStyle = Type.Strong.copy(color = C.text), singleLine = single, cursorBrush = androidx.compose.ui.graphics.SolidColor(C.accentText),
        keyboardOptions = if (code) KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false) else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, color = C.soft, style = Type.Strong); inner() } },
    )
}

@Composable
fun Meter(value: Float, color: Color = C.accent, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val v by animateFloatAsState(value.coerceIn(0f, 1f), tween(600), label = "meter")
    Box(modifier.height(height).clip(CircleShape).background(C.raised)) { Box(Modifier.fillMaxHeight().fillMaxWidth(v).background(color, CircleShape)) }
}

@Composable
fun Ring(percent: Int, size: Dp, stroke: Dp, style: androidx.compose.ui.text.TextStyle) {
    val v by animateFloatAsState(percent / 100f, tween(500), label = "ring")
    val color = healthColor(percent)
    val track = C.raised
    Box(
        Modifier.size(size).drawBehind {
            val w = stroke.toPx()
            val box = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            if (v > 0f) drawArc(color, -90f, 360f * v, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        },
        contentAlignment = Alignment.Center,
    ) { Text("$percent", color = C.text, style = style) }
}

@Composable
fun AreaToggle(selected: Set<com.example.stoppel.data.Area>, modifier: Modifier = Modifier, onChange: (Set<com.example.stoppel.data.Area>) -> Unit) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        com.example.stoppel.data.Area.entries.forEach { area ->
            val on = area in selected
            Row(
                Modifier.weight(1f).height(44.dp).press(area.label) { val next = if (on) selected - area else selected + area; if (next.isNotEmpty()) onChange(next) }
                    .semantics { this.selected = on }.background(if (on) C.accent else C.raised, CircleShape),
                Arrangement.Center, Alignment.CenterVertically,
            ) {
                if (on) { Icon(Icons.Check, null, Modifier.size(15.dp), C.onAccent); Spacer(Modifier.width(5.dp)) }
                Text(area.label, color = if (on) C.onAccent else C.text, style = Type.Small, maxLines = 1)
            }
        }
    }
}

data class Bar(val label: String, val value: Float)

@Composable
fun Bars(bars: List<Bar>, modifier: Modifier = Modifier, height: Dp, gap: Dp = 8.dp, labels: Boolean = true) {
    val max = bars.maxOfOrNull { it.value }?.coerceAtLeast(1f) ?: 1f
    Row(modifier, Arrangement.spacedBy(gap), Alignment.Bottom) {
        bars.forEach { bar ->
            val h by animateFloatAsState(bar.value / max, spring(dampingRatio = .85f, stiffness = 300f), label = "bar")
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(height).fillMaxWidth(), Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().height((height * h).coerceAtLeast(5.dp)).background(if (bar.value > 0) C.accent else C.raised, RoundedCornerShape(5.dp)))
                }
                if (labels) Text(bar.label, Modifier.padding(top = 8.dp), C.soft, style = Type.Small, maxLines = 1)
            }
        }
    }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier) = Column(modifier) {
    Text(value, color = C.text, style = Type.Head)
    Text(label, color = C.soft, style = Type.Small)
}

@Composable
fun healthColor(percent: Int): Color = when { percent < 12 -> C.bad; percent < 30 -> C.warn; else -> C.accent }

@Composable
fun Dialog(title: String, confirm: String, onClose: () -> Unit, onConfirm: () -> Unit, danger: Boolean = false, content: @Composable ColumnScope.() -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    confirmButton = { TextButton(onConfirm) { Text(confirm, color = if (danger) C.bad else C.accentText, style = Type.Strong) } },
    dismissButton = { TextButton(onClose) { Text(tr("Abbrechen"), color = C.text, style = Type.Strong) } },
    title = { Text(title, color = C.text, style = Type.Head) },
    text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content) },
    containerColor = C.surface, shape = RoundedCornerShape(28.dp),
)

@Composable
fun Confirm(title: String, text: String, action: String, onClose: () -> Unit, onConfirm: () -> Unit) =
    Dialog(title, action, onClose, { onClose(); onConfirm() }, danger = true) { Text(text, color = C.soft, style = Type.Body) }
