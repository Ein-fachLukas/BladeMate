package com.example.stoppel.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.stoppel.R
import com.example.stoppel.data.ThemeMode
import com.example.stoppel.data.Tint

@Immutable
data class Colors(
    val dark: Boolean,
    val back: Color,
    val surface: Color,
    val raised: Color,
    val line: Color,
    val text: Color,
    val soft: Color,
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val warn: Color,
    val bad: Color,
    val glow: Color,
    val glowPower: Float,
)

private class Shade(val glow: Long, val accent: Long, val on: Long, val text: Long, val strength: Float)

private val Shades: Map<Tint, Pair<Shade, Shade>> = mapOf(
    Tint.LIME to (Shade(0xFFC4E538, 0xFFC4E538, 0xFF161B00, 0xFFC4E538, .42f) to Shade(0xFFB0DC28, 0xFFB4DA2A, 0xFF161B00, 0xFF557000, .40f)),
    Tint.SILVER to (Shade(0xFFE8E046, 0xFFE8E04E, 0xFF1B1900, 0xFFE8E04E, .34f) to Shade(0xFFECE246, 0xFFE3DA3C, 0xFF1B1900, 0xFF686200, .42f)),
    Tint.PRO to (Shade(0xFFB0967A, 0xFFDDCFBF, 0xFF1E1812, 0xFFDDCFBF, .46f) to Shade(0xFF967E68, 0xFF4B4139, 0xFFFFFFFF, 0xFF4B4139, .34f)),
    Tint.INTIMATE to (Shade(0xFFFFFFFF, 0xFFF4F5F4, 0xFF111111, 0xFFF4F5F4, .30f) to Shade(0xFF101211, 0xFF1A1C1B, 0xFFFFFFFF, 0xFF1A1C1B, .28f)),
    Tint.GREEN to (Shade(0xFF1FC463, 0xFF3BE07F, 0xFF00210D, 0xFF3BE07F, .44f) to Shade(0xFF3ADB7D, 0xFF34CE73, 0xFF00210D, 0xFF08763A, .36f)),
    Tint.BLUE to (Shade(0xFF4682FF, 0xFF86B4FF, 0xFF001B40, 0xFF86B4FF, .44f) to Shade(0xFF4682FF, 0xFF2B66DE, 0xFFFFFFFF, 0xFF2B66DE, .30f)),
    Tint.TEAL to (Shade(0xFF22B8AE, 0xFF62DCD3, 0xFF00201E, 0xFF62DCD3, .42f) to Shade(0xFF35C9BF, 0xFF0B837B, 0xFFFFFFFF, 0xFF0B766F, .32f)),
    Tint.COPPER to (Shade(0xFFD0713A, 0xFFF2A974, 0xFF2A1000, 0xFFF2A974, .42f) to Shade(0xFFE8894E, 0xFFB65722, 0xFFFFFFFF, 0xFFA34A18, .32f)),
    Tint.SKY to (Shade(0xFF2E9CC8, 0xFF7ED2F0, 0xFF001F2B, 0xFF7ED2F0, .42f) to Shade(0xFF4DB9E2, 0xFF0F7CA3, 0xFFFFFFFF, 0xFF0C6D90, .32f)),
    Tint.AMBER to (Shade(0xFFD99A1C, 0xFFF4C454, 0xFF261A00, 0xFFF4C454, .38f) to Shade(0xFFF2B93A, 0xFFF0B32E, 0xFF261A00, 0xFF805700, .38f)),
)

fun colors(dark: Boolean, tint: Tint): Colors {
    val s = Shades.getValue(tint).let { if (dark) it.first else it.second }
    return if (dark) Colors(
        true, Color(0xFF000000), Color(0xFF161817), Color(0xFF2B2E2C), Color(0xFF242725), Color(0xFFF5F6F5), Color(0xFF9A9E9C),
        Color(s.accent), Color(s.on), Color(s.text), Color(0xFFF5B041), Color(0xFFFF6B60), Color(s.glow), s.strength,
    ) else Colors(
        false, Color(0xFFF1F4F2), Color(0xFFFFFFFF), Color(0xFFE4E9E6), Color(0xFFE8ECEA), Color(0xFF101412), Color(0xFF5E6561),
        Color(s.accent), Color(s.on), Color(s.text), Color(0xFF9A5B00), Color(0xFFC4302B), Color(s.glow), s.strength,
    )
}

val LocalColors = staticCompositionLocalOf { colors(true, Tint.LIME) }
val C: Colors @Composable @ReadOnlyComposable get() = LocalColors.current

val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

private fun style(size: Int, line: Int, weight: FontWeight, track: Double = 0.0) = TextStyle(
    fontFamily = Figtree, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = track.sp, fontFeatureSettings = "tnum",
)

object Type {
    val Huge = style(84, 88, FontWeight.Bold, -3.0)
    val Big = style(64, 64, FontWeight.Bold, -2.5)
    val Title = style(30, 36, FontWeight.Bold, -0.5)
    val Head = style(22, 28, FontWeight.Bold, -0.2)
    val Strong = style(17, 23, FontWeight.SemiBold)
    val Body = style(16, 23, FontWeight.Normal)
    val Number = style(34, 40, FontWeight.Bold, -0.5)
    val Small = style(14, 19, FontWeight.Medium)
    val Tiny = style(12, 16, FontWeight.SemiBold)
}

@Composable
fun AppTheme(mode: ThemeMode, tint: Tint, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val c = androidx.compose.runtime.remember(dark, tint) { colors(dark, tint) }
    val view = LocalView.current
    DisposableEffect(dark) {
        val window = (view.context as? Activity)?.window
        val control = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = control?.isAppearanceLightStatusBars
        control?.apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        window?.decorView?.setBackgroundColor(if (dark) 0xFF000000.toInt() else 0xFFF1F4F2.toInt())
        onDispose { if (before != null) control.apply { isAppearanceLightStatusBars = before; isAppearanceLightNavigationBars = before } }
    }
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.accentText, onPrimary = c.onAccent, background = c.back, onBackground = c.text, surface = c.surface, onSurface = c.text,
        onSurfaceVariant = c.soft, surfaceContainerHigh = c.surface, surfaceContainerLow = c.surface, error = c.bad,
    )
    CompositionLocalProvider(LocalColors provides c) {
        MaterialTheme(scheme, typography = Typography(bodyLarge = Type.Body, bodyMedium = Type.Body, labelLarge = Type.Strong), content = content)
    }
}
