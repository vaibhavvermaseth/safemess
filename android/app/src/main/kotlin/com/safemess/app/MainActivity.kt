package com.safemess.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.safemess.app.ui.SafeMessApp
import com.safemess.app.ui.theme.SafeMessTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SafeMessTheme(darkTheme = false, dynamicColor = false) {
                SafeMessApp()
            }
        }
    }
}
