package com.example.stoppel

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.util.Log
import com.example.stoppel.ble.DeviceLink
import com.example.stoppel.data.Lang
import com.example.stoppel.data.Language
import com.example.stoppel.data.Store
import com.example.stoppel.widget.ShaveTile
import com.example.stoppel.remind.Reminders
import com.example.stoppel.widget.WidgetHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

sealed interface Inbox {
    data object StartShave : Inbox
    data object LogShave : Inbox
    data class File(val uri: Uri) : Inbox
}

class StoppelApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var store: Store private set
    val link by lazy { DeviceLink(this, store, scope) }
    val inbox = MutableStateFlow<Inbox?>(null)

    override fun onCreate() {
        super.onCreate()
        store = Store(this, scope)
        store.state.map { it.settings.language }.distinctUntilChanged().onEach(::speak).launchIn(scope)
        store.state.map { it.settings }.distinctUntilChanged().onEach { Reminders.schedule(this, it) }.launchIn(scope)
        store.state.onEach { runCatching { WidgetHost.refresh(this, changedOnly = true) }.onFailure { e -> Log.e("Widget", "Aktualisieren fehlgeschlagen", e) } }
            .launchIn(CoroutineScope(scope.coroutineContext + Dispatchers.Default))
    }

    private fun speak(choice: Language) {
        val next = Lang.resolve(choice, resources.configuration.locales[0].language)
        if (next == Lang.current) return
        Lang.current = next
        ShaveTile.refresh(this)
        CoroutineScope(Dispatchers.Default).launch { runCatching { WidgetHost.refresh(this@StoppelApp) } }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        speak(store.state.value.settings.language)
    }
}

val Context.app: StoppelApp get() = applicationContext as StoppelApp
