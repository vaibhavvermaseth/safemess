package com.safemess.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.safemess.app.ui.SafeMessApp
import com.safemess.app.ui.theme.SafeMessTheme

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
        setContent {
            SafeMessTheme(darkTheme = false, dynamicColor = false) {
                SafeMessApp()
            }
        }
    }
}
