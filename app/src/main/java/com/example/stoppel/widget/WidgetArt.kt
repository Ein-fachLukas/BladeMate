package com.example.stoppel.widget

import com.example.stoppel.data.tr
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

enum class Os(val label: String) {
    ONE_UI("One UI"), PIXEL("Pixel"), NOTHING("Nothing OS"), HYPER("HyperOS"), COLOR("ColorOS");

    companion object {
        fun of(manufacturer: String, brand: String): Os {
            val names = listOf(manufacturer.lowercase(), brand.lowercase())
            fun any(vararg s: String) = names.any { n -> s.any { it in n } }
            return when {
                any("nothing", "cmf") -> NOTHING
                any("samsung") -> ONE_UI
                any("xiaomi", "redmi", "poco", "honor", "huawei") -> HYPER
                any("oppo", "realme", "oneplus", "vivo", "iqoo") -> COLOR
                else -> PIXEL
            }
        }
    }
}

enum class Form(private val de: String) {
    CARD("Karte"), CIRCLE("Kreis"), SOFT("Weich"), COOKIE("Keks"), FLOWER("Blume"), CLOVER("Kleeblatt"), SUN("Sonne"), ARCH("Bogen");
    val label get() = tr(de)
}

enum class Paint(private val de: String) { DEVICE("Gerät"), PHONE("Handy"), MONO("Neutral"); val label get() = tr(de) }
enum class Show(private val de: String) { BATTERY("Akku"), BLADE("Klinge"), SHAVE("Rasur"); val label get() = tr(de) }
enum class Kind { OVERVIEW, SHAPE, BAR, LARGE, BLADES }

data class Options(
    val os: Os? = null,
    val form: Form? = null,
    val paint: Paint? = null,
    val show: Show? = null,
    val night: Boolean? = null,
    val opacity: Int = 100,
) {
    fun encode() = listOf(os?.name, form?.name, paint?.name, show?.name, night?.toString(), opacity.toString()).joinToString("|") { it ?: "-" }

    companion object {
        fun decode(text: String?): Options {
            val p = text?.split("|")?.takeIf { it.size == 6 } ?: return Options()
            return Options(
                Os.entries.firstOrNull { it.name == p[0] }, Form.entries.firstOrNull { it.name == p[1] }, Paint.entries.firstOrNull { it.name == p[2] },
                Show.entries.firstOrNull { it.name == p[3] }, p[4].toBooleanStrictOrNull(), p[5].toIntOrNull()?.coerceIn(0, 100) ?: 100,
            )
        }
    }
}

data class BladeInfo(val id: Long, val label: String, val health: Int, val left: String, val next: Boolean)

data class Info(
    val name: String,
    val bluetooth: Boolean,
    val battery: Int?,
    val part: String,
    val blades: List<BladeInfo>,
    val lastDay: String?,
    val lastTime: String?,
    val daysSince: Int?,
    val week: List<Float>,
)

data class Hue(val accent: Int, val on: Int, val glow: Int, val power: Float)

sealed interface Tap {
    data object Open : Tap
    data object Start : Tap
    data class Use(val blade: Long) : Tap
}

class Hit(val x: Float, val y: Float, val w: Float, val h: Float, val tap: Tap)

class Poly(val pts: FloatArray, val closed: Boolean = true) {
    fun part(share: Float): Poly {
        val n = pts.size / 2
        val count = if (closed) n else n - 1
        val len = FloatArray(count) { i -> val j = (i + 1) % n; hypot(pts[j * 2] - pts[i * 2], pts[j * 2 + 1] - pts[i * 2 + 1]) }
        var rest = len.sum() * share.coerceIn(0f, 1f)
        val out = arrayListOf(pts[0], pts[1])
        for (i in 0 until count) {
            val j = (i + 1) % n
            if (rest <= 0f) break
            val t = if (len[i] == 0f) 1f else min(1f, rest / len[i])
            out += pts[i * 2] + (pts[j * 2] - pts[i * 2]) * t
            out += pts[i * 2 + 1] + (pts[j * 2 + 1] - pts[i * 2 + 1]) * t
            rest -= len[i]
        }
        return Poly(out.toFloatArray(), false)
    }
}

