package com.example.stoppel.data

import androidx.annotation.DrawableRes
import com.example.stoppel.R

enum class Category(
    private val nameDe: String,
    private val partDe: String,
    private val genderDe: String,
    val typicalMinutes: Double,
    val maxDays: Int,
    @param:DrawableRes val outline: Int,
) {
    ONEBLADE("OneBlade", "Klinge", "Neue", 175.0, 120, R.drawable.outline_oneblade),
    SHAVER("Rasierer", "Scherkopf", "Neuer", 1_500.0, 730, R.drawable.outline_shaver),
    TRIMMER("Barttrimmer", "Schneidkopf", "Neuer", 2_400.0, 730, R.drawable.outline_trimmer),
    MULTI("Multigroomer", "Schneidkopf", "Neuer", 2_400.0, 730, R.drawable.outline_trimmer),
    BODY("Körpertrimmer", "Scherkopf", "Neuer", 1_500.0, 730, R.drawable.outline_body),
    CLIPPER("Haarschneider", "Schneidkopf", "Neuer", 2_400.0, 730, R.drawable.outline_clipper);

    val label: String get() = tr(nameDe)
    val part: String get() = tr(partDe)
    val partGender: String get() = tr(genderDe)
}

enum class Tint { LIME, SILVER, PRO, INTIMATE, GREEN, BLUE, TEAL, COPPER, SKY, AMBER }

data class Product(
    val id: String,
    val category: Category,
    val name: String,
    val models: String,
    val bluetooth: Boolean = false,
    val tint: Tint = Tint.GREEN,
    @param:DrawableRes val photo: Int? = null,
) {
    val image: Int get() = photo ?: category.outline
    val short: String get() = name.removeSuffix(" Connected")
}

object Catalog {
    val all: List<Product> = listOf(
        Product("ob360c", Category.ONEBLADE, "OneBlade 360 Connected", "QP45, QP46", true, Tint.LIME, R.drawable.device_lime),
        Product("obpro360c", Category.ONEBLADE, "OneBlade Pro 360 Connected", "QP74, QP76", true, Tint.PRO, R.drawable.device_pro),
        Product("ob360", Category.ONEBLADE, "OneBlade 360", "QP27, QP28, QP34, QP35, QP36", false, Tint.SILVER, R.drawable.device_silver),
        Product("obpro360", Category.ONEBLADE, "OneBlade Pro", "QP65, QP66", false, Tint.PRO, R.drawable.device_pro),
        Product("ob", Category.ONEBLADE, "OneBlade Original", "QP14, QP15, QP16, QP25, QP26", false, Tint.LIME, R.drawable.device_original),
        Product("obint", Category.ONEBLADE, "OneBlade Intimate", "QP19", false, Tint.INTIMATE, R.drawable.device_intimate),
        Product("obfirst", Category.ONEBLADE, "OneBlade First Shave", "QP13"),
        Product("s9000", Category.SHAVER, "Shaver 9000", "S95, S96, S98, S99", true, Tint.BLUE),
        Product("i9000", Category.SHAVER, "i9000 Prestige", "XP92, XP94", true, Tint.COPPER),
        Product("s8000", Category.SHAVER, "Shaver 8000", "S86", true, Tint.BLUE),
        Product("s7000", Category.SHAVER, "Shaver 7000", "S73, S76, S77, S78, S79", true, Tint.SKY),
    ) + series(Category.TRIMMER, Tint.TEAL, "Beardtrimmer", "BT", 9, 7, 5, 3, 1) +
        series(Category.MULTI, Tint.COPPER, "Multigroom", "MG", 9, 7, 5, 3, 1) +
        series(Category.BODY, Tint.SKY, "Bodygroom", "BG", 9, 7, 5, 3, 1) +
        series(Category.CLIPPER, Tint.AMBER, "Hairclipper", "HC", 9, 7, 5, 3).map { if (it.id == "hc5") it.copy(models = "HC5, QC5") else it }

    val models: List<String> = (
        "QP4530 QP4630 QP4631 QP7400 QP7420 QP7600 QP7620 QP7631 QP7632 S7388 S7399 S7618 S7700 S7731 S7732 S7735 S7782 S7783 S7785 " +
            "S7786 S7788 S7800 S7832 S7836 S7837 S7882 S7885 S7886 S7887 S7888 S7900 S7910 S7930 S7940 S7950 S7960 S7970 S7980 S8692 S8696 " +
            "S8697 S9502 S9507 S9606 S9618 S9642 S9646 S9647 S9696 S9697 S9889 S9900 S9931 S9932 S9933 S9935 S9936 S9939 S9966 S9973 S9974 " +
            "S9975 S9976 S9977 S9979 S9980 S9981 S9982 S9983 S9984 S9985 S9986 S9987 S9988 S9989 XP9201 XP9202 XP9400 XP9402 XP9405"
        ).split(" ")

