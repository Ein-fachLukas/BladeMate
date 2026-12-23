package com.example.stoppel.data

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object BladeAi {
    data class Report(
        val health: Int,
        val daysLeft: Int,
        val range: IntRange,
        val confidence: Int,
        val ratings: Int,
        val usedMinutes: Int,
        val shaves: Int,
        val signals: List<String>,
    )

    private const val DAY = 86_400_000L
    private const val SPREAD = 0.42
    private const val POINTS = 140
    private const val HALF_LIFE = 21.0

    private class Belief(center: Double) {
        val grid = DoubleArray(POINTS) { center * exp(ln(5.0) * (2.0 * it / (POINTS - 1) - 1)) }
        val p = DoubleArray(POINTS) { i -> val z = ln(grid[i] / center) / SPREAD; exp(-z * z / 2) }

        fun learn(likelihood: (Double) -> Double) {
            for (i in p.indices) p[i] *= likelihood(grid[i])
            normalize()
        }

        fun normalize() { val s = p.sum(); for (i in p.indices) p[i] /= s }
        fun mean(): Double { normalize(); return p.indices.sumOf { grid[it] * p[it] } }
        fun sd(): Double { val m = mean(); return sqrt(p.indices.sumOf { (grid[it] - m) * (grid[it] - m) * p[it] }) }
        fun quantile(q: Double): Double {
            normalize()
            var s = 0.0
            for (i in p.indices) { s += p[i]; if (s >= q) return grid[i] }
            return grid.last()
        }
    }

    fun wear(shave: Shave, profile: Profile, daysOfGrowth: Double, face: Boolean = true): Double {
        val hair = if (face) doubleArrayOf(0.8, 1.0, 1.28)[profile.thickness] else 1.0
        val dense = if (face) doubleArrayOf(0.88, 1.0, 1.15)[profile.density] else 1.0
        val growth = 0.85 + 0.05 * daysOfGrowth.coerceIn(0.0, 8.0)
        return shave.seconds / 60.0 * hair * dense * growth
    }

    fun reports(state: AppState, now: Long = System.currentTimeMillis()): Map<Long, Report> =
        state.activeBlades.associate { it.id to report(state, it, now) }

    fun report(state: AppState, blade: Blade, now: Long = System.currentTimeMillis(), limit: Int = state.product.category.maxDays): Report {
        val typical = state.product.category.typicalMinutes
        val others = state.blades.map { it.areas }.distinct().filter { it != blade.areas }
            .mapNotNull { areas -> learn(state, areas, typical, now).takeIf { it.ratings > 0 }?.let { ln(it.belief.mean() / baseline(typical)) } }
        val start = typical * exp(if (others.isEmpty()) 0.0 else others.average() / 2)
        val known = learn(state, blade.areas, start, now)
        val belief = known.belief
        val wears = known.wears[blade.id].orEmpty()
        val used = wears.filter { it.first >= blade.baseAt }.sumOf { it.second }
        val left = blade.base / 100.0
        val mean = belief.mean()
        val (perDay, doubt) = perDay(state, wears, now)
        val age = ((now - blade.baseAt).toDouble() / DAY).coerceAtLeast(0.0)
        val rest = (limit * left - age).coerceAtLeast(0.0)
        fun days(capacity: Double) = ((capacity * left - used) / perDay).coerceIn(0.0, rest).roundToInt()
        return Report(
            health = (minOf(left - used / mean, left - age / limit) * 100).roundToInt().coerceIn(0, 100),
            daysLeft = days(mean),
            range = (days(belief.quantile(0.1)) / (1 + doubt * .6)).roundToInt()..(days(belief.quantile(0.9)) * (1 + doubt * .6)).coerceAtMost(rest).roundToInt(),
            confidence = ((1 - belief.sd() / mean / (SPREAD * 1.15)) * 85 + 12).roundToInt().coerceIn(5, 97),
            ratings = known.ratings,
            usedMinutes = (state.shaves.filter { it.bladeId == blade.id }.sumOf { it.seconds } / 60.0).roundToInt(),
            shaves = wears.size,
            signals = signals(state, blade, mean / typical, known.ratings),
        )
    }

    private fun baseline(center: Double) = Belief(center).mean()

    private class Known(val belief: Belief, val ratings: Int, val wears: Map<Long, List<Pair<Long, Double>>>)

    private fun learn(state: AppState, areas: Set<Area>, center: Double, now: Long): Known {
        val belief = Belief(center)
        val blades = state.blades.filter { it.areas == areas }.associateBy { it.id }
        val ids = blades.keys
        val shaves = state.shaves.filter { it.bladeId in ids && it.start <= now }.sortedBy { it.start }
        val used = HashMap<Long, Double>()
        val wears = HashMap<Long, MutableList<Pair<Long, Double>>>()
        val currents = HashMap<Long, MutableList<Int>>()
        var ratings = 0
        shaves.forEachIndexed { i, shave ->
            val id = shave.bladeId!!
            val gap = if (i == 0) 7.0 / state.profile.shavesPerWeek else (shave.start - shaves[i - 1].start).toDouble() / DAY
            val w = wear(shave, state.profile, gap, Area.FACE in areas)
            wears.getOrPut(id) { ArrayList() } += shave.start to w
            val blade = blades.getValue(id)
            if (shave.start < blade.baseAt) return@forEachIndexed
            val gone = 1 - blade.base / 100.0
            val sum = (used[id] ?: 0.0) + w
            used[id] = sum
            fun ratio(capacity: Double) = gone + sum / capacity
            shave.cut?.let { cut -> ratings++; belief.learn { cutFits(cut, ratio(it)) } }
            when (shave.skin) {
                Skin.IRRITATED -> belief.learn { 0.45 + 0.25 * dull(ratio(it)) }
                Skin.CALM -> belief.learn { 0.60 - 0.15 * dull(ratio(it)) }
                else -> Unit
            }
            shave.avgCurrentMa?.let { ma ->
                val list = currents.getOrPut(id) { ArrayList() }
                list += ma
                if (rise(list) > 0.20) belief.learn { 0.45 + 0.30 * dull(ratio(it)) }
            }
        }
        blades.values.forEach { old ->
            val sum = used[old.id] ?: return@forEach
            val next = blades.values.any { it.id != old.id && it.installed == old.retired }
            if (next && sum > 0) belief.learn { 0.30 + 0.70 * dull(1 - old.base / 100.0 + sum / it) }
        }
        val current = state.currentBlade
        val reported = state.device.headRemaining
        if (reported != null && current != null && current.areas == areas && (used[current.id] ?: 0.0) > 0) {
            val sum = used.getValue(current.id)
            val gone = 1 - current.base / 100.0
            belief.learn { c -> val z = (gone + sum / c - (1 - reported / 100.0)) / 0.28; 0.15 + 0.85 * exp(-z * z / 2) }
        }
        return Known(belief, ratings, wears)
    }

    private fun dull(r: Double) = sigmoid((r - 0.80) / 0.11)

    private fun cutFits(cut: Cut, r: Double): Double {
        val notSmooth = sigmoid((r - 0.68) / 0.11)
        val pulls = sigmoid((r - 0.98) / 0.09)
        val p = when (cut) {
            Cut.SMOOTH -> 1 - notSmooth
            Cut.PULLS -> pulls
            Cut.OKAY -> (notSmooth - pulls).coerceAtLeast(0.0)
        }
        return 0.04 + 0.96 * p
    }

    private fun rise(values: List<Int>): Double {
        if (values.size < 6) return 0.0
        fun middle(l: List<Int>) = l.sorted()[l.size / 2].toDouble()
        val first = middle(values.take(3))
        return if (first <= 0) 0.0 else middle(values.takeLast(3)) / first - 1
    }

    private fun perDay(state: AppState, wears: List<Pair<Long, Double>>, now: Long): Pair<Double, Double> {
        val habit = state.profile.shavesPerWeek * 5.0 / 7 / state.activeBlades.size.coerceAtLeast(1)
        val recent = wears.filter { now - it.first in 0..120 * DAY }
        if (recent.isEmpty()) return habit to 0.5
        val span = ((now - recent.first().first).toDouble() / DAY).coerceAtLeast(1.0)
        fun weight(days: Double) = 0.5.pow(days / HALF_LIFE)
        val area = HALF_LIFE / ln(2.0) * (1 - weight(span))
        val rate = recent.sumOf { it.second * weight((now - it.first).toDouble() / DAY) } / area
        val trust = (span / 21).coerceAtMost(1.0)
        return (rate * trust + habit * (1 - trust)).coerceAtLeast(0.08) to (1 / sqrt(recent.size.toDouble())).coerceAtMost(0.6)
    }

    private fun signals(state: AppState, blade: Blade, factor: Double, ratings: Int): List<String> = buildList {
        val own = state.shaves.filter { it.bladeId == blade.id }
        val pulls = own.filter { it.cut != null }.takeLastWhile { it.cut == Cut.PULLS }.size
        if (pulls > 0) add(if (pulls == 1) tr("Hat bei der letzten Bewertung gezogen.") else tr("Zieht seit {0} Rasuren.", pulls))
        val load = rise(own.mapNotNull { it.avgCurrentMa })
        if (load > 0.20) add(tr("Der Motor arbeitet {0} % schwerer als am Anfang.", (load * 100).roundToInt()))
        val delta = ((factor - 1) * 100).roundToInt()
        if (ratings >= 3 && delta <= -10) add(tr("Hält bei dir etwa {0} % kürzer als üblich.", -delta))
        if (ratings >= 3 && delta >= 10) add(tr("Hält bei dir etwa {0} % länger als üblich.", delta))
    }

    private fun sigmoid(x: Double) = 1 / (1 + exp(-x))
}