interface Pen {
    fun fill(p: Poly, color: Int)
    fun fade(p: Poly, top: Int, bottom: Int)
    fun glow(inside: Poly, cx: Float, cy: Float, r: Float, color: Int)
    fun stroke(p: Poly, color: Int, width: Float)
    fun text(s: String, x: Float, base: Float, size: Float, weight: Int, color: Int, align: Int = 0)
    fun measure(s: String, size: Float, weight: Int): Float
    val ratio: Float
    fun device(inside: Poly, x: Float, y: Float, h: Float, tint: Int)
}

object Shapes {
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, n: Float = 2f): Poly {
        val q = min(r * if (n > 2f) 1.22f else 1f, min(w, h) / 2)
        val out = ArrayList<Float>()
        out += x + w / 2; out += y
        val centers = arrayOf(x + w - q to y + q, x + w - q to y + h - q, x + q to y + h - q, x + q to y + q)
        centers.forEachIndexed { k, (cx, cy) ->
            for (i in 0..18) {
                val a = (-PI / 2 + k * PI / 2 + i / 18.0 * PI / 2)
                val c = cos(a); val s = sin(a)
                out += cx + q * (sign(c) * abs(c).pow(2.0 / n)).toFloat()
                out += cy + q * (sign(s) * abs(s).pow(2.0 / n)).toFloat()
            }
        }
        return Poly(out.toFloatArray())
    }

    fun polar(cx: Float, cy: Float, r: Float, f: (Double) -> Double): Poly {
        val n = 288
        return Poly(FloatArray(n * 2) { i ->
            val a = -PI / 2 + (i / 2) * 2 * PI / n
            val d = r * f(a)
            (if (i % 2 == 0) cx + d * cos(a) else cy + d * sin(a)).toFloat()
        })
    }

    fun circle(cx: Float, cy: Float, r: Float) = polar(cx, cy, r) { 1.0 }

    fun of(form: Form, x: Float, y: Float, w: Float, h: Float, r: Float, n: Float): Poly {
        val cx = x + w / 2; val cy = y + h / 2; val m = min(w, h) / 2
        fun lobes(count: Int, depth: Double, turn: Double = 0.0) = polar(cx, cy, m) { a -> 1 - depth + depth * cos(count * (a + PI / 2) + turn) }
        return when (form) {
            Form.CARD -> rect(x, y, w, h, r, n)
            Form.CIRCLE -> circle(cx, cy, m)
            Form.SOFT -> polar(cx, cy, m) { a -> (abs(cos(a)).pow(4.0) + abs(sin(a)).pow(4.0)).pow(-.25) }
            Form.COOKIE -> lobes(9, .05)
            Form.FLOWER -> lobes(8, .085)
            Form.CLOVER -> polar(cx, cy, m) { a -> .80 + .32 * (sin(2 * a).pow(2) + .02).pow(.5) }
            Form.SUN -> lobes(16, .035)
            Form.ARCH -> {
                val out = ArrayList<Float>()
                for (i in 0..60) { val a = -PI / 2 + i / 60.0 * PI / 2; out += (cx + m * cos(a)).toFloat(); out += (cy + m * sin(a)).toFloat() }
                val q = m * .42f
                for (i in 0..18) { val a = i / 18.0 * PI / 2; out += (cx + m - q + q * cos(a)).toFloat(); out += (cy + m - q + q * sin(a)).toFloat() }
                for (i in 0..18) { val a = PI / 2 + i / 18.0 * PI / 2; out += (cx - m + q + q * cos(a)).toFloat(); out += (cy + m - q + q * sin(a)).toFloat() }
                for (i in 0..59) { val a = PI + i / 60.0 * PI / 2; out += (cx + m * cos(a)).toFloat(); out += (cy + m * sin(a)).toFloat() }
                Poly(out.toFloatArray())
            }
        }
    }
}

fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(s: Int) = ((a ushr s and 255) * (1 - t) + (b ushr s and 255) * t).roundToInt().coerceIn(0, 255) shl s
    return ch(24) or ch(16) or ch(8) or ch(0)
}
fun alpha(c: Int, a: Float): Int = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24)
private fun argb(v: Long) = v.toInt()

private enum class Bars { PILL, WAVE, DOTS, LINE }

