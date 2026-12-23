package com.example.stoppel.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

fun dayOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

fun weekMinutes(shaves: List<Shave>, today: LocalDate = LocalDate.now()): List<Float> {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val byDay = shaves.groupBy { dayOf(it.start) }
    return List(7) { i -> (byDay[monday.plusDays(i.toLong())]?.sumOf { it.seconds } ?: 0) / 60f }
}

object Rhythm {
    fun next(shaves: List<Shave>, today: LocalDate = LocalDate.now()): LocalDate? {
        val days = shaves.map { dayOf(it.start) }.distinct().sorted().takeLast(13)
        if (days.size < 5) return null
        val last = days.last()
        val gaps = days.zipWithNext { a, b -> java.time.temporal.ChronoUnit.DAYS.between(a, b) }.sorted()
        val counts = days.groupingBy { it.dayOfWeek }.eachCount().filterValues { it >= 2 }
        val fixed = counts.size in 1..3 && counts.values.sum() >= days.size * .8
        val expected = if (fixed) (1L..7L).map { last.plusDays(it) }.first { it.dayOfWeek in counts } else last.plusDays(gaps[gaps.size / 2])
        return maxOf(expected, today)
    }
}
