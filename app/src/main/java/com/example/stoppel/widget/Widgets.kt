package com.example.stoppel.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint as Brush
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.example.stoppel.MainActivity
import com.example.stoppel.R
import com.example.stoppel.app
import com.example.stoppel.data.tr
import com.example.stoppel.data.AppState
import com.example.stoppel.data.BladeAi
import com.example.stoppel.data.dayOf
import com.example.stoppel.data.weekMinutes
import com.example.stoppel.ui.Photos
import com.example.stoppel.ui.colors
import com.example.stoppel.ui.dayName
import com.example.stoppel.ui.daysText
import com.example.stoppel.ui.stopwatch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

open class DeviceWidget(private val kind: Kind = Kind.OVERVIEW) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = background { WidgetHost.draw(context, ids, kind) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = background { WidgetHost.draw(context, intArrayOf(id), kind) }

    override fun onDeleted(context: Context, ids: IntArray) = WidgetHost.forget(context, ids)

    override fun onRestored(context: Context, old: IntArray, new: IntArray) = WidgetHost.move(context, old, new)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WidgetHost.USE) return super.onReceive(context, intent)
        val store = context.app.store
        store.state.value.activeBlades.firstOrNull { it.id == intent.getLongExtra("blade", 0) }?.let(store::use)
        background { store.saveNow(); WidgetHost.refresh(context) }
    }

    private fun background(work: () -> Unit) {
        val pending = goAsync()
        Thread { try { work() } catch (e: Exception) { Log.e("Widget", "Zeichnen fehlgeschlagen", e) } finally { pending?.finish() } }.start()
    }
}

class ShapeWidget : DeviceWidget(Kind.SHAPE)
class BarWidget : DeviceWidget(Kind.BAR)
class LargeWidget : DeviceWidget(Kind.LARGE)
class BladesWidget : DeviceWidget(Kind.BLADES)

object WidgetHost {
    const val USE = "com.example.stoppel.KLINGE"
    val providers: Map<Kind, Class<out DeviceWidget>> = mapOf(
        Kind.OVERVIEW to DeviceWidget::class.java, Kind.SHAPE to ShapeWidget::class.java, Kind.BAR to BarWidget::class.java,
        Kind.LARGE to LargeWidget::class.java, Kind.BLADES to BladesWidget::class.java,
    )
    val os: Os = Os.of(Build.MANUFACTURER, Build.BRAND)
    private val HITS = intArrayOf(R.id.w_hit1, R.id.w_hit2, R.id.w_hit3, R.id.w_hit4, R.id.w_hit5)
    private val TAPS = intArrayOf(R.id.w_tap1, R.id.w_tap2, R.id.w_tap3, R.id.w_tap4, R.id.w_tap5)
    private var drawn: Info? = null

    private fun prefs(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    fun options(context: Context, id: Int) = Options.decode(prefs(context).getString("$id", null))
    fun save(context: Context, id: Int, o: Options) = prefs(context).edit().putString("$id", o.encode()).apply()
    fun forget(context: Context, ids: IntArray) = prefs(context).edit().apply { ids.forEach { remove("$it") } }.apply()
    fun move(context: Context, old: IntArray, new: IntArray) {
        val all = old.map { prefs(context).getString("$it", null) }
        prefs(context).edit().apply { old.forEach { remove("$it") }; new.forEachIndexed { i, id -> putString("$id", all.getOrNull(i)) } }.apply()
    }

    fun kindOf(context: Context, id: Int): Kind {
        val name = AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider?.className
        return providers.entries.firstOrNull { it.value.name == name }?.key ?: Kind.OVERVIEW
    }

    @Synchronized
    fun refresh(context: Context, changedOnly: Boolean = false) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val now = info(context.app.store.state.value)
        if (changedOnly && now == drawn) return
        drawn = now
        providers.forEach { (kind, type) -> manager.getAppWidgetIds(ComponentName(context, type)).takeIf { it.isNotEmpty() }?.let { draw(context, it, kind) } }
    }

    fun info(state: AppState): Info {
        val next = state.currentBlade?.id
        val last = state.lastShave
        return Info(
            name = state.title, bluetooth = state.product.bluetooth, battery = state.device.battery, part = state.product.category.part,
            blades = state.activeBlades.map { b ->
                val r = BladeAi.report(state, b)
                BladeInfo(b.id, b.label, r.health, if (r.daysLeft <= 0) tr("Wechseln") else tr("Noch {0}", daysText(r.daysLeft)), b.id == next)
            },
            lastDay = last?.let { dayName(it.start) }, lastTime = last?.let { stopwatch(it.seconds) },
            daysSince = last?.let { ChronoUnit.DAYS.between(dayOf(it.start), LocalDate.now()).toInt().coerceAtLeast(0) },
            week = weekMinutes(state.shaves),
        )
    }