private class Skin(val os: Os, night: Boolean, device: Hue, phone: Hue?, paint: Paint?, systemRadius: Float?) {
    val text = argb(if (night) 0xFFF6F6F6 else 0xFF111312)
    val soft = argb(if (night) 0xFFA6A9A8 else 0xFF5C615F)
    private val red = Hue(argb(0xFFD8232A), argb(0xFFFFFFFF), argb(0xFFD8232A), 0f)
    private val mono = Hue(text, argb(if (night) 0xFF111312 else 0xFFFFFFFF), argb(0xFF8A8F8D), .22f)
    val hue: Hue = when (paint) {
        Paint.DEVICE -> device
        Paint.PHONE -> phone ?: device
        Paint.MONO -> mono
        null -> if (os == Os.NOTHING) red else device
    }
    val radius = when (os) {
        Os.ONE_UI -> systemRadius ?: 26f
        Os.PIXEL -> maxOf(systemRadius ?: 28f, 28f)
        Os.NOTHING -> systemRadius ?: 24f
        Os.HYPER -> systemRadius ?: 22f
        Os.COLOR -> systemRadius ?: 20f
    }
    val n = if (os == Os.PIXEL || os == Os.NOTHING) 2f else 2.6f
    val dots = os == Os.NOTHING
    val bars = when (os) { Os.ONE_UI -> Bars.PILL; Os.PIXEL -> Bars.WAVE; Os.NOTHING -> Bars.DOTS; else -> Bars.LINE }
    val back = when (os) {
        Os.ONE_UI -> argb(if (night) 0xFF17181A else 0xFFFFFFFF)
        Os.PIXEL -> mix(argb(if (night) 0xFF161715 else 0xFFFFFFFF), hue.glow, if (night) .15f else .20f)
        Os.NOTHING -> argb(if (night) 0xFF0E0E0E else 0xFFF3F3F3)
        Os.HYPER -> mix(argb(if (night) 0xFF1A1B1D else 0xFFFFFFFF), hue.glow, if (night) .26f else .24f)
        Os.COLOR -> argb(if (night) 0xFF1D1E20 else 0xFFFBFCFC)
    }
    val back2 = if (os == Os.HYPER) argb(if (night) 0xFF121315 else 0xFFFFFFFF) else back
    val tile = when (os) {
        Os.PIXEL -> mix(back, hue.glow, if (night) .13f else .22f)
        Os.NOTHING -> argb(if (night) 0xFF1D1D1D else 0xFFFFFFFF)
        else -> if (night) alpha(argb(0xFFFFFFFF), .075f) else alpha(argb(0xFF101412), .045f)
    }
    val track = if (night) alpha(argb(0xFFFFFFFF), .16f) else alpha(argb(0xFF101412), .11f)
    val glows = os == Os.ONE_UI || os == Os.COLOR
    val form = when (os) { Os.PIXEL -> Form.COOKIE; Os.NOTHING -> Form.CIRCLE; else -> Form.CARD }
}

class WidgetArt(private val pen: Pen, private val info: Info, private val o: Options, private val kind: Kind, night: Boolean, device: Hue, phone: Hue?, os: Os, systemRadius: Float?) {
    private val s = Skin(o.os ?: os, o.night ?: night, device, phone, o.paint, systemRadius.takeIf { o.os == null || o.os == os })
    private val hits = ArrayList<Hit>()
    private val form = o.form ?: if (kind == Kind.SHAPE) s.form else Form.CARD
    private val show = o.show ?: if (info.bluetooth) Show.BATTERY else if (kind == Kind.SHAPE) Show.BLADE else Show.SHAVE
    private val blade = info.blades.firstOrNull { it.next } ?: info.blades.firstOrNull()

    private class Value(val number: String, val unit: String, val label: String, val level: Float?)
    private val value: Value = when (show) {
        Show.BATTERY -> if (info.bluetooth) Value(info.battery?.toString() ?: "–", "%", tr("Akku"), (info.battery ?: 0) / 100f) else bladeValue()
        Show.BLADE -> bladeValue()
        Show.SHAVE -> when (val d = info.daysSince) {
            null -> Value("–", "", tr("Rasur"), null)
            0 -> Value(tr("Heute"), "", tr("Rasiert"), null)
            else -> Value("$d", if (d == 1) tr("Tag") else tr("Tagen"), tr("Rasur vor"), null)
        }
    }

    private fun bladeValue() = Value(blade?.health?.toString() ?: "–", "%", if (info.blades.size > 1 && blade != null) blade.label else info.part, (blade?.health ?: 0) / 100f)

