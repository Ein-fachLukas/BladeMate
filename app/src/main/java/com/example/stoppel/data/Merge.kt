package com.example.stoppel.data

import kotlin.math.abs
import kotlin.math.roundToInt

object Merge {
    private const val SAME = 20_000L
    private const val PAUSE = 10 * 60_000L

    private val Shave.end get() = start + seconds * 1000L

    private fun gap(a: Shave, start: Long, end: Long) = maxOf(0L, start - a.end, a.start - end)

    fun device(all: List<Shave>, start: Long, seconds: Int, currentMa: Int?, bladeId: Long?): List<Shave> {
        val end = start + seconds * 1000L
        val again = all.firstOrNull { it.fromDevice && (abs(it.start - start) < SAME || start >= it.start - SAME && end <= it.end + SAME / 4) }
        val near = all.filter { !it.byHand && gap(it, start, end) < PAUSE }.minByOrNull { gap(it, start, end) }
        val hand = all.lastOrNull { it.byHand && dayOf(it.start) == dayOf(start) }
        val merged = when {
            again != null -> again.copy(seconds = maxOf(again.seconds, seconds), avgCurrentMa = again.avgCurrentMa ?: currentMa)
            near != null && near.fromDevice -> near.copy(
                start = minOf(near.start, start), seconds = near.seconds + seconds,
                avgCurrentMa = if (near.avgCurrentMa != null && currentMa != null) ((near.avgCurrentMa.toDouble() * near.seconds + currentMa.toDouble() * seconds) / (near.seconds + seconds).coerceAtLeast(1)).roundToInt() else near.avgCurrentMa ?: currentMa,
            )
            near != null -> near.copy(seconds = seconds, avgCurrentMa = currentMa ?: near.avgCurrentMa, fromDevice = true)
            hand != null -> hand.copy(start = start, seconds = seconds, avgCurrentMa = currentMa, byHand = false, fromDevice = true)
            else -> Shave(id = start, start = start, seconds = seconds, bladeId = bladeId, fromDevice = true, avgCurrentMa = currentMa)
        }
        return put(all, merged)
    }

    fun timed(all: List<Shave>, shave: Shave): Pair<List<Shave>, Shave> {
        val twin = all.firstOrNull { it.fromDevice && gap(it, shave.start, shave.end) < 60_000L }
        val merged = twin?.copy(paceScore = shave.paceScore ?: twin.paceScore, motionScore = shave.motionScore ?: twin.motionScore, bladeId = shave.bladeId ?: twin.bladeId) ?: shave
        return put(all, merged) to merged
    }

    private fun put(all: List<Shave>, s: Shave) = (all.filterNot { it.id == s.id } + s).sortedBy { it.start }
}

object Technique {
    fun steady(speeds: List<Int>): Int? {
        val moving = speeds.filter { it > 0 }
        if (moving.size < 25) return null
        val jump = moving.zipWithNext { a, b -> abs(a - b) }.average()
        return (100 * (1 - (jump / moving.average()).coerceIn(0.0, 1.0))).roundToInt()
    }

    data class Verdict(val title: String, val tip: String?, val good: Boolean)

    fun verdict(shave: Shave, category: Category, usualSeconds: Int): Verdict {
        val scores = listOfNotNull(shave.paceScore, shave.motionScore)
        val shaver = category == Category.SHAVER
        val tip = when {
            shave.paceScore != null && shave.paceScore < 65 -> if (shaver) tr("Achte beim nächsten Mal auf den Druck.") else tr("Zieh beim nächsten Mal etwas langsamer.")
            shave.motionScore != null && shave.motionScore < 55 -> if (shaver) tr("Kleine Kreise bringen mehr als lange Züge.") else tr("Ruhige, gleichmäßige Züge schonen die Haut.")
            usualSeconds > 0 && shave.seconds > usualSeconds * 1.6 -> tr("Heute hat es länger gedauert als sonst.")
            else -> null
        }
        if (scores.isEmpty()) return Verdict(tr("Erledigt"), tip, true)
        val mean = scores.average()
        return Verdict(if (mean >= 82) tr("Richtig sauber geführt") else if (mean >= 62) tr("Gute Rasur") else tr("Da geht noch was"), tip, mean >= 62)
    }

    fun shavesLeft(battery: Int, usualSeconds: Int): Int = (battery * 36 / usualSeconds.coerceAtLeast(60))
}
