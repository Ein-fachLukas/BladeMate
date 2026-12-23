package com.example.stoppel.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

object Habits {
    private const val DAY = 86_400_000L

    data class Report(
        val everyDays: Double?,
        val weekday: DayOfWeek?,
        val daytime: String?,
        val averageSeconds: Int,
    )

    fun read(shaves: List<Shave>, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Report? {
        val recent = shaves.filter { it.start in now - 90 * DAY..now }
        if (recent.size < 3) return null
        val times = recent.map { Instant.ofEpochMilli(it.start).atZone(zone) }
        val days = times.map { it.toLocalDate() }.distinct().sorted()
        fun <T> most(list: List<T>, share: Double): T? = list.groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { list.size >= 4 && it.value >= list.size * share }?.key
        val clocked = recent.zip(times).filter { !it.first.byHand }.map { (_, t) -> when (t.hour) { in 4..10 -> tr("morgens"); in 11..16 -> tr("mittags"); else -> tr("abends") } }
        return Report(
            everyDays = if (days.size < 3) null else ChronoUnit.DAYS.between(days.first(), days.last()).toDouble() / (days.size - 1),
            weekday = most(days.map { it.dayOfWeek }, .34),
            daytime = most(clocked, .6),
            averageSeconds = recent.map { it.seconds }.average().roundToInt(),
        )
    }

    fun month(first: LocalDate): List<LocalDate?> {
        val lead = first.dayOfWeek.value - 1
        val cells = lead + first.lengthOfMonth()
        return List((cells + 6) / 7 * 7) { i -> (i - lead).takeIf { it in 0 until first.lengthOfMonth() }?.let { first.plusDays(it.toLong()) } }
    }
}

object Guide {
    data class Step(val title: String, val tip: String)

    fun steps(areas: Set<Area>): List<Step> = buildList {
        if (Area.FACE in areas) {
            add(Step(tr("Wangen"), tr("Kurze Züge gegen die Wuchsrichtung.")))
            add(Step(tr("Kiefer und Hals"), tr("Kinn anheben, Haut glatt ziehen, wenig Druck.")))
            add(Step(tr("Kinn"), tr("Die Klinge der Rundung folgen lassen.")))
            add(Step(tr("Oberlippe"), tr("Lippe über die Zähne ziehen.")))
            add(Step(tr("Konturen"), tr("Klinge senkrecht aufsetzen.")))
        }
        if (Area.BODY in areas) {
            add(Step(tr("Brust und Bauch"), tr("Lange, ruhige Züge.")))
            add(Step(tr("Achseln"), tr("Arm heben und aus allen Richtungen fahren.")))
            add(Step(tr("Beine"), tr("Von unten nach oben.")))
        }
        if (Area.INTIMATE in areas) {
            add(Step(tr("Kürzen"), tr("Mit Kammaufsatz beginnen.")))
            add(Step(tr("Intimbereich"), tr("Hautschutz aufstecken, Haut glatt ziehen, langsam führen.")))
        }
    }
}