    fun draw(w: Float, h: Float): List<Hit> {
        when {
            kind == Kind.BLADES && w >= 130 && h >= 80 -> blades(w, h)
            form != Form.CARD && (w < 215 || kind == Kind.SHAPE && min(w, h) > w * .62f) -> shape(w, h)
            w < 215 && h < 96 -> if (w < 100) shape(w, h, Form.CIRCLE) else pill(w, h)
            w < 215 -> if (w < 96) shape(w, h, Form.CIRCLE) else small(w, h)
            h < 96 -> strip(w, h)
            h < 232 -> wide(w, h)
            else -> large(w, h)
        }
        return hits
    }

    private fun ground(p: Poly, cx: Float, cy: Float, r: Float) {
        val a = o.opacity / 100f
        if (s.back == s.back2) pen.fill(p, alpha(s.back, a)) else pen.fade(p, alpha(s.back, a), alpha(s.back2, a))
        if (s.glows && s.hue.power > 0) pen.glow(p, cx, cy, r, alpha(s.hue.glow, s.hue.power * (.35f + .65f * a)))
    }

    private fun card(w: Float, h: Float, gx: Float = .80f): Poly {
        val p = Shapes.rect(0f, 0f, w, h, min(s.radius, h / 2), s.n)
        ground(p, w * gx, h * .45f, maxOf(h, w * .42f))
        return p
    }

    private fun fit(text: String, size: Float, weight: Int, width: Float): String {
        if (pen.measure(text, size, weight) <= width) return text
        var t = text
        while (t.length > 1 && pen.measure("$t…", size, weight) > width) t = t.dropLast(1)
        return t.trimEnd() + "…"
    }

    private fun label(t: String, x: Float, base: Float, size: Float, color: Int = s.soft, weight: Int = 500, align: Int = 0, width: Float = 999f) =
        pen.text(fit(t, size, weight, width), x, base, size, weight, color, align)

    private fun dotted(t: String) = s.dots && t.all { it in DOTS }
    private fun tight(t: String, size: Float, width: Float, weight: Int = 600) = if (pen.measure(t, size, weight) <= width) t else t.removePrefix("Noch ").removeSuffix(" left")

    private fun numberWidth(t: String, size: Float) = if (dotted(t)) t.sumOf { dotCols(it) + 1 } * size * CELL - size * CELL else pen.measure(t, size, 700)

    private fun number(t: String, x: Float, base: Float, size: Float, color: Int = s.text, align: Int = 0): Float {
        val width = numberWidth(t, size)
        val left = when (align) { 1 -> x - width / 2; 2 -> x - width; else -> x }
        if (!dotted(t)) { pen.text(t, left, base, size, 700, color); return width }
        val cell = size * CELL
        var cx = left
        t.forEach { ch ->
            val rows = DOTS[ch] ?: DOTS.getValue('–')
            rows.forEachIndexed { r, line -> line.forEachIndexed { c, on -> if (on == '#') pen.fill(Shapes.circle(cx + (c + .5f) * cell, base - (6.5f - r) * cell, cell * .43f), color) } }
            cx += (dotCols(ch) + 1) * cell
        }
        return width
    }

    private fun figure(v: Value, x: Float, base: Float, size: Float, align: Int = 0, color: Int = s.text, soft: Int = s.soft) {
        val unit = size * if (v.unit == "%") .42f else .36f
        val a = numberWidth(v.number, size)
        val b = if (v.unit.isEmpty()) 0f else pen.measure(v.unit, unit, 600) + size * .10f
        val left = when (align) { 1 -> x - (a + b) / 2; 2 -> x - a - b; else -> x }
        number(v.number, left, base, size, color)
        if (v.unit.isNotEmpty()) pen.text(v.unit, left + a + size * .10f, base, unit, 600, soft)
    }

    private fun level(v: Float) = if (v < .12f) argb(0xFFF0554A) else s.hue.accent

