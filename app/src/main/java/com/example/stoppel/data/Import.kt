package com.example.stoppel.data

import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipInputStream

object Import {
    data class Entry(val start: Long, val seconds: Int, val currentMa: Int? = null)

    data class Result(val entries: List<Entry>, val outline: List<String>)

    private const val MAX_BYTES = 40 * 1024 * 1024

    fun read(bytes: ByteArray, now: Long = System.currentTimeMillis()): Result {
        val records = ArrayList<Map<String, String>>()
        texts(bytes).forEach { records += records(it) }
        val entries = records.mapNotNull { entry(it, now) }.sortedBy { it.start }
        val unique = ArrayList<Entry>()
        for (e in entries) {
            val last = unique.lastOrNull()
            if (last != null && e.start - last.start < 60_000) {
                if (last.currentMa == null && e.currentMa != null) unique[unique.lastIndex] = last.copy(currentMa = e.currentMa)
            } else unique += e
        }
        val outline = if (unique.isNotEmpty()) emptyList() else records.map { it.keys.joinToString(", ") }.distinct().take(40)
        return Result(unique, outline)
    }

    private fun texts(bytes: ByteArray): List<String> {
        val zip = bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!zip) return listOf(decode(bytes))
        val out = ArrayList<String>()
        var left = MAX_BYTES
        ZipInputStream(ByteArrayInputStream(bytes)).use { stream ->
            while (true) {
                val item = stream.nextEntry ?: break
                val name = item.name.lowercase()
                if (item.isDirectory || !(name.endsWith(".json") || name.endsWith(".csv") || name.endsWith(".txt") || name.endsWith(".zip"))) continue
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(16_384)
                while (true) {
                    val n = stream.read(chunk)
                    if (n < 0) break
                    left -= n
                    if (left < 0) return out
                    buffer.write(chunk, 0, n)
                }
                val content = buffer.toByteArray()
                if (name.endsWith(".zip")) out += texts(content) else out += decode(content)
            }
        }
        return out
    }

    private fun decode(b: ByteArray): String = when {
        b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, Charsets.UTF_16LE)
        else -> b.decodeToString()
    }.removePrefix("\uFEFF").trim()

    private fun records(text: String): List<Map<String, String>> {
        if (text.startsWith("{") || text.startsWith("[")) {
            val whole = runCatching { Json(text).parse() }.getOrNull()
            val roots = if (whole != null) listOf(whole) else text.lines().mapNotNull { runCatching { Json(it.trim()).parse() }.getOrNull() }
            return ArrayList<Map<String, String>>().also { out -> roots.forEach { walk(it, out) } }
        }
        return csv(text)
    }

    private fun walk(node: Any?, out: MutableList<Map<String, String>>) {
        when (node) {
            is List<*> -> node.forEach { walk(it, out) }
            is Map<*, *> -> {
                val fields = LinkedHashMap<String, String>()
                fun add(key: String, value: Any?) { if (value is String) fields.putIfAbsent(key, value) }
                node.forEach { (k, v) -> add(k.toString(), v) }
                node.forEach { (k, v) ->
                    when (v) {
                        is Map<*, *> -> v.forEach { (k2, v2) -> add("$k.$k2", v2) }
                        is List<*> -> v.forEach { pair(it)?.let { (a, b) -> add(a, b) } }
                    }
                }
                pair(node)?.let { (a, b) -> add(a, b) }
                if (fields.isNotEmpty()) out += fields
                node.values.forEach { if (it is Map<*, *> || it is List<*>) walk(it, out) }
            }
        }
    }

    private fun pair(node: Any?): Pair<String, String>? {
        val m = node as? Map<*, *> ?: return null
        val name = listOf("type", "key", "name").firstNotNullOfOrNull { m[it] as? String } ?: return null
        val value = m["value"] as? String ?: return null
        val unit = m["unit"] as? String
        return (if (unit == null) name else "$name [$unit]") to value
    }

    private fun csv(text: String): List<Map<String, String>> {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.size < 2) return emptyList()
        val mark = listOf(';', '\t', ',').maxBy { c -> lines[0].count { it == c } }
        if (mark !in lines[0]) return emptyList()
        val head = cells(lines[0], mark)
        return lines.drop(1).map { line -> head.zip(cells(line, mark)).toMap().filterValues { it.isNotBlank() } }
    }

    private fun cells(line: String, mark: Char): List<String> {
        val out = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && quoted && line.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == mark && !quoted -> { out += cell.toString().trim(); cell.clear() }
                else -> cell.append(c)
            }
            i++
        }
        return out + cell.toString().trim()
    }

    private val timeKey = Regex("start|begin|time|date|datum|uhrzeit|zeit|recorded|created", RegexOption.IGNORE_CASE)
    private val notStart = Regex("end|stop|updat|modif|sync|expir|zone|birth|duration|dauer|shav\\w*time|operat\\w*time|laufzeit|remain|last", RegexOption.IGNORE_CASE)
    private val endKey = Regex("end|stop", RegexOption.IGNORE_CASE)
    private val durationKey = Regex("duration|dauer|shav\\w*[ _]?time|operat\\w*[ _]?time|session[ _]?length|laufzeit|seconds|minutes", RegexOption.IGNORE_CASE)
    private val notDuration = Regex("remain|total|target|average|avg|last|since|blade|head|battery|clean", RegexOption.IGNORE_CASE)
    private val currentKey = Regex("(avg|average|mean|motor)\\w*[ _.]?current", RegexOption.IGNORE_CASE)

    private fun entry(f: Map<String, String>, now: Long): Entry? {
        val starts = f.filterKeys { timeKey.containsMatchIn(it) && !notStart.containsMatchIn(it.substringAfterLast('.')) }
            .entries.sortedBy { if (it.key.contains("start", true) || it.key.contains("begin", true)) 0 else 1 }
        val start = starts.firstNotNullOfOrNull { time(it.value, now) } ?: dateAndTime(starts.map { it.value }, now) ?: return null
        val seconds = f.entries.filter { durationKey.containsMatchIn(it.key) && !notDuration.containsMatchIn(it.key) }
            .firstNotNullOfOrNull { seconds(it.key, it.value, f["unit"]) }
            ?: f.entries.filter { endKey.containsMatchIn(it.key) && timeKey.containsMatchIn(it.key) }
                .firstNotNullOfOrNull { time(it.value, now) }?.let { ((it - start) / 1000).toInt() }
        if (seconds == null || seconds !in 10..7_200) return null
        val current = f.entries.firstOrNull { currentKey.containsMatchIn(it.key) }?.value?.toDoubleOrNull()?.toInt()?.takeIf { it in 1..5_000 }
        return Entry(start, seconds, current)
    }

    private val formats = listOf("dd.MM.yyyy HH:mm:ss", "dd.MM.yyyy HH:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "dd/MM/yyyy HH:mm:ss", "dd/MM/yyyy HH:mm", "dd-MM-yyyy HH:mm:ss", "dd-MM-yyyy HH:mm")
        .map { DateTimeFormatter.ofPattern(it) }

    private fun time(raw: String, now: Long): Long? {
        val v = raw.trim()
        val zone = ZoneId.systemDefault()
        val ms = v.toDoubleOrNull()?.toLong()?.let { n ->
            when (n) { in 1_400_000_000L..4_000_000_000L -> n * 1000; in 1_400_000_000_000L..4_000_000_000_000L -> n; else -> return null }
        } ?: runCatching { Instant.parse(v).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(v.replace(Regex("([+-]\\d\\d)(\\d\\d)$"), "$1:$2")).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(v.replace(' ', 'T')).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
            ?: formats.firstNotNullOfOrNull { runCatching { LocalDateTime.parse(v.replace(",", ""), it).atZone(zone).toInstant().toEpochMilli() }.getOrNull() }
        return ms?.takeIf { it in 1_400_000_000_000L..(now + 86_400_000L) }
    }

    private fun dateAndTime(values: List<String>, now: Long): Long? {
        val date = values.firstNotNullOfOrNull { v ->
            runCatching { LocalDate.parse(v) }.getOrNull()
                ?: listOf("dd.MM.yyyy", "dd/MM/yyyy", "dd-MM-yyyy").firstNotNullOfOrNull { runCatching { LocalDate.parse(v, DateTimeFormatter.ofPattern(it)) }.getOrNull() }
        } ?: return null
        val clock = values.firstNotNullOfOrNull { runCatching { LocalTime.parse(it) }.getOrNull() } ?: LocalTime.NOON
        return date.atTime(clock).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli().takeIf { it <= now + 86_400_000L }
    }

    private fun seconds(key: String, raw: String, unit: String?): Int? {
        val v = raw.trim().replace(',', '.')
        if (v.startsWith("PT", true)) return runCatching { java.time.Duration.parse(v).seconds.toInt() }.getOrNull()
        Regex("^(?:(\\d+):)?(\\d{1,3}):(\\d\\d)$").find(v)?.let { m ->
            return (m.groupValues[1].toIntOrNull() ?: 0) * 3600 + m.groupValues[2].toInt() * 60 + m.groupValues[3].toInt()
        }
        val n = Regex("^[\\d.]+").find(v)?.value?.toDoubleOrNull() ?: return null
        val hint = "$key ${unit.orEmpty()} ${v.dropWhile { it.isDigit() || it == '.' }}".lowercase()
        val factor = when {
            Regex("milli|\\bms\\b|_ms|inms").containsMatchIn(hint) -> .001
            Regex("min").containsMatchIn(hint) -> 60.0
            n > 7_200 -> .001
            else -> 1.0
        }
        return (n * factor).toInt()
    }

    private class Json(private val s: String) {
        private var i = 0

        fun parse(): Any? = value(0).also { space(); require(i == s.length) }

        private fun space() { while (i < s.length && s[i].isWhitespace()) i++ }

        private fun value(depth: Int): Any? {
            require(depth < 100)
            space()
            return when (s[i]) {
                '{' -> {
                    i++
                    val m = LinkedHashMap<String, Any?>()
                    space()
                    if (s[i] == '}') { i++; return m }
                    while (true) {
                        space(); val k = text(); space()
                        require(s[i++] == ':')
                        m[k] = value(depth + 1)
                        space()
                        if (s[i++] == '}') return m else require(s[i - 1] == ',')
                    }
                    @Suppress("UNREACHABLE_CODE") m
                }
                '[' -> {
                    i++
                    val l = ArrayList<Any?>()
                    space()
                    if (s[i] == ']') { i++; return l }
                    while (true) {
                        l += value(depth + 1)
                        space()
                        if (s[i++] == ']') return l else require(s[i - 1] == ',')
                    }
                    @Suppress("UNREACHABLE_CODE") l
                }
                '"' -> text()
                else -> {
                    val from = i
                    while (i < s.length && s[i] !in ",]} \n\r\t") i++
                    require(i > from)
                    s.substring(from, i).takeIf { it != "null" }
                }
            }
        }

        private fun text(): String {
            require(s[i++] == '"')
            val b = StringBuilder()
            while (s[i] != '"') {
                var c = s[i++]
                if (c == '\\') {
                    c = s[i++]
                    when (c) {
                        'n' -> c = '\n'; 't' -> c = '\t'; 'r' -> c = '\r'; 'b' -> c = '\b'; 'f' -> c = '\u000C'
                        'u' -> { c = s.substring(i, i + 4).toInt(16).toChar(); i += 4 }
                    }
                }
                b.append(c)
            }
            i++
            return b.toString()
        }
    }
}
