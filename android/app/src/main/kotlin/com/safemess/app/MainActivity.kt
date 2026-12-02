package com.safemess.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.safemess.app.ui.SafeMessApp
import com.safemess.app.ui.theme.SafeMessTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContent {
            SafeMessTheme(darkTheme = false, dynamicColor = false) {
                SafeMessApp()
            }
        }
    }
}
