package com.example.stoppel.data

import org.json.JSONArray
import org.json.JSONObject

enum class Cut(private val de: String) { SMOOTH("Gut"), OKAY("Mittel"), PULLS("Schlecht"); val label get() = tr(de) }

enum class Skin(private val de: String) { CALM("Ruhig"), TINGLES("Leicht gereizt"), IRRITATED("Gereizt"); val label get() = tr(de) }

enum class Area(private val de: String) { FACE("Gesicht"), BODY("Körper"), INTIMATE("Intim"); val label get() = tr(de) }

data class Blade(
    val id: Long,
    val areas: Set<Area>,
    val installed: Long,
    val name: String = "",
    val retired: Long? = null,
    val base: Int = 100,
    val baseAt: Long = installed,
) {
    val label: String get() = name.ifBlank { Area.entries.filter { it in areas }.joinToString(" + ") { it.label } }
    val face: Boolean get() = Area.FACE in areas
}

data class Pick(val at: Long, val blade: Long)

data class Shave(
    val id: Long,
    val start: Long,
    val seconds: Int,
    val bladeId: Long? = null,
    val cut: Cut? = null,
    val skin: Skin? = null,
    val note: String = "",
    val fromDevice: Boolean = false,
    val avgCurrentMa: Int? = null,
    val paceScore: Int? = null,
    val motionScore: Int? = null,
    val byHand: Boolean = false,
)

data class Profile(
    val name: String = "",
    val thickness: Int = 1,
    val density: Int = 1,
    val shavesPerWeek: Int = 3,
)

enum class HomeCard(private val de: String) { QUICK("Schnellzugriff"), TODAY("Heutige Rasur"), BLADES("Klingen-KI"), FACTS("Rasur und Woche"), NEXT("Nächste Rasur"), CARE("Pflege"); val label get() = tr(de) }

data class Settings(
    val setup: Int = 0,
    val product: String = "ob360c",
    val bladeId: Long? = null,
    val deviceName: String = "",
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: Language = Language.SYSTEM,
    val importHistory: Boolean = true,
    val remindShave: Boolean = false,
    val shaveEveryDays: Int = 3,
    val remindBlade: Boolean = true,
    val remindBattery: Boolean = true,
    val remindClean: Boolean = false,
    val remindUpdate: Boolean = true,
    val remindHour: Int = 19,
    val ownPhoto: Boolean = false,
    val cards: List<HomeCard> = HomeCard.entries,
    val guide: Boolean = false,
    val toured: Boolean = false,
)

enum class ThemeMode(private val de: String) { SYSTEM("System"), LIGHT("Hell"), DARK("Dunkel"); val label get() = tr(de) }

data class DeviceMemory(
    val address: String? = null,
    val battery: Int? = null,
    val batteryAt: Long = 0,
    val model: String? = null,
    val firmware: String? = null,
    val software: String? = null,
    val serial: String? = null,
    val headRemaining: Int? = null,
    val headMinutes: Int? = null,
    val charges: Int? = null,
    val turns: Int? = null,
    val motorMinutes: Int? = null,
)

data class DiaryPhoto(val file: String, val at: Long)

data class AppState(
    val profile: Profile = Profile(),
    val settings: Settings = Settings(),
    val device: DeviceMemory = DeviceMemory(),
    val shaves: List<Shave> = emptyList(),
    val blades: List<Blade> = emptyList(),
    val picks: List<Pick> = emptyList(),
    val photos: List<DiaryPhoto> = emptyList(),
    val lastCleaned: Long = 0,
    val updateAsked: Long = 0,
    val gear: Long = 0,
    val garage: List<AppState> = emptyList(),
) {
    val gears: List<AppState> get() = (garage + this).sortedBy { it.gear }

    private fun parked() = copy(profile = Profile(), photos = emptyList(), garage = emptyList())

    fun activate(id: Long, keep: Boolean = true): AppState {
        val next = garage.firstOrNull { it.gear == id } ?: return this
        val own = next.settings
        return next.copy(
            profile = profile, photos = photos, garage = garage.filter { it.gear != id } + if (keep) listOf(parked()) else emptyList(),
            settings = settings.copy(setup = SETUP, product = own.product, bladeId = own.bladeId, deviceName = own.deviceName, ownPhoto = own.ownPhoto),
        )
    }

    fun withNew(id: Long): AppState = AppState(
        profile = profile, photos = photos, gear = id, garage = garage + parked(),
        settings = settings.copy(setup = 0, product = Settings().product, bladeId = null, deviceName = "", ownPhoto = false),
    )

    fun withoutActive(): AppState = garage.maxByOrNull { it.lastShave?.start ?: 0 }?.let { activate(it.gear, keep = false) } ?: this

    val lastShave: Shave? get() = shaves.maxByOrNull { it.start }
    val title: String
        get() = settings.deviceName.ifBlank { product.short }
    val product: Product get() = Catalog.byId(settings.product)
    val usualSeconds: Int get() = shaves.takeLast(7).map { it.seconds }.sorted().let { if (it.isEmpty()) 300 else it[it.size / 2] }
    val usualMinutes: Int get() = shaves.takeLast(7).map { it.seconds }.sorted().let { if (it.isEmpty()) 5 else ((it[it.size / 2] + 30) / 60).coerceIn(1, 30) }
    val activeBlades: List<Blade> get() = blades.filter { it.retired == null }.sortedWith(compareBy({ b -> b.areas.minOf { it.ordinal } }, { it.id }))
    val currentBlade: Blade? get() = activeBlades.firstOrNull { it.id == settings.bladeId } ?: activeBlades.firstOrNull()
    val ready: Boolean get() = settings.setup >= SETUP

    fun bladeAt(at: Long): Long? {
        val then = blades.filter { it.installed <= at && (it.retired == null || it.retired > at) }
        val picked = if (picks.isEmpty()) settings.bladeId else picks.lastOrNull { it.at <= at }?.blade
        return (then.firstOrNull { it.id == picked } ?: then.minByOrNull { b -> b.areas.minOf { it.ordinal } })?.id
    }
}

