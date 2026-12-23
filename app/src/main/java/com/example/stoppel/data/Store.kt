package com.example.stoppel.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.update

@OptIn(FlowPreview::class)
class Store(context: Context, scope: CoroutineScope) {
    private val file = AtomicFile(File(context.filesDir, "stoppel.json"))
    val photoDir = File(context.filesDir, "photos").apply { mkdirs() }
    private val home = context.filesDir
    private fun photoOf(gear: Long) = File(home, if (gear == 0L) "device.png" else "device_$gear.png")
    val devicePhoto: File get() = photoOf(state.value.gear)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    init {
        _state.drop(1).sample(400).onEach { saveNow() }.launchIn(CoroutineScope(scope.coroutineContext + Dispatchers.IO))
    }

    fun edit(change: (AppState) -> AppState) = _state.update(change)
    fun settings(change: (Settings) -> Settings) = edit { it.copy(settings = change(it.settings)) }
    fun profile(change: (Profile) -> Profile) = edit { it.copy(profile = change(it.profile)) }
    fun device(change: (DeviceMemory) -> DeviceMemory) = edit { it.copy(device = change(it.device)) }

    fun put(shave: Shave) = edit { s ->
        s.copy(shaves = (s.shaves.filterNot { it.id == shave.id } + shave).sortedBy { it.start })
    }

    fun remove(id: Long) = edit { s -> s.copy(shaves = s.shaves.filterNot { it.id == id }) }

    fun setBlade(id: Long, percent: Int) = edit { s ->
        s.copy(blades = s.blades.map { if (it.id == id) it.copy(base = percent.coerceIn(0, 100), baseAt = System.currentTimeMillis()) else it })
    }

    fun addBlade(areas: Set<Area>) = newBlade(areas, null)

    fun replaceBlade(old: Blade) = newBlade(old.areas, old)

    private fun newBlade(areas: Set<Area>, old: Blade?) = edit { s ->
        val now = System.currentTimeMillis()
        val fresh = Blade(maxOf(now, (s.blades.maxOfOrNull { it.id } ?: 0) + 1), areas, now, old?.name.orEmpty())
        val follow = s.settings.bladeId == null || s.settings.bladeId == old?.id
        s.copy(
            blades = s.blades.map { if (it.id == old?.id) it.copy(retired = now) else it } + fresh,
            settings = if (follow) s.settings.copy(bladeId = fresh.id) else s.settings,
            picks = if (follow) (s.picks + Pick(now, fresh.id)).takeLast(300) else s.picks,
        )
    }

    fun removeBlade(blade: Blade) = edit { s ->
        s.copy(blades = s.blades.map { if (it.id == blade.id) it.copy(retired = System.currentTimeMillis()) else it })
    }

    fun setAreas(blade: Blade, areas: Set<Area>) = edit { s ->
        if (areas.isEmpty()) s else s.copy(blades = s.blades.map { if (it.id == blade.id) it.copy(areas = areas) else it })
    }

    fun use(blade: Blade) = edit { s ->
        s.copy(settings = s.settings.copy(bladeId = blade.id), picks = (s.picks + Pick(System.currentTimeMillis(), blade.id)).takeLast(300))
    }

    fun mergeFromDevice(start: Long, seconds: Int, currentMa: Int?) = edit { s -> s.copy(shaves = Merge.device(s.shaves, start, seconds, currentMa, s.bladeAt(start))) }

    fun finish(shave: Shave): Long {
        val id = Merge.timed(state.value.shaves, shave).second.id
        edit { s -> s.copy(shaves = Merge.timed(s.shaves, shave).first) }
        return id
    }

    @Synchronized
    fun saveNow() {
        val out = runCatching { file.startWrite() }.getOrElse { Log.e(TAG, "Speichern nicht möglich", it); return }
        try {
            out.write(Codec.encode(_state.value).toByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            Log.e(TAG, "Speichern fehlgeschlagen", e)
            file.failWrite(out)
        }
    }

    private fun load(): AppState {
        if (!file.baseFile.exists()) return AppState()
        val text = runCatching { file.readFully().decodeToString() }.getOrNull() ?: return AppState()
        return runCatching { Codec.decode(text) }.getOrElse {
            Log.e(TAG, "Datei unlesbar, lege Kopie an", it)
            runCatching { File(file.baseFile.path + ".defekt").writeText(text) }
            AppState()
        }
    }

    fun import(text: String): Boolean = runCatching { Codec.decode(text) }.onSuccess { incoming ->
        edit { old ->
            incoming.copy(
                photos = old.photos,
                settings = incoming.settings.copy(setup = SETUP, ownPhoto = old.settings.ownPhoto),
            )
        }
    }.isSuccess

    fun merge(list: List<Import.Entry>): Int {
        val before = state.value.shaves.size
        list.forEach { mergeFromDevice(it.start, it.seconds, it.currentMa) }
        return state.value.shaves.size - before
    }

    fun csv(): String = buildString {
        appendLine(tr("Datum;Uhrzeit;Dauer (min);Bereich;Schnitt;Haut;Tempo (%);Bewegung (%);Quelle;Notiz"))
        val zone = ZoneId.systemDefault()
        state.value.shaves.forEach { s ->
            val t = Instant.ofEpochMilli(s.start).atZone(zone)
            val cells = listOf(
                t.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                t.format(DateTimeFormatter.ofPattern("HH:mm")),
                "%.1f".format(Lang.locale, s.seconds / 60f),
                state.value.blades.firstOrNull { it.id == s.bladeId }?.label.orEmpty(),
                s.cut?.label.orEmpty(),
                s.skin?.label.orEmpty(),
                s.paceScore?.toString().orEmpty(),
                s.motionScore?.toString().orEmpty(),
                if (s.fromDevice) tr("Gerät") else if (s.byHand) tr("Eingetragen") else "App",
                s.note,
            )
            appendLine(cells.joinToString(";") { "\"" + it.replace("\"", "\"\"") + "\"" })
        }
    }

    fun wipe() {
        photoDir.listFiles()?.forEach { it.delete() }
        state.value.gears.forEach { photoOf(it.gear).delete() }
        edit { AppState() }
    }

    fun activate(gear: Long) = edit { it.activate(gear) }
    fun addGear() = edit { it.withNew(maxOf(System.currentTimeMillis(), it.gears.maxOf { g -> g.gear } + 1)) }
    fun removeGear() {
        val old = state.value
        if (old.garage.isEmpty()) return
        edit { it.withoutActive() }
        photoOf(old.gear).delete()
    }

    private companion object {
        const val TAG = "Store"
    }
}