    private fun meter(x: Float, y: Float, w: Float, v: Float, scale: Float = 1f) {
        val c = level(v)
        when (s.bars) {
            Bars.PILL -> bar(x, y, w, v, 11f * scale, c)
            Bars.LINE -> bar(x, y, w, v, 7f * scale, c)
            Bars.WAVE -> {
                val t = 4.6f * scale
                val end = x + t / 2 + (w - t) * v
                val rest = end + t * 1.9f
                if (rest < x + w - t) pen.stroke(Poly(floatArrayOf(rest, y, x + w - t / 2, y), false), s.track, t)
                pen.fill(Shapes.circle(x + w - t / 2, y, t * .30f), c)
                val n = ((end - x) * 2).toInt().coerceAtLeast(2)
                pen.stroke(Poly(FloatArray(n * 2) { i -> val px = x + t / 2 + (end - x - t / 2) * (i / 2) / (n - 1f); if (i % 2 == 0) px else y + sin((px - x) / (16f * scale) * 2 * PI).toFloat() * 2.5f * scale }, false), c, t)
            }
            Bars.DOTS -> {
                val n = (w / (9f * scale)).toInt().coerceAtLeast(5)
                val step = w / n
                for (i in 0 until n) pen.fill(Shapes.circle(x + step * (i + .5f), y, step * .34f), if (i < (v * n).roundToInt()) (if (i == (v * n).roundToInt() - 1) c else s.text) else s.track)
            }
        }
    }

    private fun bar(x: Float, y: Float, w: Float, v: Float, t: Float, c: Int) {
        pen.fill(Shapes.rect(x, y - t / 2, w, t, t / 2), s.track)
        if (v > 0) pen.fill(Shapes.rect(x, y - t / 2, maxOf(t, w * v), t, t / 2), c)
    }

    private fun ring(cx: Float, cy: Float, r: Float, t: Float, v: Float, text: String, size: Float) {
        val p = if (s.os == Os.PIXEL) Shapes.of(Form.COOKIE, cx - r, cy - r, r * 2, r * 2, 0f, 2f) else Shapes.circle(cx, cy, r)
        if (s.dots) {
            for (i in 0 until 24) { val a = -PI / 2 + i * PI / 12; pen.fill(Shapes.circle((cx + r * cos(a)).toFloat(), (cy + r * sin(a)).toFloat(), t * .36f), if (i < v * 24) s.text else s.track) }
        } else {
            pen.stroke(p, s.track, t)
            if (v > 0) pen.stroke(p.part(v), level(v), t)
        }
        number(text, cx, cy + size * .36f, size, align = 1)
    }

    private fun button(cx: Float, cy: Float, r: Float) {
        val p = when (s.os) { Os.PIXEL -> Shapes.of(Form.COOKIE, cx - r, cy - r, r * 2, r * 2, 0f, 2f); Os.ONE_UI, Os.NOTHING -> Shapes.circle(cx, cy, r); else -> Shapes.rect(cx - r, cy - r, r * 2, r * 2, r * .72f, 2.6f) }
        pen.fill(p, s.hue.accent)
        val k = r * .36f
        if (info.bluetooth) {
            val tri = Poly(floatArrayOf(cx - k * .62f, cy - k, cx + k * 1.08f, cy, cx - k * .62f, cy + k))
            pen.fill(tri, s.hue.on)
            pen.stroke(Poly(tri.pts + tri.pts.copyOf(2), false), s.hue.on, r * .13f)
        } else {
            pen.stroke(Poly(floatArrayOf(cx - k, cy, cx + k, cy), false), s.hue.on, r * .13f)
            pen.stroke(Poly(floatArrayOf(cx, cy - k, cx, cy + k), false), s.hue.on, r * .13f)
        }
        hits += Hit(cx - r, cy - r, r * 2, r * 2, Tap.Start)
    }

    private fun shape(w: Float, h: Float, form: Form = this.form) {
        val m = min(w, h)
        val x = (w - m) / 2; val y = (h - m) / 2
        val p = Shapes.of(form, x, y, m, m, m * .3f, 2.6f)
        ground(p, w / 2, h * .42f, m * .75f)
        val v = value.level
        val t = (m * .052f).coerceIn(4f, 9f)
        val inset = t * 1.55f
        if (v != null) {
            val edge = Shapes.of(form, x + inset, y + inset, m - inset * 2, m - inset * 2, m * .3f - inset, 2.6f)
            if (s.dots) {
                for (i in 0 until 40) { val at = edge.part((i + .001f) / 40f).pts; pen.fill(Shapes.circle(at[at.size - 2], at[at.size - 1], t * .38f), if (i < v * 40) (if (i + 1 >= v * 40) s.hue.accent else s.text) else s.track) }
            } else {
                pen.stroke(edge, s.track, t)
                if (v > 0) pen.stroke(edge.part(v), level(v), t)
            }
        }
        val low = if (form == Form.ARCH) m * .04f else 0f
        if (m < 96) { number(value.number, w / 2, h / 2 + m * .125f + low, m * .35f, align = 1); return }
        figure(value, w / 2, h / 2 + m * .065f + low, m * .30f, 1)
        label(value.label, w / 2, h / 2 + m * .215f + low, (m * .083f).coerceIn(10f, 15f), align = 1, width = m * .58f)
    }

