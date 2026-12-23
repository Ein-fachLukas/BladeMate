package com.example.stoppel.ble

import com.example.stoppel.data.tr
import java.util.UUID

object Protocol {
    private fun std(short: String) = UUID.fromString("0000$short-0000-1000-8000-00805f9b34fb")
    private fun own(short: String) = UUID.fromString("8d56$short-3cb9-4387-a7e8-b79d826a7025")

    val CCCD: UUID = std("2902")
    val BATTERY_SERVICE: UUID = std("180f")
    val PLATFORM_SERVICE: UUID = own("0100")

    val BATTERY: UUID = std("2a19")
    val MODEL: UUID = std("2a24")
    val SERIAL: UUID = std("2a25")
    val FIRMWARE: UUID = std("2a26")
    val SOFTWARE: UUID = std("2a28")

    val MOTOR_CURRENT: UUID = own("0102")
    val DEVICE_AGE: UUID = own("0106")
    val TURNS: UUID = own("0107")
    val CHARGES: UUID = own("0109")
    val STATE: UUID = own("010a")
    val TRAVEL_LOCK: UUID = own("010c")
    val BLADE_RESET: UUID = own("010e")
    val SHAVING_TIME: UUID = own("010f")
    val NOTICES: UUID = own("0110")
    val MOTOR_MINUTES: UUID = own("0112")
    val HEAD_REMAINING: UUID = own("0117")
    val HEAD_MINUTES: UUID = own("0118")

    val PRESSURE: UUID = own("030c")
    val MOTION: UUID = own("0305")
    val PRESSURE_LIMITS: UUID = own("0332")

    val HISTORY_TIME: UUID = own("0202")
    val HISTORY_CURRENT: UUID = own("0206")
    val HISTORY_SECONDS: UUID = own("0207")
    val HISTORY_COUNT: UUID = own("0209")

    val SPEED: UUID = own("0703")
    val SPEED_LIMITS: UUID = own("0705")

    val readOnConnect = listOf(
        BATTERY, STATE, MODEL, FIRMWARE, SOFTWARE, SERIAL, TRAVEL_LOCK, NOTICES, SHAVING_TIME,
        HEAD_REMAINING, HEAD_MINUTES, CHARGES, TURNS, MOTOR_MINUTES, DEVICE_AGE, SPEED_LIMITS, SPEED, PRESSURE_LIMITS,
    )
    val afterShave = listOf(DEVICE_AGE, BATTERY, HEAD_REMAINING, HEAD_MINUTES, TURNS, MOTOR_MINUTES)
    val subscribe = listOf(
        STATE, BATTERY, SPEED, PRESSURE, MOTION, SHAVING_TIME, MOTOR_CURRENT, TRAVEL_LOCK, NOTICES, HEAD_REMAINING, CHARGES,
    )

    private val OTHER = listOf("sonicare", "hue", "tv", "airfryer", "avent", "headphone", "lumea", "soundbar", "wiz")
    private val CODE = Regex("(?<![A-Z0-9])(QP|XP|S)\\d{4}")

    fun matches(name: String?, services: List<UUID>): Boolean {
        if (PLATFORM_SERVICE in services) return true
        val n = name?.lowercase() ?: return false
        if ("oneblade" in n) return true
        if (n.startsWith("philips")) return n.split(Regex("[^a-z]+")).none { it in OTHER }
        return Regex("^(QP|XP)\\d{4}").containsMatchIn(name.uppercase())
    }

    fun sameModel(a: String?, b: String?): Boolean? {
        val x = CODE.find(a.orEmpty().uppercase())?.value ?: return null
        val y = CODE.find(b.orEmpty().uppercase())?.value ?: return null
        return x == y
    }

    fun uint(raw: ByteArray, from: Int = 0, count: Int = raw.size - from): Long {
        var v = 0L
        for (i in (count - 1).coerceAtMost(7) downTo 0) v = v shl 8 or (raw[from + i].toLong() and 0xff)
        return v
    }

    fun text(raw: ByteArray): String = raw.decodeToString().trim { it <= ' ' || it == '\uFFFD' }

