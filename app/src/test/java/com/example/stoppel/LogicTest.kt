package com.example.stoppel

import com.example.stoppel.ble.Live
import com.example.stoppel.ble.Notice
import com.example.stoppel.ble.Power
import com.example.stoppel.ble.Protocol
import com.example.stoppel.data.AppState
import com.example.stoppel.data.Area
import com.example.stoppel.data.Blade
import com.example.stoppel.data.BladeAi
import com.example.stoppel.data.Catalog
import com.example.stoppel.data.Category
import com.example.stoppel.data.Cut
import com.example.stoppel.data.Cutout
import com.example.stoppel.data.DeviceMemory
import com.example.stoppel.data.Firmware
import com.example.stoppel.data.Import
import com.example.stoppel.data.Guide
import com.example.stoppel.data.Habits
import com.example.stoppel.data.Lang
import com.example.stoppel.data.Language
import com.example.stoppel.data.Merge
import com.example.stoppel.data.tr
import com.example.stoppel.data.Pick
import com.example.stoppel.data.Technique
import com.example.stoppel.widget.*
import com.example.stoppel.data.Profile
import com.example.stoppel.data.Rhythm
import com.example.stoppel.data.dayOf
import com.example.stoppel.data.Settings
import com.example.stoppel.data.Shave
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private val day = 86_400_000L
    private val WEAR = 100_000
    private val now = 1_797_000_000_000L
    private val face = Blade(1, setOf(Area.FACE), now - 200 * day)
    private val body = Blade(2, setOf(Area.BODY), now - 200 * day)

    private fun history(count: Int, blade: Long = 1, minutes: Int = 5, everyDays: Int = 3, current: (Int) -> Int? = { null }, cut: (Int) -> Cut? = { null }) =
        List(count) { i -> Shave(id = blade * 1000 + i, start = now - (count - 1 - i) * everyDays * day, seconds = minutes * 60, bladeId = blade, cut = cut(i), avgCurrentMa = current(i)) }

    private fun state(shaves: List<Shave>, vararg blades: Blade = arrayOf(face)) = AppState(shaves = shaves, blades = blades.toList())
    private fun health(s: AppState, b: Blade = face) = BladeAi.report(s, b, now, WEAR).health

    @Test fun `neue Klinge ist voll`() {
        val r = BladeAi.report(state(emptyList()), face, now, WEAR)
        assertEquals(100, r.health); assertTrue("${r.daysLeft}", r.daysLeft in 60..110)
    }

    @Test fun `Nutzung senkt den Zustand`() {
        assertTrue(health(state(history(5))) > health(state(history(25)))); assertTrue(health(state(history(25))) < 45)
    }

    @Test fun `Bewertungen verschieben die Lebensdauer`() {
        val none = BladeAi.report(state(history(22)), face, now, WEAR)
        val pulls = BladeAi.report(state(history(22) { if (it >= 17) Cut.PULLS else Cut.SMOOTH }), face, now, WEAR)
        val glides = BladeAi.report(state(history(22) { Cut.SMOOTH }), face, now, WEAR)
        assertTrue("${pulls.health} < ${none.health} < ${glides.health}", pulls.health < none.health && none.health < glides.health)
        assertTrue(pulls.confidence > none.confidence)
        assertTrue(pulls.signals.first().contains("5"))
    }

    @Test fun `ein Ausreißer kippt nichts`() = assertTrue(health(state(history(4) { if (it == 1) Cut.PULLS else Cut.SMOOTH })) > 50)

    @Test fun `Bereiche zählen getrennt`() {
        val s = state(history(25) + history(3, blade = 2), face, body)
        assertTrue(health(s, face) < 45); assertTrue(health(s, body) > 80)
        assertEquals(3, BladeAi.report(s, body, now, WEAR).shaves)
    }

    @Test fun `Gelerntes hilft dem anderen Bereich zur Hälfte`() {
        val hard = history(16) { if (it >= 9) Cut.PULLS else Cut.SMOOTH }
        val alone = BladeAi.report(state(emptyList(), body), body, now, WEAR).daysLeft
        val helped = BladeAi.report(state(hard, face.copy(retired = now), body), body, now, WEAR).daysLeft
        assertTrue("$helped < $alone", helped < alone && helped > alone / 2)
    }

    @Test fun `steigende Motorlast ist ein Signal`() {
        val steady = BladeAi.report(state(history(16, current = { 300 })), face, now, WEAR)
        val rising = BladeAi.report(state(history(16, current = { 300 + it * 12 })), face, now, WEAR)
        assertTrue("${rising.health} < ${steady.health}", rising.health < steady.health)
        assertTrue(rising.signals.any { it.contains("Motor") })
    }

    @Test fun `Zähler des Geräts zieht die Schätzung mit`() {
        val base = state(history(12))
        assertTrue(health(base.copy(device = DeviceMemory(headRemaining = 10))) < health(base))
        assertTrue(health(base.copy(device = DeviceMemory(headRemaining = 90))) > health(base))
    }

    @Test fun `Scherköpfe halten länger als Klingen`() {
        val shaver = state(history(25)).copy(settings = Settings(product = "s9000"))
        assertTrue(health(shaver) > 85)
    }

    @Test fun `Extremwerte bleiben in Grenzen`() {
        val r = BladeAi.report(state(history(400, minutes = 40, everyDays = 1) { Cut.PULLS }), face, now, WEAR)
        assertEquals(0, r.health); assertEquals(0, r.daysLeft); assertTrue(r.confidence in 5..97)
        assertTrue(BladeAi.wear(history(1).first(), Profile(thickness = 2), 3.0) > BladeAi.wear(history(1).first(), Profile(thickness = 0), 3.0))
    }

    @Test fun `gesetzter Prozentwert gilt ab jetzt`() {
        val set = face.copy(base = 40, baseAt = now)
        assertEquals(40, health(state(history(20).filter { it.start < now }, set), set))
        val later = history(3).map { it.copy(id = it.id + 9, start = it.start + 10 * day) }
        val r = BladeAi.report(state(later, set), set, now + 11 * day)
        assertTrue("${r.health}", r.health in 25..36)
        assertEquals(100, health(state(emptyList(), face.copy(base = 100, baseAt = now)), face.copy(base = 100, baseAt = now)))
        assertEquals(0, health(state(emptyList(), face.copy(base = 0, baseAt = now)), face.copy(base = 0, baseAt = now)))
    }

    @Test fun `eine Klinge für Körper und Intim`() {
        val both = Blade(3, setOf(Area.INTIMATE, Area.BODY), now - 200 * day)
        assertEquals("Körper + Intim", both.label)
        val s = state(history(20, blade = 3) + history(2), face, both)
        assertTrue(health(s, both) < health(s, face))
        assertEquals(listOf(face, both), s.activeBlades)
    }

    @Test fun `später übertragene Rasur zählt für die vorher gewählte Klinge`() {
        val s = AppState(blades = listOf(face, body), picks = listOf(Pick(now - 5 * day, 2), Pick(now - 2 * day, 1)))
        assertEquals(1L, s.bladeAt(now - 6 * day))
        assertEquals(2L, s.bladeAt(now - 3 * day))
        assertEquals(1L, s.bladeAt(now))
        assertNull(s.bladeAt(now - 400 * day))
        val retired = s.copy(blades = listOf(face, body.copy(retired = now - 4 * day)))
        assertEquals(1L, retired.bladeAt(now - 3 * day))
    }

    @Test fun `jede Modellnummer findet ihre Reihe`() {
        Catalog.models.forEach { assertTrue(it, Catalog.find(it) != null) }
        assertEquals("ob360c", Catalog.find("Philips QP4530")?.id); assertEquals("ob360c", Catalog.find("qp4530/30")?.id)
        assertEquals("s7000", Catalog.find("Philips T S7832")?.id); assertEquals("hc5", Catalog.find("QC5115")?.id)
        assertEquals("obpro360c", Catalog.find("QP7632")?.id); assertNull(Catalog.find("JBL Live"))
        assertEquals("QP4530", Catalog.search("qp45").first().first); assertEquals("ob", Catalog.search("QP2520").first().second.id)
        assertEquals(Catalog.all.size, Catalog.search("").size)
    }

    @Test fun `Modellsuche versteht Schreibweisen und Tippfehler`() {
        fun first(q: String) = Catalog.search(q).firstOrNull()
        listOf("QP4530", "qp4530/30", "QP 4530", "4530", "QP453O", "0P4530", "qp-4530").forEach { assertEquals(it, "QP4530", first(it)?.first) }
        assertEquals("QP2724", first("QP2724/20")?.first); assertEquals("ob360", first("QP2724")?.second?.id)
        assertTrue(Catalog.search("2724").any { it.second.id == "ob360" })
        assertEquals("obint", first("intim")?.second?.id); assertEquals("obint", first("Intimite")?.second?.id)
        assertEquals("obpro360c", first("pro 360")?.second?.id); assertEquals("ob360c", first("onblade")?.second?.id)
        assertTrue(Catalog.search("bart").all { it.second.category == Category.TRIMMER || it.second.category == Category.MULTI })
        assertTrue(Catalog.search("körper").all { it.second.category == Category.BODY })
        assertTrue(Catalog.search("QP4539").isNotEmpty()); assertTrue(Catalog.search("Toaster").isEmpty())
    }

    @Test fun `gleiches Modell trotz anderer Schreibweise`() {
        assertEquals(true, Protocol.sameModel("Philips QP4530", "QP4530/30")); assertEquals(false, Protocol.sameModel("Philips S7887", "QP4530"))
        assertNull(Protocol.sameModel(null, "QP4530")); assertNull(Protocol.sameModel("Philips", "QP4530"))
        assertTrue(Protocol.matches("QP4530", emptyList())); assertTrue(Protocol.matches("Philips S7887", emptyList()))
        assertFalse(Protocol.matches("Philips Sonicare", emptyList())); assertFalse(Protocol.matches("Philips Hue Bulb", emptyList()))
    }

    @Test fun `Katalog ist vollständig`() {
        assertEquals(Catalog.all.size, Catalog.all.map { it.id }.toSet().size)
        Category.entries.forEach { assertTrue(it.name, Catalog.all.any { p -> p.category == it }) }
        assertEquals("ob360c", Catalog.byId("gibtsnicht").id)
    }

    @Test fun `nur passende Teilenummern melden ein Update`() {
        assertEquals("3.1.9", Firmware.update("300015308921-3.1.4"))
        assertEquals("3.1.9", Firmware.update("300015308921-3.0.12"))
        assertNull(Firmware.update("300015308921-3.1.9")); assertNull(Firmware.update("300015308921-3.1.10"))
        assertNull(Firmware.update("999-1.0")); assertNull(Firmware.update(null)); assertNull(Firmware.update("437"))
    }

    private fun read(text: String) = Import.read(text.toByteArray(), now).entries
    private val t0 = Instant.parse("2026-11-03T07:15:00Z").toEpochMilli()

    @Test fun `flaches JSON`() {
        val e = read("""{"device":"QP4530","sessions":[{"startTime":"2026-11-03T07:15:00Z","duration":252,"averageCurrent":310},{"startTime":"2026-11-05T07:15:00Z","duration":300}]}""")
        assertEquals(2, e.size); assertEquals(t0, e[0].start); assertEquals(252, e[0].seconds); assertEquals(310, e[0].currentMa)
    }

    @Test fun `verschachtelte Messwerte`() {
        val e = read("""[{"type":"ShaveSession","timestamp":"2026-11-03T07:15:00.000+0000","details":[{"type":"Style","value":"x"}],"measurements":[{"type":"Duration","value":"4.2","unit":"min"},{"type":"BatteryLevel","value":80}]}]""")
        assertEquals(1, e.size); assertEquals(252, e[0].seconds); assertEquals(t0, e[0].start)
    }

    @Test fun `Epoch und Millisekunden`() {
        assertEquals(252, read("""[{"start_timestamp":${t0 / 1000},"shavingTime":252}]""").single().seconds)
        assertEquals(252, read("""[{"startTime":$t0,"durationInMs":252000}]""").single().seconds)
        assertEquals(252, read("""[{"startTime":$t0,"endTime":${t0 + 252_000}}]""").single().seconds)
        assertEquals(252, read("""[{"date":"2026-11-03T07:15:00Z","duration":"PT4M12S"}]""").single().seconds)
    }

    @Test fun `CSV mit getrennten Spalten`() {
        val e = read("Datum;Uhrzeit;Dauer (min)\n03.11.2026;08:15;4,2\n05.11.2026;08:20;\"5\"")
        assertEquals(listOf(252, 300), e.map { it.seconds })
    }

    @Test fun `ZIP und Dubletten`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            repeat(2) { z.putNextEntry(ZipEntry("daten/$it.json")); z.write("""{"startTime":"2026-11-03T07:15:00Z","duration":252}""".toByteArray()); z.closeEntry() }
            z.putNextEntry(ZipEntry("bild.png")); z.write(ByteArray(50)); z.closeEntry()
        }
        assertEquals(1, Import.read(out.toByteArray(), now).entries.size)
    }

    @Test fun `fremde Dateien ergeben keine Rasuren`() {
        assertTrue(read("").isEmpty()); assertTrue(read("{kaputt").isEmpty()); assertTrue(read("Hallo Welt").isEmpty())
        val r = Import.read("""{"blade":{"installDate":"2026-10-01T00:00:00Z","remainingMinutes":120}}""".toByteArray(), now)
        assertTrue(r.entries.isEmpty()); assertTrue(r.outline.isNotEmpty()); assertFalse(r.outline.any { it.contains("120") })
        assertTrue(read("""[{"startTime":"2036-11-03T07:15:00Z","duration":252}]""").isEmpty())
    }

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun `Werte werden richtig gelesen`() {
        var l = Live()
        l = Protocol.apply(l, Protocol.BATTERY, bytes(82))
        l = Protocol.apply(l, Protocol.STATE, bytes(2))
        l = Protocol.apply(l, Protocol.SPEED, bytes(0x2C, 0x01))
        l = Protocol.apply(l, Protocol.SPEED_LIMITS, bytes(1, 0, 2, 0, 0x58, 0x02, 0))
        l = Protocol.apply(l, Protocol.NOTICES, bytes(0x13, 0, 0, 0))
        l = Protocol.apply(l, Protocol.MODEL, "QP4530\u0000".toByteArray())
        assertEquals(82, l.battery); assertEquals(Power.SHAVING, l.power)
        assertEquals(300, l.speed); assertEquals(600, l.speedLimit); assertEquals(.5f, l.pace!!, .001f)
        assertEquals(setOf(Notice.BLOCKED, Notice.CLEAN, Notice.UNPLUG), l.notices)
        assertEquals("QP4530", l.model)
        assertEquals(l, Protocol.apply(l, Protocol.BATTERY, ByteArray(0)))
        assertTrue(l.feedback!!.good)
        l = Protocol.apply(l, Protocol.PRESSURE_LIMITS, bytes(0xBD, 0x18, 0xF4, 0x01, 0xDC, 0x05, 0xA0, 0x0F, 0x3C, 0x00))
        l = Protocol.apply(l, Protocol.PRESSURE, bytes(0x88, 0x13))
        assertEquals("Zu viel Druck", l.feedback!!.text)
        assertEquals(-1, Protocol.apply(l, Protocol.PRESSURE, bytes(0xFF, 0xFF)).pressure)
    }

    @Test fun `hohe Bytes werden nicht negativ`() {
        assertEquals(0xFFFFFFFFL, Protocol.uint(bytes(0xFF, 0xFF, 0xFF, 0xFF)))
        assertEquals(0xF0, Protocol.apply(Live(), Protocol.CHARGES, bytes(0xF0, 0)).charges)
    }

    @Test fun `Zeitstempel aus dem Verlauf`() {
        assertEquals(now - day, Protocol.historyStart((now - day) / 1000, null, now))
        assertEquals(now - 3_600_000, Protocol.historyStart(996_400, 1_000_000, now))
        assertNull(Protocol.historyStart(0, null, now))
        assertNull(Protocol.historyStart(500, null, now))
    }

    @Test fun `erkennt passende Geräte`() {
        assertTrue(Protocol.matches("Philips QP4530", emptyList()))
        assertTrue(Protocol.matches(null, listOf(Protocol.PLATFORM_SERVICE)))
        assertFalse(Protocol.matches("JBL Live", emptyList()))
        assertFalse(Protocol.matches(null, emptyList()))
    }

    @Test fun `erkennt feste Wochentage und Abstände`() {
        val today = dayOf(now)
        fun on(vararg back: Int) = back.map { Shave(it.toLong(), now - it * day, 300) }
        assertEquals(today.plusDays(1), Rhythm.next(on(2, 5, 8, 11, 14), today))
        assertEquals(today.plusDays(2), Rhythm.next(on(1, 5, 8, 12, 15, 19), today))
        assertNull(Rhythm.next(on(1, 2, 3), today))
        assertEquals(today, Rhythm.next(on(40, 42, 44, 46, 48), today))
    }

    @Test fun `früher Wechsel verkürzt die Schätzung`() {
        val old = Blade(1, setOf(Area.FACE), now - 60 * day, retired = now - 20 * day)
        val fresh = Blade(2, setOf(Area.FACE), now - 20 * day)
        val shaves = List(10) { Shave(it + 1L, now - (55 - it * 3) * day, 300, bladeId = 1) } + Shave(99, now - day, 300, bladeId = 2)
        val swapped = BladeAi.report(state(shaves, old, fresh), fresh, now, WEAR)
        val apart = BladeAi.report(state(shaves, old.copy(retired = now - 21 * day), fresh), fresh, now, WEAR)
        assertTrue(swapped.daysLeft < apart.daysLeft)
    }

    @Test fun `Vorhersage folgt der letzten Zeit`() {
        val often = List(12) { Shave(it + 1L, now - (60 - it) * day, 300, bladeId = 1) }
        val rare = often + listOf(20, 10, 1).mapIndexed { i, d -> Shave(50L + i, now - d * day, 300, bladeId = 1) }
        val report = BladeAi.report(state(rare), face, now, WEAR)
        assertTrue(report.range.first <= report.daysLeft && report.daysLeft <= report.range.last)
        val busy = List(12) { Shave(it + 1L, now - (12 - it) * day, 300, bladeId = 1) } + List(3) { Shave(60L + it, now - (60 - it) * day, 300, bladeId = 1) }
        assertTrue(BladeAi.report(state(busy.sortedBy { it.start }), face, now, WEAR).daysLeft < report.daysLeft)
    }

    @Test fun `übliche Dauer als Vorschlag`() {
        assertEquals(5, AppState().usualMinutes)
        assertEquals(4, AppState(shaves = listOf(230, 250, 900).mapIndexed { i, s -> Shave(i + 1L, now + i, s) }).usualMinutes)
    }

    @Test fun `Pausen am Gerät ergeben eine Rasur`() {
        val t = now - day
        var all = Merge.device(emptyList(), t, 120, 300, 1)
        all = Merge.device(all, t + 200_000, 60, 360, 1)
        assertEquals(1, all.size); assertEquals(180, all[0].seconds); assertEquals(320, all[0].avgCurrentMa)
        assertEquals(all, Merge.device(all, t, 120, 300, 1))
        assertEquals(2, Merge.device(all, t + 3_600_000, 60, 300, 1).size)
    }

    @Test fun `App und Gerät zählen dieselbe Rasur einmal`() {
        val t = now - day
        val timed = Shave(t + 3_000, t + 3_000, 250, bladeId = 2, paceScore = 90, motionScore = 80)
        val first = Merge.device(listOf(timed), t, 240, 300, 1)
        assertEquals(1, first.size); assertEquals(240, first[0].seconds); assertEquals(90, first[0].paceScore)
        val (second, id) = Merge.timed(Merge.device(emptyList(), t, 240, 300, 1), timed)
        assertEquals(1, second.size); assertEquals(t, id.id); assertEquals(80, second[0].motionScore); assertEquals(240, second[0].seconds)
        val hand = Shave(5, t + 7_200_000, 300, byHand = true, cut = Cut.SMOOTH)
        if (dayOf(hand.start) == dayOf(t)) { val m = Merge.device(listOf(hand), t, 240, 300, 1); assertEquals(1, m.size); assertEquals(Cut.SMOOTH, m[0].cut); assertFalse(m[0].byHand) }
    }

    @Test fun `ruhige Züge werden besser bewertet als ruckartige`() {
        val calm = List(60) { 100 + it % 5 }
        val wild = List(60) { if (it % 2 == 0) 20 else 180 }
        assertTrue(Technique.steady(calm)!! > 90); assertTrue(Technique.steady(wild)!! < 20); assertNull(Technique.steady(listOf(1, 2, 3)))
        assertEquals(9, Technique.shavesLeft(82, 300)); assertEquals(0, Technique.shavesLeft(5, 300))
        assertEquals("Erledigt", Technique.verdict(Shave(1, now, 200), Category.ONEBLADE, 200).title)
        assertFalse(Technique.verdict(Shave(1, now, 200, paceScore = 30, motionScore = 40), Category.ONEBLADE, 200).good)
    }

    @Test fun `Gewohnheiten und Monatsblatt`() {
        val r = Habits.read(List(10) { Shave(it + 1L, now - (it * 2 + 1) * day, 300) }, now)!!
        assertEquals(2.0, r.everyDays!!, .01); assertEquals(300, r.averageSeconds); assertNull(Habits.read(emptyList(), now))
        val m = Habits.month(java.time.LocalDate.of(2026, 12, 1))
        assertEquals(35, m.size); assertNull(m[0]); assertEquals(1, m[1]!!.dayOfMonth); assertEquals(31, m.filterNotNull().size)
        assertTrue(Area.entries.all { Guide.steps(setOf(it)).isNotEmpty() })
    }

    @Test fun `Oberfläche wird erkannt`() {
        assertEquals(Os.ONE_UI, Os.of("samsung", "samsung")); assertEquals(Os.PIXEL, Os.of("Google", "google")); assertEquals(Os.NOTHING, Os.of("Nothing", "CMF"))
        assertEquals(Os.HYPER, Os.of("Xiaomi", "POCO")); assertEquals(Os.COLOR, Os.of("OnePlus", "OnePlus")); assertEquals(Os.PIXEL, Os.of("Fairphone", "Fairphone"))
    }

    @Test fun `Widget-Einstellungen überstehen das Speichern`() {
        val o = Options(Os.NOTHING, Form.CLOVER, Paint.PHONE, Show.SHAVE, true, 40)
        assertEquals(o, Options.decode(o.encode())); assertEquals(Options(), Options.decode(Options().encode())); assertEquals(Options(), Options.decode("kaputt"))
    }

    @Test fun `jede Größe lässt sich zeichnen und Tippflächen liegen im Widget`() {
        val pen = object : Pen {
            override fun fill(p: Poly, color: Int) = check(p); override fun fade(p: Poly, top: Int, bottom: Int) = check(p)
            override fun glow(inside: Poly, cx: Float, cy: Float, r: Float, color: Int) = check(inside); override fun stroke(p: Poly, color: Int, width: Float) = check(p)
            override fun text(s: String, x: Float, base: Float, size: Float, weight: Int, color: Int, align: Int) { assertTrue(x.isFinite() && base.isFinite() && size > 0) }
            override fun measure(s: String, size: Float, weight: Int) = s.length * size * .55f
            override val ratio = .24f
            override fun device(inside: Poly, x: Float, y: Float, h: Float, tint: Int) = check(inside)
            private fun check(p: Poly) = assertTrue(p.pts.size >= 4 && p.pts.all { it.isFinite() })
        }
        val hue = Hue(-1, -1, -1, .4f)
        val some = listOf(BladeInfo(1, "Gesicht", 64, "Noch 5 Wochen", false), BladeInfo(2, "Körper + Intim", 0, "Wechseln", true), BladeInfo(3, "Körper", 100, "Noch 1 Tag", false))
        for (blades in listOf(emptyList(), some.take(1), some)) for (battery in listOf(null, 0, 100)) {
            val info = Info("Gerät", battery != null, battery, "Klinge", blades, null, null, null, List(7) { 0f })
            for (kind in Kind.entries) for (os in Os.entries) for (form in listOf(null) + Form.entries) for ((w, h) in listOf(50f to 50f, 110f to 60f, 160f to 160f, 110f to 240f, 340f to 70f, 340f to 160f, 340f to 260f, 340f to 480f, 700f to 400f)) {
                WidgetArt(pen, info, Options(form = form), kind, true, hue, null, os, null).draw(w, h).forEach { assertTrue("$kind $os $form $w $h", it.x >= -1 && it.y >= -1 && it.x + it.w <= w + 1 && it.y + it.h <= h + 1) }
            }
        }
    }

    @Test fun `selten benutzte Klinge hält höchstens vier Monate`() {
        val young = Blade(1, setOf(Area.FACE), now - 20 * day)
        val lazy = state(listOf(Shave(1, now - 15 * day, 60, bladeId = 1), Shave(2, now - 2 * day, 60, bladeId = 1)), young)
        val r = BladeAi.report(lazy, young, now)
        assertTrue("${r.daysLeft}", r.daysLeft in 90..100); assertTrue(r.range.last <= 100); assertTrue(r.health in 80..84)
        val old = young.copy(installed = now - 130 * day, baseAt = now - 130 * day)
        assertEquals(0, BladeAi.report(state(emptyList(), old), old, now).daysLeft); assertEquals(0, BladeAi.report(state(emptyList(), old), old, now).health)
        val half = young.copy(base = 50, baseAt = now)
        assertTrue(BladeAi.report(state(emptyList(), half), half, now).daysLeft in 1..60)
    }

    @Test fun `englische Texte sind vollständig und nutzen dieselben Platzhalter`() {
        val slots = Regex("\\{(\\d)(?::l)?\\}")
        val table = Lang.table(Language.EN)!!
        table.forEach { (de, en) ->
            assertTrue(de, en.isNotBlank())
            assertEquals(de, slots.findAll(de).map { it.groupValues[1] }.toSet(), slots.findAll(en).map { it.groupValues[1] }.toSet())
        }
        try {
            Lang.current = Language.EN
            assertEquals("Blade", Category.ONEBLADE.part); assertEquals("Replace blade", tr("{0} wechseln", Category.ONEBLADE.part))
            assertEquals("Body + Intimate", Blade(1, setOf(Area.BODY, Area.INTIMATE), now).label); assertEquals("Face", Area.FACE.label); assertEquals("Cookie", Form.COOKIE.label)
            assertEquals("ob360c", Catalog.search("4530").first().second.id); assertTrue(Catalog.search("bart").isNotEmpty())
            assertEquals("Good shave", Technique.verdict(Shave(1, now, 200, paceScore = 70), Category.ONEBLADE, 200).title)
        } finally { Lang.current = Language.DE }
        assertEquals(Language.DE, Lang.resolve(Language.SYSTEM, "de")); assertEquals(Language.EN, Lang.resolve(Language.SYSTEM, "fr")); assertEquals(Language.EN, Lang.resolve(Language.EN, "de"))
        assertEquals("Klinge wechseln", tr("{0} wechseln", Category.ONEBLADE.part))
    }

    @Test fun `jedes Gerät behält seine eigenen Daten`() {
        val a = AppState(profile = Profile(name = "Max"), settings = Settings(setup = 4, product = "ob360c", bladeId = 1, remindClean = true), device = DeviceMemory(address = "AA", battery = 80), shaves = history(5), blades = listOf(face))
        val fresh = a.withNew(7)
        assertEquals(7L, fresh.gear); assertFalse(fresh.ready); assertTrue(fresh.shaves.isEmpty() && fresh.blades.isEmpty()); assertNull(fresh.device.address)
        assertEquals("Max", fresh.profile.name); assertTrue(fresh.settings.remindClean); assertEquals(2, fresh.gears.size)
        val b = fresh.copy(settings = fresh.settings.copy(setup = 4, product = "obint", remindClean = false), shaves = listOf(Shave(1, now, 100)))
        val back = b.activate(0)
        assertEquals(a.shaves, back.shaves); assertEquals("AA", back.device.address); assertEquals("ob360c", back.product.id); assertEquals(1L, back.settings.bladeId)
        assertFalse(back.settings.remindClean); assertTrue(back.ready); assertEquals("Max", back.profile.name)
        assertEquals(1, back.activate(7).shaves.size); assertEquals("obint", back.activate(7).product.id); assertEquals(listOf(0L, 7L), back.gears.map { it.gear })
        assertEquals(back, back.activate(99))
        val gone = fresh.withoutActive()
        assertEquals(0L, gone.gear); assertTrue(gone.garage.isEmpty()); assertTrue(gone.ready); assertEquals(a, a.withoutActive())
        assertEquals("ob", Catalog.find("QP2520")?.id); assertTrue(Catalog.byId("ob").photo != null)
    }

    @Test fun `Gerät wird vor weißem Grund freigestellt`() {
        val w = 60; val h = 100
        val px = IntArray(w * h) { i -> val x = i % w; val y = i / w; if (x in 20..39 && y in 10..89) 0xFF202020.toInt() else 0xFFFAFAF8.toInt() }
        px[50 * w + 30] = 0xFFFFFFFF.toInt()
        val r = Cutout.run(px, w, h)
        assertTrue(r.cut)
        assertTrue(r.box.width in 18..20 && r.box.height in 78..80)
        assertEquals(0, px[0] ushr 24)
        assertEquals(255, px[50 * w + 30] ushr 24)
    }

    @Test fun `unruhiger Grund bleibt unverändert`() {
        val px = IntArray(3600) { (0xFF shl 24) or ((it * 7919) and 0xFFFFFF) }
        val copy = px.copyOf()
        assertFalse(Cutout.run(px, 60, 60).cut)
        assertTrue(px.contentEquals(copy))
    }
}