    private fun pill(w: Float, h: Float) {
        val r = h / 2
        val p = Shapes.rect(0f, 0f, w, h, r, 2f)
        ground(p, w * .8f, h / 2, w * .6f)
        value.level?.let { v ->
            val full = Shapes.rect(0f, 0f, maxOf(h, w * v), h, r, 2f)
            pen.fill(full, alpha(level(v), if (s.dots) .20f else .34f))
        }
        val size = h * .46f
        figure(value, h * .32f, h / 2 + size * .36f, size)
        val used = numberWidth(value.number, size) + size * .9f
        if (w - h * .64f - used > 40) label(value.label, w - h * .34f, h / 2 + 4.6f, 13f, align = 2, width = w - h * .66f - used)
    }

    private fun small(w: Float, h: Float) {
        val p = card(w, h, .78f)
        val bare = w < 135
        val pad = 16f
        val short = h < 130
        val dh = if (short) h * 1.5f else h * 1.32f
        val dw = dh * pen.ratio
        if (!bare) pen.device(p, w - dw - w * .09f, h * .10f, dh, s.text)
        val text = if (bare) w - pad * 2 else w - dw - w * .09f - pad - 4
        label(value.label, pad, pad + 12, 13.5f, s.soft, 600, width = text)
        val fit = if (value.number == tr("Heute")) .19f else .29f
        val size = min(h * .30f, w * fit).coerceIn(22f, 56f)
        val v = value.level
        figure(value, pad - 1, h - pad - (if (v != null) 20f else 2f), size)
        if (v != null) meter(pad, h - pad - 5, if (bare) text else maxOf(text, w * .46f), v)
        else if (!info.bluetooth && !short) button(w - 34, h - 34, 20f)
        if (h > 175 && blade != null && show == Show.BATTERY) label(blade.left, pad, pad + 30, 13.5f, s.text, 600, width = text)
    }

    private fun strip(w: Float, h: Float) {
        card(w, h, .85f)
        val r = min(h * .31f, 25f)
        val pad = maxOf(18f, h * .26f)
        val mid = h / 2
        button(w - pad + 4 - r, mid, r)
        val size = min(h * .42f, 32f)
        figure(value, pad, mid + size * .20f, size)
        val col = maxOf(74f, numberWidth(value.number, size) + size * .55f)
        val v = value.level
        if (v != null && h >= 56) meter(pad, mid + size * .62f, col, v, .72f)
        else label(value.label, pad, mid + size * .72f, 12f, width = col)
        val rows = listOfNotNull(
            blade?.let { (if (info.blades.size > 1) it.label else info.part) to it.left },
            info.lastDay?.let { tr("Letzte Rasur") to it },
        )
        val from = pad + col + 20
        val space = w - pad - r * 2 - from - 6
        val count = if (space >= 176) rows.size else min(1, rows.size)
        val cell = space / count.coerceAtLeast(1)
        rows.take(count).forEachIndexed { i, (a, b) ->
            label(a, from + cell * i, mid - 4, 12.5f, width = cell - 8)
            label(tight(b, 15f, cell - 8), from + cell * i, mid + 14, 15f, s.text, 600, width = cell - 8)
        }
    }