    fun draw(context: Context, ids: IntArray, kind: Kind) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        ids.forEach { id ->
            runCatching { manager.updateAppWidget(id, build(context, id, kind, sizes(context, manager.getAppWidgetOptions(id), kind))) }
                .onFailure { Log.e("Widget", "Widget $id nicht aktualisiert", it) }
        }
    }

    fun standard(kind: Kind): SizeF = when (kind) {
        Kind.OVERVIEW -> SizeF(340f, 160f); Kind.SHAPE -> SizeF(160f, 160f); Kind.BAR -> SizeF(340f, 76f); Kind.LARGE -> SizeF(340f, 350f); Kind.BLADES -> SizeF(340f, 130f)
    }

    @Suppress("DEPRECATION")
    fun sizes(context: Context, options: Bundle, kind: Kind): List<SizeF> {
        val all = (if (Build.VERSION.SDK_INT >= 31) options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES) else null).orEmpty().filter { it.width > 20 && it.height > 20 }.distinct()
        if (all.isNotEmpty()) return if (context.resources.configuration.smallestScreenWidthDp >= 600) all.take(4) else listOf(all.minBy { it.width })
        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return listOf(if (w > 20 && h > 20) SizeF(w.toFloat(), h.toFloat()) else standard(kind))
    }

    private fun build(context: Context, id: Int, kind: Kind, sizes: List<SizeF>): RemoteViews {
        val state = context.app.store.state.value
        val info = info(state)
        val o = options(context, id)
        val metrics = context.resources.displayMetrics
        val both = Build.VERSION.SDK_INT >= 31 && o.night == null
        val limit = metrics.widthPixels.toDouble() * metrics.heightPixels * 1.5 * .8
        val need = sizes.sumOf { it.width.toDouble() * it.height } * metrics.density * metrics.density * if (both) 2 else 1
        val scale = metrics.density * min(1.0, sqrt(limit / need)).toFloat()
        val views = sizes.map { size ->
            val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            RemoteViews(context.packageName, R.layout.widget_canvas).apply {
                val (first, hits) = paint(context, state, info, o, kind, size, scale, if (both) false else dark)
                if (both) setIcon(android.R.id.background, "setImageIcon", Icon.createWithBitmap(first), Icon.createWithBitmap(paint(context, state, info, o, kind, size, scale, true).first))
                else setImageViewBitmap(android.R.id.background, first)
                setContentDescription(android.R.id.background, describe(info))
                setOnClickPendingIntent(R.id.w_root, activity(context, id * 10, Intent(context, MainActivity::class.java)))
                HITS.forEachIndexed { i, holder ->
                    val hit = hits.getOrNull(i)
                    setViewVisibility(holder, if (hit == null) android.view.View.GONE else android.view.View.VISIBLE)
                    if (hit == null) return@forEachIndexed
                    fun px(v: Float) = (v * metrics.density).roundToInt().coerceAtLeast(0)
                    setViewPadding(holder, px(hit.x), px(hit.y), px(size.width - hit.x - hit.w), px(size.height - hit.y - hit.h))
                    setOnClickPendingIntent(TAPS[i], intent(context, id * 10 + i + 1, hit.tap, state))
                    setContentDescription(TAPS[i], when (val t = hit.tap) {
                        Tap.Open -> tr("Öffnen"); Tap.Start -> if (info.bluetooth) tr("Rasur starten") else tr("Rasur eintragen")
                        is Tap.Use -> tr("{0} als Nächstes benutzen", info.blades.firstOrNull { it.id == t.blade }?.label)
                    })
                }
            }
        }
        return if (Build.VERSION.SDK_INT >= 31 && views.size > 1) RemoteViews(sizes.zip(views).toMap()) else views.first()
    }

    private fun describe(i: Info) = listOfNotNull(i.name, i.battery?.takeIf { i.bluetooth }?.let { tr("Akku {0} Prozent", it) }, i.blades.firstOrNull { it.next }?.let { "${it.label} ${it.left}" }, i.lastDay?.let { tr("Letzte Rasur {0}", it) }).joinToString(", ")

    private fun intent(context: Context, code: Int, tap: Tap, state: AppState): PendingIntent = when (tap) {
        Tap.Open -> activity(context, code, Intent(context, MainActivity::class.java))
        Tap.Start -> activity(context, code, Intent(context, MainActivity::class.java).setAction(if (state.product.bluetooth) MainActivity.ACTION_SHAVE else MainActivity.ACTION_LOG))
        is Tap.Use -> PendingIntent.getBroadcast(context, code, Intent(context, DeviceWidget::class.java).setAction(USE).putExtra("blade", tap.blade), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun activity(context: Context, code: Int, intent: Intent) =
        PendingIntent.getActivity(context, code, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun preview(context: Context, state: AppState, o: Options, kind: Kind, size: SizeF, night: Boolean): Bitmap =
        paint(context, state, info(state), o, kind, size, context.resources.displayMetrics.density, night).first

    private fun paint(context: Context, state: AppState, info: Info, o: Options, kind: Kind, size: SizeF, scale: Float, night: Boolean): Pair<Bitmap, List<Hit>> {
        val bitmap = Bitmap.createBitmap(max(1, (size.width * scale).roundToInt()), max(1, (size.height * scale).roundToInt()), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width / size.width, bitmap.height / size.height)
        val dark = o.night ?: night
        val c = colors(dark, state.product.tint)
        val hue = Hue(c.accent.toArgb(), c.onAccent.toArgb(), c.glow.toArgb(), c.glowPower)
        val radius = if (Build.VERSION.SDK_INT >= 31) (context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / context.resources.displayMetrics.density).coerceIn(12f, 40f) else null
        val art = WidgetArt(CanvasPen(context, canvas, state), info, o, kind, dark, hue, phone(context, dark), os, radius)
        return bitmap to art.draw(size.width, size.height)
    }

    private fun phone(context: Context, night: Boolean): Hue? {
        if (Build.VERSION.SDK_INT < 31) return null
        return if (night) Hue(context.getColor(android.R.color.system_accent1_200), context.getColor(android.R.color.system_accent1_800), context.getColor(android.R.color.system_accent1_400), .34f)
        else Hue(context.getColor(android.R.color.system_accent1_600), context.getColor(android.R.color.system_accent1_0), context.getColor(android.R.color.system_accent1_300), .34f)
    }
}

private class CanvasPen(private val context: Context, private val canvas: Canvas, private val state: AppState) : Pen {
    private val brush = Brush(Brush.ANTI_ALIAS_FLAG or Brush.FILTER_BITMAP_FLAG or Brush.SUBPIXEL_TEXT_FLAG)
    private val fonts = HashMap<Int, Typeface>()
    private val own = if (state.settings.ownPhoto) Photos.load(context.app.store.devicePhoto.path, 700) else null
    private val picture: Drawable? = own?.let { BitmapDrawable(context.resources, it) } ?: ContextCompat.getDrawable(context, state.product.image)?.mutate()
    override val ratio = picture?.let { it.intrinsicWidth.toFloat() / it.intrinsicHeight }?.takeIf { it > 0 } ?: .25f

    private fun path(p: Poly) = Path().apply {
        moveTo(p.pts[0], p.pts[1])
        for (i in 2 until p.pts.size step 2) lineTo(p.pts[i], p.pts[i + 1])
        if (p.closed) close()
    }

    private fun solid(color: Int, shader: Shader? = null) = brush.apply { reset(); flags = Brush.ANTI_ALIAS_FLAG or Brush.SUBPIXEL_TEXT_FLAG; style = Brush.Style.FILL; this.color = color; this.shader = shader }

    override fun fill(p: Poly, color: Int) = canvas.drawPath(path(p), solid(color))
    override fun fade(p: Poly, top: Int, bottom: Int) {
        val ys = p.pts.filterIndexed { i, _ -> i % 2 == 1 }
        canvas.drawPath(path(p), solid(-0x1000000, LinearGradient(0f, ys.min(), 0f, ys.max(), top, bottom, Shader.TileMode.CLAMP)))
    }
    override fun glow(inside: Poly, cx: Float, cy: Float, r: Float, color: Int) =
        canvas.drawPath(path(inside), solid(-0x1000000, RadialGradient(cx, cy, r, intArrayOf(color, alpha(color, (color ushr 24) / 255f * .42f), alpha(color, 0f)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)))
    override fun stroke(p: Poly, color: Int, width: Float) =
        canvas.drawPath(path(p), solid(color).apply { style = Brush.Style.STROKE; strokeWidth = width; strokeCap = Brush.Cap.ROUND; strokeJoin = Brush.Join.ROUND })

    private fun font(size: Float, weight: Int, color: Int) = solid(color).apply {
        textSize = size
        typeface = fonts.getOrPut(weight) { runCatching { ResourcesCompat.getFont(context, when (weight) { 700 -> R.font.figtree_bold; 600 -> R.font.figtree_semibold; else -> R.font.figtree_medium }) }.getOrNull() ?: Typeface.DEFAULT_BOLD }
    }
    override fun text(s: String, x: Float, base: Float, size: Float, weight: Int, color: Int, align: Int) {
        val p = font(size, weight, color)
        val w = p.measureText(s)
        canvas.drawText(s, x - when (align) { 1 -> w / 2; 2 -> w; else -> 0f }, base, p)
    }
    override fun measure(s: String, size: Float, weight: Int) = font(size, weight, 0).measureText(s)

    override fun device(inside: Poly, x: Float, y: Float, h: Float, tint: Int) {
        val d = picture ?: return
        canvas.save()
        canvas.clipPath(path(inside))
        canvas.translate(x, y)
        canvas.scale(.05f, .05f)
        d.bounds = Rect(0, 0, (h * ratio * 20).roundToInt(), (h * 20).roundToInt())
        if (own == null && state.product.photo == null) d.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
        d.isFilterBitmap = true
        d.draw(canvas)
        canvas.restore()
    }
}
