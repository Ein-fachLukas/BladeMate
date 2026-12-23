package com.example.stoppel.data

import kotlin.math.abs
import kotlin.math.max

object Cutout {
    data class Box(val left: Int, val top: Int, val width: Int, val height: Int)
    data class Result(val box: Box, val cut: Boolean)

    fun run(px: IntArray, w: Int, h: Int, tolerance: Int = 34): Result {
        val whole = Box(0, 0, w, h)
        val total = w * h
        val clear = px.count { it ushr 24 < 16 }
        if (clear > total / 20) return Result(bounds(px, w, h) ?: whole, true)

        val border = ArrayList<Int>(2 * (w + h))
        for (x in 0 until w) { border += px[x]; border += px[(h - 1) * w + x] }
        for (y in 0 until h) { border += px[y * w]; border += px[y * w + w - 1] }
        fun median(shift: Int) = border.map { it ushr shift and 255 }.sorted()[border.size / 2]
        val r = median(16); val g = median(8); val b = median(0)
        fun distance(c: Int) = max(abs((c ushr 16 and 255) - r), max(abs((c ushr 8 and 255) - g), abs((c and 255) - b)))

        val gone = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0
        fun visit(i: Int) {
            if (!gone[i] && distance(px[i]) <= tolerance) { gone[i] = true; queue[tail++] = i }
        }
        for (x in 0 until w) { visit(x); visit((h - 1) * w + x) }
        for (y in 0 until h) { visit(y * w); visit(y * w + w - 1) }
        while (head < tail) {
            val i = queue[head++]
            val x = i % w
            if (x > 0) visit(i - 1)
            if (x < w - 1) visit(i + 1)
            if (i >= w) visit(i - w)
            if (i < total - w) visit(i + w)
        }
        if (tail < total / 20 || tail > total * 98L / 100) return Result(whole, false)

        val alpha = IntArray(total)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (gone[i]) continue
            var solid = 0
            for (dy in -1..1) for (dx in -1..1) {
                val nx = x + dx
                val ny = y + dy
                if (nx !in 0 until w || ny !in 0 until h || !gone[ny * w + nx]) solid++
            }
            alpha[i] = if (solid == 9) 255 else ((solid - 3) * 42).coerceIn(0, 255)
        }
        for (i in 0 until total) px[i] = if (alpha[i] == 0) 0 else px[i] and 0xFFFFFF or (alpha[i] shl 24)
        return Result(bounds(px, w, h) ?: whole, true)
    }

    private fun bounds(px: IntArray, w: Int, h: Int): Box? {
        var l = w; var t = h; var r = -1; var b = -1
        for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] ushr 24 > 40) {
            if (x < l) l = x
            if (x > r) r = x
            if (y < t) t = y
            if (y > b) b = y
        }
        return if (r < 0) null else Box(l, t, r - l + 1, b - t + 1)
    }
}