    private fun wide(w: Float, h: Float) {
        val p = card(w, h, .74f)
        val pad = 18f
        val roomy = h >= 138
        val r = if (roomy) 25f else 22f
        val dh = h * 1.55f
        val dw = dh * pen.ratio
        val dx = w - pad - r * 2 - 4 - dw
        pen.device(p, dx, h * .11f, dh, s.text)
        button(w - pad - r + 2, h - pad - r + 2, r)

        val left: Float
        if (form != Form.CARD) {
            val m = h - 24
            val q = Shapes.of(form, 12f, 12f, m, m, 0f, 2f)
            pen.fill(q, s.tile)
            value.level?.let { v -> val e = Shapes.of(form, 19f, 19f, m - 14, m - 14, 0f, 2f); pen.stroke(e, s.track, 6f); if (v > 0) pen.stroke(e.part(v), level(v), 6f) }
            figure(value, 12 + m / 2, h / 2 + m * .07f, m * .29f, 1)
            label(value.label, 12 + m / 2, h / 2 + m * .22f, 12f, align = 1, width = m * .56f)
            left = m + 28
        } else {
            val size = (h * .33f).coerceIn(34f, 56f)
            val col = min(112f, w * .33f)
            label(value.label, pad, pad + 11, 13.5f, s.soft, 600, width = col)
            val v = value.level
            if (v != null) {
                figure(value, pad - 1, h - pad - 20, size)
                meter(pad, h - pad - 6, col, v)
            } else figure(value, pad - 1, h - pad - 2, size)
            left = pad + col + 18
        }
        val space = dx - left - 6
        if (space < 62) return
        val rows = listOfNotNull(info.lastDay?.let { tr("Letzte Rasur") to it }, blade?.let { (if (info.blades.size > 1) it.label else info.part) to it.left })
        rows.forEachIndexed { i, (a, b) ->
            val base = if (i == 0) pad + 11 else h - pad - 21
            label(a, left, base, 12.5f, width = space)
            label(tight(b, 15f, space), left, base + 18, 15f, s.text, 600, width = space)
        }
    }

    private fun large(w: Float, h: Float) {
        val pad = 18f
        val gap = 10f
        val three = h >= 330
        val tiles = if (three) 96f + (h - 330).coerceIn(0f, 60f) * .4f else (h * .40f).coerceIn(92f, 124f)
        val low = if (three) (h * .22f).coerceIn(74f, 104f) else 0f
        val head = h - 12 - tiles - (if (three) low + gap else 0f) - gap
        val p = Shapes.rect(0f, 0f, w, h, s.radius, s.n)
        ground(p, w * .76f, head * .5f, w * .52f)
        val top = Shapes.rect(0f, 0f, w, head, min(s.radius, head / 2), s.n).let { Poly(floatArrayOf(w / 2, 0f) + it.pts.drop(2).take(19 * 2).toFloatArray() + floatArrayOf(w, head, 0f, head) + it.pts.takeLast(19 * 2).toFloatArray()) }
        val dh = head * 1.62f
        val dw = dh * pen.ratio
        val r = 25f
        pen.device(top, w - pad - r * 2 - 18 - dw, head * .10f, dh, s.text)
        button(w - pad - r + 2, head - r - 4, r)
        label(info.name, pad, pad + 13, 15f, s.text, 600, width = w * .5f)
        val size = (head * .32f).coerceIn(36f, 60f)
        val v = value.level
        figure(value, pad - 1, head - (if (v != null) 24f else 8f), size)
        if (v != null) meter(pad, head - 9, min(150f, w * .42f), v)
        tiles(info.blades, 12f, head + gap, w - 24, tiles)
        if (three) {
            val y = head + gap + tiles + gap
            val half = (w - 24 - gap) / 2
            val rr = maxOf(s.radius - 10, 12f)
            pen.fill(Shapes.rect(12f, y, half, low, rr, s.n), s.tile)
            pen.fill(Shapes.rect(12 + half + gap, y, half, low, rr, s.n), s.tile)
            label(tr("Letzte Rasur"), 26f, y + 22, 12.5f, width = half - 24)
            number(info.lastTime ?: "–", 26f, y + low - 15, min(low * .32f, 30f))
            info.lastDay?.let { label(it, 12 + half - 12, y + low - 15, 12.5f, align = 2, width = half * .45f) }
            label(tr("Diese Woche"), 26 + half + gap, y + 22, 12.5f, width = half - 24)
            val bx = 26 + half + gap; val bw = half - 28; val step = bw / 7; val room = low - 48
            val most = maxOf(info.week.maxOrNull() ?: 0f, 1f)
            info.week.forEachIndexed { i, m ->
                val t = min(step * .52f, 9f); val hh = maxOf(t, room * m / most)
                pen.fill(Shapes.rect(bx + step * i + (step - t) / 2, y + low - 14 - hh, t, hh, t / 2), if (m > 0) s.hue.accent else s.track)
            }
        }
    }