    fun apply(live: Live, id: UUID, raw: ByteArray): Live {
        if (raw.isEmpty()) return live
        val n by lazy(LazyThreadSafetyMode.NONE) { uint(raw).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
        return when (id) {
            BATTERY -> live.copy(battery = (raw[0].toInt() and 0xff).coerceAtMost(100))
            STATE -> live.copy(
                power = when (raw[0].toInt()) { 2 -> Power.SHAVING; 3 -> Power.CHARGING; else -> Power.OFF },
            )
            MODEL -> live.copy(model = text(raw))
            SERIAL -> live.copy(serial = text(raw))
            FIRMWARE -> live.copy(firmware = text(raw))
            SOFTWARE -> live.copy(software = text(raw))
            PRESSURE -> if (raw.size >= 2) live.copy(pressure = uint(raw, 0, 2).toShort().toInt()) else live
            PRESSURE_LIMITS -> if (raw.size == 10) live.copy(pressureIdle = uint(raw, 2, 2).toInt(), pressureLow = uint(raw, 4, 2).toInt(), pressureHigh = uint(raw, 6, 2).toInt()) else live
            MOTION -> live.copy(motion = raw[0].toInt() and 0xff)
            TRAVEL_LOCK -> live.copy(travelLock = raw[0].toInt() == 1)
            NOTICES -> live.copy(notices = Notice.entries.filterTo(mutableSetOf()) { n shr it.bit and 1 == 1 })
            SHAVING_TIME -> live.copy(shavingSeconds = n)
            HEAD_REMAINING -> live.copy(headRemaining = (raw[0].toInt() and 0xff).coerceAtMost(100))
            HEAD_MINUTES -> live.copy(headMinutes = n)
            CHARGES -> live.copy(charges = n)
            TURNS -> live.copy(turns = n)
            MOTOR_MINUTES -> live.copy(motorMinutes = n)
            MOTOR_CURRENT -> live.copy(motorCurrent = n)
            DEVICE_AGE -> live.copy(ageSeconds = uint(raw))
            SPEED -> live.copy(speed = n)
            SPEED_LIMITS -> if (raw.size >= 6) live.copy(speedLimit = uint(raw, 4, 2).toInt()) else live
            else -> live
        }
    }

    fun historyStart(stamp: Long, ageSeconds: Long?, now: Long): Long? {
        val nowSec = now / 1000
        if (stamp in (nowSec - 3L * 365 * 86_400)..(nowSec + 3_600)) return minOf(stamp, nowSec) * 1000
        if (ageSeconds != null && stamp in 1..ageSeconds && ageSeconds - stamp < 3L * 365 * 86_400) {
            return (nowSec - (ageSeconds - stamp)) * 1000
        }
        return null
    }
}

enum class Power { OFF, SHAVING, CHARGING }

enum class Notice(val bit: Int, private val titleDe: String, private val textDe: String) {
    BLOCKED(0, "Klinge blockiert", "Ausschalten, Klinge abnehmen und Haare ausspülen."),
    CLEAN(1, "Reinigen", "Dein OneBlade möchte ausgespült werden."),
    BLADE(2, "Klinge wechseln", "Das Gerät meldet eine verbrauchte Klinge."),
    HOT(3, "Akku zu warm", "Kurz abkühlen lassen, bevor du weitermachst."),
    UNPLUG(4, "Kabel abziehen", "Zum Rasieren vom Ladekabel trennen.");

    val title get() = tr(titleDe)
    val text get() = tr(textDe)
}

data class Live(
    val battery: Int? = null,
    val power: Power = Power.OFF,
    val speed: Int? = null,
    val speedLimit: Int? = null,
    val shavingSeconds: Int? = null,
    val motorCurrent: Int? = null,
    val travelLock: Boolean? = null,
    val notices: Set<Notice> = emptySet(),
    val headRemaining: Int? = null,
    val headMinutes: Int? = null,
    val charges: Int? = null,
    val turns: Int? = null,
    val motorMinutes: Int? = null,
    val ageSeconds: Long? = null,
    val model: String? = null,
    val serial: String? = null,
    val firmware: String? = null,
    val software: String? = null,
    val pressure: Int? = null,
    val motion: Int? = null,
    val pressureIdle: Int = 500,
    val pressureLow: Int = 1_500,
    val pressureHigh: Int = 4_000,
) {
    val pace: Float? get() = if (speed != null && speedLimit != null && speedLimit > 0) speed / speedLimit.toFloat() else null

    val feedback: Feedback? get() = when {
        pressure != null && pressure >= pressureIdle -> Feedback(
            pressure / (pressureLow + pressureHigh).toFloat(),
            when { pressure < pressureLow -> tr("Etwas mehr Druck"); pressure > pressureHigh -> tr("Zu viel Druck"); else -> tr("Guter Druck") },
            pressure in pressureLow..pressureHigh,
        )
        (pace ?: 0f) > 0f -> pace!!.let { Feedback(it / 1.5f, if (it < 1f) tr("Gutes Tempo") else tr("Zu schnell"), it < 1f) }
        else -> null
    }
}

data class Feedback(val position: Float, val text: String, val good: Boolean)
