package com.example.stoppel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.stoppel.data.tr
import com.example.stoppel.data.AppState

private val RowHeight = 68.dp
val MenuWidth = 316.dp

fun menuHeight(count: Int): Dp = 16.dp + RowHeight * minOf(count, 5) + 64.dp

@Composable
fun DeviceMenu(state: AppState, onPick: (Long) -> Unit, onAdd: () -> Unit) {
    val c = C
    Column(Modifier.width(MenuWidth).padding(8.dp)) {
        Column(Modifier.heightIn(max = RowHeight * 5).verticalScroll(rememberScrollState())) {
            state.gears.forEach { g ->
                val on = g.gear == state.gear
                Row(
                    Modifier.fillMaxWidth().height(RowHeight).press(g.title) { onPick(g.gear) }.semantics { selected = on }
                        .background(if (on) c.text.copy(alpha = .10f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(26.dp)).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) { ProductImage(g.product.image, g.product.photo == null, null, Modifier.height(54.dp)) }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(g.title, color = c.text, style = Type.Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (g.product.bluetooth) g.device.battery?.let { tr("Akku {0} %", it) } ?: tr("Per Bluetooth") else g.lastShave?.let { tr("Zuletzt {0}", dayName(it.start)) } ?: tr("Noch keine Rasur"),
                            color = c.soft, style = Type.Small, maxLines = 1,
                        )
                    }
                    if (on) Box(Modifier.size(26.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Check, tr("Aktiv"), Modifier.size(16.dp), c.onAccent) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(64.dp).press(tr("Gerät hinzufügen"), onClick = onAdd).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).offset(x = (-4).dp).background(c.raised, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Plus, null, Modifier.size(19.dp), c.text) }
            Text(tr("Gerät hinzufügen"), Modifier.padding(start = 6.dp), c.text, style = Type.Strong)
        }
    }
}
