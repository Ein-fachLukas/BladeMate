package com.example.stoppel.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.stoppel.MainActivity
import com.example.stoppel.R
import com.example.stoppel.app
import com.example.stoppel.data.dayOf
import com.example.stoppel.data.tr
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class ShaveTile : TileService() {
    override fun onStartListening() {
        val state = app.store.state.value
        val tile = qsTile ?: return
        val days = state.lastShave?.let { ChronoUnit.DAYS.between(dayOf(it.start), LocalDate.now()).toInt() }
        val battery = state.device.battery
        val status = when {
            state.product.bluetooth && battery != null -> tr("{0} % Akku", battery)
            days == 0 -> tr("Heute")
            days != null && days > 0 -> tr("Vor {0}", if (days == 1) tr("1 Tag") else "$days " + tr("Tagen"))
            else -> tr("Tippen zum Eintragen")
        }
        tile.label = if (state.product.bluetooth) tr("Rasur starten") else tr("Rasur eintragen")
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notification)
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = status
        tile.contentDescription = "${tile.label}, $status"
        tile.state = if (days == 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() = if (isLocked) unlockAndRun(::open) else open()

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val action = if (app.store.state.value.product.bluetooth) MainActivity.ACTION_SHAVE else MainActivity.ACTION_LOG
        val intent = Intent(this, MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 900, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
    }

    companion object {
        private fun name(context: Context) = ComponentName(context, ShaveTile::class.java)

        fun refresh(context: Context) { runCatching { requestListeningState(context, name(context)) } }

        fun add(context: Context, onResult: (Boolean) -> Unit) {
            if (Build.VERSION.SDK_INT < 33) return onResult(false)
            context.getSystemService(StatusBarManager::class.java).requestAddTileService(name(context), tr("Rasur starten"), Icon.createWithResource(context, R.drawable.ic_notification), context.mainExecutor) { code ->
                onResult(code == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || code == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
            }
        }
    }
}
