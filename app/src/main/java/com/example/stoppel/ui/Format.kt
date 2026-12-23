package com.example.stoppel.ui

import com.example.stoppel.data.Lang
import com.example.stoppel.data.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private fun at(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
private fun fmt(pattern: String) = DateTimeFormatter.ofPattern(pattern, Lang.locale)

fun clock(ms: Long): String = at(ms).format(fmt("HH:mm"))

fun dayName(ms: Long): String {
    val d = at(ms).toLocalDate()
    val days = ChronoUnit.DAYS.between(d, LocalDate.now())
    return when {
        days == 0L -> tr("Heute")
        days == 1L -> tr("Gestern")
        days in 2..6 -> d.format(fmt("EEEE"))
        d.year == LocalDate.now().year -> d.format(fmt(tr("d. MMM")))
        else -> d.format(fmt(tr("d. MMM yyyy")))
    }
}

fun ago(ms: Long, now: Long = System.currentTimeMillis()): String {
    val min = ((now - ms) / 60_000).coerceAtLeast(0)
    val days = ChronoUnit.DAYS.between(at(ms).toLocalDate(), at(now).toLocalDate())
    return when {
        min < 1 -> tr("gerade eben")
        min < 60 -> tr("vor {0} Min.", min)
        days == 0L -> tr("vor {0} Std.", min / 60)
        days == 1L -> tr("gestern")
        else -> tr("vor {0} Tagen", days)
    }
}

fun stopwatch(seconds: Int): String = "%d:%02d".format(Lang.locale, seconds / 60, seconds % 60)

fun daysText(days: Int): String = when {
    days <= 0 -> tr("heute")
    days == 1 -> tr("1 Tag")
    days < 21 -> tr("{0} Tage", days)
    days < 60 -> tr("{0} Wochen", (days + 3) / 7)
    else -> tr("{0} Monate", (days + 15) / 30)
}
