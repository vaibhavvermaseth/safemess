package com.safemess.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.safemess.app.ui.SafeMessApp
import com.safemess.app.ui.SafeMessViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val trace = throwable.stackTraceToString().take(3500)
                getSharedPreferences("safemess_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("pending_crash_log", trace)
                    .commit()
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOAuthIntent(intent)
        setContent {
            SafeMessApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (data.scheme == "safemess" && data.host == "oauth" && data.path?.startsWith("/google") == true) {
            ViewModelProvider(this)[SafeMessViewModel::class.java].onGoogleOAuthDeepLink(data)
        }
    }
}
