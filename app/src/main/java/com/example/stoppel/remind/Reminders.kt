package com.example.stoppel.remind

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.stoppel.MainActivity
import com.example.stoppel.R
import com.example.stoppel.app
import com.example.stoppel.data.tr
import com.example.stoppel.data.AppState
import com.example.stoppel.data.BladeAi
import com.example.stoppel.data.Category
import com.example.stoppel.data.Firmware
import com.example.stoppel.data.Rhythm
import com.example.stoppel.data.Settings
import com.example.stoppel.data.Shave
import com.example.stoppel.data.dayOf
import java.time.LocalDateTime
import java.time.ZoneId

object PhilipsApp {
    private const val ONEBLADE = "com.philips.d2cmobile"
    private const val GROOMTRIBE = "com.philips.vitaskin.male"

    fun intent(context: Context, category: Category): Intent {
        val shaver = category == Category.SHAVER
        val order = if (shaver) listOf(GROOMTRIBE, ONEBLADE) else listOf(ONEBLADE, GROOMTRIBE)
        val installed = order.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
        val page = if (shaver) "https://play.google.com/store/search?q=Philips%20GroomTribe&c=apps" else "https://play.google.com/store/apps/details?id=$ONEBLADE"
        return (installed ?: Intent(Intent.ACTION_VIEW, Uri.parse(page))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

object Reminders {
    private const val CHANNEL = "pflege"
    private const val DAY = 86_400_000L

    data class Notice(val id: Int, val title: String, val text: String, val philips: Boolean = false, val log: Boolean = false, val action: Pair<String, String>? = null)

    fun due(state: AppState, now: Long): List<Notice> = buildList {
        val s = state.settings
        val last = state.lastShave
        if (s.remindShave && last != null) {
            val days = ((now - last.start) / DAY).toInt()
            val today = dayOf(now)
            val due = Rhythm.next(state.shaves, today)?.let { it <= today && days >= 1 } ?: (days >= s.shaveEveryDays)
            if (due) add(
                if (state.product.bluetooth) Notice(1, tr("Zeit für eine Rasur"), if (days == 1) tr("Deine letzte war gestern.") else tr("Deine letzte ist {0} Tage her.", days))
                else Notice(1, tr("Heute schon rasiert?"), tr("Tippen zum Eintragen, oder einfach bestätigen."), log = true, action = tr("Ja, wie immer") to ReminderReceiver.SHAVED)
            )
        }
        if (s.remindBlade) state.activeBlades.forEach { blade ->
            val r = BladeAi.report(state, blade, now)
            if (r.shaves > 0 && r.health < 12) add(Notice(10 + state.activeBlades.indexOf(blade), tr("{0} wechseln", state.product.category.part), tr("{0}: nach {1} Minuten verbraucht.", blade.label, r.usedMinutes)))
        }
        if (s.remindBlade) state.garage.forEachIndexed { i, other ->
            other.activeBlades.forEachIndexed { k, blade ->
                val r = BladeAi.report(other.copy(profile = state.profile), blade, now)
                if (r.shaves > 0 && r.health < 12) add(Notice(100 + i * 10 + k, tr("{0} wechseln", other.product.category.part), tr("{0}, {1}: verbraucht.", other.title, blade.label)))
            }
        }
        val battery = state.device.battery
        if (s.remindBattery && state.product.bluetooth && battery != null && battery <= 20 && now - state.device.batteryAt < 2 * DAY) add(Notice(3, tr("Gerät laden"), tr("Zuletzt waren es noch {0} %.", battery)))
        if (s.remindClean && last != null && now - state.lastCleaned > 7 * DAY && last.start > state.lastCleaned) add(Notice(4, tr("Ausspülen"), tr("Warmes Wasser, abschütteln, an der Luft trocknen lassen."), action = tr("Erledigt") to ReminderReceiver.CLEANED))
        if (s.remindUpdate) update(state, now)?.let(::add)
    }

    fun update(state: AppState, now: Long): Notice? {
        if (!state.product.bluetooth || state.device.model == null) return null
        val new = Firmware.update(state.device.software)
        val wait = if (new != null) 7 * DAY else 30 * DAY
        if (state.updateAsked == 0L && new == null || now - state.updateAsked < wait) return null
        return if (new != null) Notice(5, tr("Update für dein Gerät"), tr("Version {0} ist da. Tippen öffnet die Philips-App.", new), philips = true)
        else Notice(5, tr("Gibt es ein Geräte-Update?"), tr("Tippen und in der Philips-App nachsehen."), philips = true)
    }

    fun schedule(context: Context, s: Settings) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(context, 0, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (!(s.remindShave || s.remindBlade || s.remindBattery || s.remindClean || s.remindUpdate)) return alarm.cancel(intent)
        var next = LocalDateTime.now().withHour(s.remindHour).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(LocalDateTime.now())) next = next.plusDays(1)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent)
    }

    fun show(context: Context, notices: List<Notice>, category: Category) {
        if (notices.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, tr("Erinnerungen"), NotificationManager.IMPORTANCE_DEFAULT))
        notices.forEach { n ->
            val target = if (n.philips) PhilipsApp.intent(context, category) else Intent(context, MainActivity::class.java).setAction(if (n.log) MainActivity.ACTION_LOG else Intent.ACTION_MAIN)
            NotificationManagerCompat.from(context).notify(
                n.id,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(n.title)
                    .setContentText(n.text)
                    .setContentIntent(PendingIntent.getActivity(context, n.id, target, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    .setAutoCancel(true)
                    .apply { n.action?.let { (label, code) -> addAction(0, label, PendingIntent.getBroadcast(context, n.id, Intent(context, ReminderReceiver::class.java).setAction(code), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)) } }
                    .build(),
            )
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = context.app.store
        val state = store.state.value
        val now = System.currentTimeMillis()
        if (intent.action == SHAVED || intent.action == CLEANED) {
            if (intent.action == CLEANED) store.edit { it.copy(lastCleaned = now) }
            else {
                val seconds = state.usualSeconds
                store.put(Shave(id = now, start = now - seconds * 1000L, seconds = seconds, bladeId = state.currentBlade?.id, byHand = true))
            }
            store.saveNow()
            return NotificationManagerCompat.from(context).cancel(if (intent.action == CLEANED) 4 else 1)
        }
        val due = Reminders.due(state, now)
        Reminders.show(context, due, state.product.category)
        if (due.any { it.philips } || state.updateAsked == 0L && state.device.model != null) {
            store.edit { it.copy(updateAsked = now) }
            store.saveNow()
        }
        Reminders.schedule(context, state.settings)
    }

    companion object {
        const val SHAVED = "com.example.stoppel.RASIERT"
        const val CLEANED = "com.example.stoppel.GEREINIGT"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Reminders.schedule(context, context.app.store.state.value.settings)
    }
}