    private fun series(c: Category, tint: Tint, name: String, code: String, vararg numbers: Int) =
        numbers.map { Product("${code.lowercase()}$it", c, "$name ${it}000", "$code$it", tint = tint) }

    fun byId(id: String?): Product = all.firstOrNull { it.id == id } ?: all.first()

    fun find(text: String): Product? {
        val code = Regex("(QP|XP|BT|MG|BG|HC|QC|S)\\s?(\\d{2,4})").find(text.uppercase()) ?: return null
        val number = code.groupValues[1] + code.groupValues[2]
        return all.firstOrNull { p -> p.models.split(", ").any { number.startsWith(it) } }
    }

    fun search(text: String): List<Pair<String, Product>> {
        val words = text.substringBefore('/').uppercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return all.map { it.name to it }
        val q = repair(words.joinToString(""))
        val digits = q.takeIf { it.length >= 2 && it.all(Char::isDigit) }
        fun fits(code: String) = code.startsWith(q) || digits != null && code.filter(Char::isDigit).startsWith(digits)
        fun rows(list: List<String>) = list.mapNotNull { m -> find(m)?.let { m to it } }

        val exact = rows(models.filter(::fits))
        val series = all.filter { p -> p.models.split(", ").any { c -> fits(c) || c.length > 3 && q.startsWith(c) || digits != null && digits.length >= 4 && c.length > 3 && digits.startsWith(c.filter(Char::isDigit)) } }
        val named = all.filter { p -> val have = p.words(); words.all { w -> have.any { w in it } } }
        val own = if (exact.isEmpty() && q.length >= 6) listOfNotNull(find(q)?.let { q to it }) else emptyList()
        val hits = (exact + own + (named + series).map { it.name to it }).distinctBy { it.first }
        if (hits.isNotEmpty() || q.length < 4) return hits.take(24)
        val near = rows(models.filter { close(it, q) }) + all.filter { p -> val have = p.words(); words.all { w -> have.any { w in it || w.length > 3 && close(it, w) } } }.map { it.name to it }
        return near.distinctBy { it.first }.take(8)
    }

    private fun Product.words(): List<String> =
        name.uppercase().split(" ") + name.uppercase().replace(" ", "") + category.label.uppercase() + when (category) {
            Category.ONEBLADE -> listOf("KLINGE", "BLADE")
            Category.SHAVER -> listOf("RASIERER", "SCHERKOPF", "SHAVER")
            Category.TRIMMER -> listOf("BARTTRIMMER", "BARTSCHNEIDER", "BEARD")
            Category.MULTI -> listOf("BART", "BEARD", "SET")
            Category.BODY -> listOf("KÖRPERTRIMMER", "KÖRPERRASIERER", "BODY")
            Category.CLIPPER -> listOf("HAARSCHNEIDER", "HAARSCHNEIDEMASCHINE", "HAIR")
        } + if (bluetooth) listOf("BLUETOOTH") else emptyList()

    private fun repair(q: String): String {
        val s = Regex("^[O0G]P(?=[0-9OI])").replace(q, "QP")
        val m = Regex("^(QP|XP|BT|MG|BG|HC|QC|S)([0-9OI]{2,})$").find(s) ?: return s
        return m.groupValues[1] + m.groupValues[2].replace('O', '0').replace('I', '1')
    }

    private fun close(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        val start = a.zip(b).takeWhile { (x, y) -> x == y }.size
        val x = a.drop(start); val y = b.drop(start)
        return x.drop(1) == y.drop(1) || x.drop(1) == y || x == y.drop(1)
    }
}

object Firmware {
    private val latest = mapOf(
        "300015308841" to "2.5.3",
        "300015308881" to "2.5.6",
        "300015308921" to "3.1.9",
    )

    fun update(software: String?): String? {
        val part = software?.substringBefore('-') ?: return null
        val now = software.substringAfter('-', "").ifBlank { return null }
        val new = latest[part] ?: return null
        return new.takeIf { compare(it, now) > 0 }
    }

    private fun compare(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }
}