    private fun blades(w: Float, h: Float) {
        card(w, h, .5f)
        tiles(info.blades, 10f, 10f, w - 20, h - 20)
    }

    private fun tiles(list: List<BladeInfo>, x: Float, y: Float, w: Float, h: Float) {
        if (list.isEmpty()) return label(tr("Noch keine {0}", info.part), x + 14, y + h / 2 + 5, 14f, width = w - 28)
        val gap = 8f
        val fits = ((w + gap) / (92 + gap)).toInt().coerceAtLeast(1)
        val shown = list.sortedByDescending { it.next }.take(fits).let { some -> list.filter { it in some } }
        val cell = (w - gap * (shown.size - 1)) / shown.size
        shown.forEachIndexed { i, b ->
            val cx = x + i * (cell + gap)
            val on = b.next && list.size > 1
            val q = Shapes.rect(cx, y, cell, h, maxOf(s.radius - 10, 12f), s.n)
            pen.fill(q, s.tile)
            if (on) pen.stroke(Shapes.rect(cx + 1, y + 1, cell - 2, h - 2, maxOf(s.radius - 11, 11f), s.n), s.hue.accent, 2f)
            val v = b.health / 100f
            if (cell > h * 1.55f || h < 88) {
                val r = min(h * .30f, 34f)
                ring(cx + r + 15, y + h / 2, r, r * .17f, v, "${b.health}", r * .72f)
                val tx = cx + r * 2 + 28
                val tw = cx + cell - tx - 8
                label(b.label, tx, y + h / 2 - 2, 14.5f, s.text, 600, width = tw)
                label(tight(b.left, 12.5f, tw, 500), tx, y + h / 2 + 16, 12.5f, width = tw)
            } else {
                val r = min((h - 62) / 2, cell * .28f).coerceAtLeast(15f)
                ring(cx + r + 14, y + r + 14, r, maxOf(r * .17f, 3.5f), v, "${b.health}", r * .72f)
                label(b.label, cx + 12, y + h - 27, 14f, s.text, 600, width = cell - 20)
                label(b.left, cx + 12, y + h - 11, 12f, width = cell - 20)
            }
            if (on) {
                val kx = cx + cell - 17; val ky = y + 17
                pen.fill(Shapes.circle(kx, ky, 8.5f), s.hue.accent)
                pen.stroke(Poly(floatArrayOf(kx - 3.6f, ky + .2f, kx - 1f, ky + 2.8f, kx + 3.8f, ky - 2.6f), false), s.hue.on, 1.9f)
            }
            hits += Hit(cx, y, cell, h, if (list.size > 1) Tap.Use(b.id) else Tap.Open)
        }
    }

    private companion object {
        const val CELL = .104f
        fun dotCols(c: Char) = (DOTS[c] ?: DOTS.getValue('–'))[0].length
        val DOTS: Map<Char, List<String>> = mapOf(
            '0' to listOf(" ### ", "#   #", "#   #", "#   #", "#   #", "#   #", " ### "),
            '1' to listOf(" # ", "## ", " # ", " # ", " # ", " # ", "###"),
            '2' to listOf(" ### ", "#   #", "    #", "   # ", "  #  ", " #   ", "#####"),
            '3' to listOf(" ### ", "#   #", "    #", "  ## ", "    #", "#   #", " ### "),
            '4' to listOf("   # ", "  ## ", " # # ", "#  # ", "#####", "   # ", "   # "),
            '5' to listOf("#####", "#    ", "#### ", "    #", "    #", "#   #", " ### "),
            '6' to listOf(" ### ", "#    ", "#    ", "#### ", "#   #", "#   #", " ### "),
            '7' to listOf("#####", "    #", "   # ", "  #  ", "  #  ", "  #  ", "  #  "),
            '8' to listOf(" ### ", "#   #", "#   #", " ### ", "#   #", "#   #", " ### "),
            '9' to listOf(" ### ", "#   #", "#   #", " ####", "    #", "    #", " ### "),
            ':' to listOf(" ", " ", "#", " ", "#", " ", " "),
            '–' to listOf("    ", "    ", "    ", "####", "    ", "    ", "    "),
        )
    }
}
