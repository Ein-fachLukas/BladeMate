package com.example.stoppel

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import com.example.stoppel.ui.AppRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receive(intent)
        setContent { AppRoot() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        when (intent.action) {
            ACTION_SHAVE -> app.inbox.value = Inbox.StartShave
            ACTION_LOG -> app.inbox.value = Inbox.LogShave
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { app.inbox.value = Inbox.File(it) }
        }
    }

    override fun onStart() {
        super.onStart()
        app.link.enter()
    }

    override fun onStop() {
        super.onStop()
        app.store.saveNow()
        if (!isChangingConfigurations) app.link.leave()
    }

    companion object {
        const val ACTION_SHAVE = "com.example.stoppel.RASUR"
        const val ACTION_LOG = "com.example.stoppel.EINTRAGEN"
    }
}