const val SETUP = 4

object Codec {
    fun encode(s: AppState): String = JSONObject().apply {
        put("version", 1)
        put("gear", s.gear)
        put("garage", JSONArray(s.garage.map { JSONObject(encode(it)) }))
        put("profile", JSONObject().apply {
            put("name", s.profile.name)
            put("thickness", s.profile.thickness)
            put("density", s.profile.density)
            put("perWeek", s.profile.shavesPerWeek)
        })
        put("settings", JSONObject().apply {
            val x = s.settings
            put("setup", x.setup)
            put("product", x.product)
            put("blade", x.bladeId)
            put("deviceName", x.deviceName)
            put("theme", x.theme.name)
            put("language", x.language.name)
            put("importHistory", x.importHistory)
            put("remindShave", x.remindShave)
            put("shaveEveryDays", x.shaveEveryDays)
            put("remindBlade", x.remindBlade)
            put("remindBattery", x.remindBattery)
            put("remindClean", x.remindClean)
            put("remindUpdate", x.remindUpdate)
            put("remindHour", x.remindHour)
            put("ownPhoto", x.ownPhoto)
            put("cards", JSONArray(x.cards.map { it.name }))
            put("guide", x.guide)
            put("toured", x.toured)
        })
        put("device", JSONObject().apply {
            val d = s.device
            put("address", d.address)
            put("battery", d.battery)
            put("batteryAt", d.batteryAt)
            put("model", d.model)
            put("firmware", d.firmware)
            put("software", d.software)
            put("serial", d.serial)
            put("headRemaining", d.headRemaining)
            put("headMinutes", d.headMinutes)
            put("charges", d.charges)
            put("turns", d.turns)
            put("motorMinutes", d.motorMinutes)
        })
        put("shaves", JSONArray().apply {
            s.shaves.forEach { h ->
                put(JSONObject().apply {
                    put("id", h.id)
                    put("start", h.start)
                    put("seconds", h.seconds)
                    put("blade", h.bladeId)
                    put("cut", h.cut?.name)
                    put("skin", h.skin?.name)
                    put("note", h.note)
                    put("fromDevice", h.fromDevice)
                    put("current", h.avgCurrentMa)
                    put("pace", h.paceScore)
                    put("motion", h.motionScore)
                    put("byHand", h.byHand)
                })
            }
        })
        put("blades", JSONArray().apply {
            s.blades.forEach { b ->
                put(JSONObject().put("id", b.id).put("areas", JSONArray(b.areas.map { it.name })).put("installed", b.installed).put("name", b.name).put("retired", b.retired).put("base", b.base).put("baseAt", b.baseAt))
            }
        })
        put("photos", JSONArray().apply {
            s.photos.forEach { put(JSONObject().put("file", it.file).put("at", it.at)) }
        })
        put("picks", JSONArray().apply { s.picks.forEach { put(JSONObject().put("at", it.at).put("blade", it.blade)) } })
        put("lastCleaned", s.lastCleaned)
        put("updateAsked", s.updateAsked)
    }.toString()

    fun decode(text: String): AppState {
        val o = JSONObject(text)
        val p = o.optJSONObject("profile") ?: JSONObject()
        val x = o.optJSONObject("settings") ?: JSONObject()
        val d = o.optJSONObject("device") ?: JSONObject()
        val std = Settings()
        return AppState(
            profile = Profile(
                name = p.optString("name"),
                thickness = p.optInt("thickness", 1).coerceIn(0, 2),
                density = p.optInt("density", 1).coerceIn(0, 2),
                shavesPerWeek = p.optInt("perWeek", 3).coerceIn(1, 7),
            ),
            settings = Settings(
                setup = x.optInt("setup"),
                product = x.text("product") ?: std.product,
                bladeId = if (x.isNull("blade")) null else x.optLong("blade"),
                deviceName = x.optString("deviceName"),
                theme = x.enum<ThemeMode>("theme") ?: std.theme,
                language = x.enum<Language>("language") ?: std.language,
                importHistory = x.optBoolean("importHistory", std.importHistory),
                remindShave = x.optBoolean("remindShave", std.remindShave),
                shaveEveryDays = x.optInt("shaveEveryDays", std.shaveEveryDays).coerceIn(1, 30),
                remindBlade = x.optBoolean("remindBlade", std.remindBlade),
                remindBattery = x.optBoolean("remindBattery", std.remindBattery),
                remindClean = x.optBoolean("remindClean", std.remindClean),
                remindUpdate = x.optBoolean("remindUpdate", std.remindUpdate),
                remindHour = x.optInt("remindHour", std.remindHour).coerceIn(0, 23),
                ownPhoto = x.optBoolean("ownPhoto"),
                cards = x.optJSONArray("cards")?.let { a -> List(a.length()) { i -> HomeCard.entries.firstOrNull { it.name == a.optString(i) } }.filterNotNull().distinct() } ?: std.cards,
                guide = x.optBoolean("guide"),
                toured = x.optBoolean("toured"),
            ),
            device = DeviceMemory(
                address = d.text("address"),
                battery = d.int("battery"),
                batteryAt = d.optLong("batteryAt"),
                model = d.text("model"),
                firmware = d.text("firmware"),
                software = d.text("software"),
                serial = d.text("serial"),
                headRemaining = d.int("headRemaining"),
                headMinutes = d.int("headMinutes"),
                charges = d.int("charges"),
                turns = d.int("turns"),
                motorMinutes = d.int("motorMinutes"),
            ),
            shaves = o.objects("shaves").map { h ->
                Shave(
                    id = h.getLong("id"),
                    start = h.getLong("start"),
                    seconds = h.getInt("seconds").coerceAtLeast(0),
                    bladeId = if (h.isNull("blade")) null else h.optLong("blade"),
                    cut = h.enum<Cut>("cut"),
                    skin = h.enum<Skin>("skin"),
                    note = h.optString("note"),
                    fromDevice = h.optBoolean("fromDevice"),
                    avgCurrentMa = h.int("current"),
                    paceScore = h.int("pace"),
                    motionScore = h.int("motion"),
                    byHand = h.optBoolean("byHand"),
                )
            }.sortedBy { it.start },
            blades = o.objects("blades").mapNotNull { b ->
                val names = b.optJSONArray("areas")?.let { a -> List(a.length()) { a.getString(it) } } ?: listOfNotNull(b.text("area"))
                val areas = Area.entries.filter { it.name in names }.toSet().ifEmpty { return@mapNotNull null }
                Blade(b.getLong("id"), areas, b.getLong("installed"), b.optString("name"), if (b.isNull("retired")) null else b.optLong("retired"), b.optInt("base", 100).coerceIn(0, 100), b.optLong("baseAt", b.getLong("installed")))
            }.ifEmpty { fromChanges(o.optJSONArray("bladeChanges")) },
            photos = o.objects("photos").map { DiaryPhoto(it.getString("file"), it.getLong("at")) },
            picks = o.objects("picks").map { Pick(it.getLong("at"), it.getLong("blade")) }.sortedBy { it.at },
            lastCleaned = o.optLong("lastCleaned"),
            updateAsked = o.optLong("updateAsked"),
            gear = o.optLong("gear"),
            garage = o.objects("garage").map { decode(it.toString()) }.distinctBy { it.gear }.filter { it.gear != o.optLong("gear") },
        ).let(::assign)
    }

    private fun fromChanges(a: JSONArray?): List<Blade> {
        val times = a?.let { x -> List(x.length()) { x.getLong(it) } }.orEmpty().sorted()
        return times.mapIndexed { i, t -> Blade(t, setOf(Area.FACE), t, retired = times.getOrNull(i + 1)) }
    }

    private fun assign(s: AppState): AppState {
        val face = s.blades.filter { it.face }.sortedBy { it.installed }
        if (face.isEmpty()) return s
        return s.copy(shaves = s.shaves.map { h -> if (h.bladeId != null) h else h.copy(bladeId = (face.lastOrNull { it.installed <= h.start } ?: face.first()).id) })
    }

    private fun JSONObject.int(key: String) = if (isNull(key)) null else optInt(key)
    private fun JSONObject.text(key: String) = if (isNull(key)) null else optString(key).ifBlank { null }
    private fun JSONObject.objects(key: String) =
        optJSONArray(key)?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()

    private inline fun <reified T : Enum<T>> JSONObject.enum(key: String): T? =
        text(key)?.let { name -> enumValues<T>().firstOrNull { it.name == name } }
}
