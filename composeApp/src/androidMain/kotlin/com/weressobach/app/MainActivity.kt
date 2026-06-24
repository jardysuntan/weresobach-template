package com.weressobach.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import com.weressobach.app.data.AndroidContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-edge so Compose's WindowInsets handle status/nav/IME insets,
        // matching the iOS host where SwiftUI extends the ComposeView behind
        // the safe areas. Without this, the system manages the window and the
        // keyboard avoidance can fight Compose's `Modifier.imePadding()` the
        // same way SwiftUI did on iOS.
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        AndroidContext.appContext = applicationContext
        AndroidContext.activity = this
        setContent { App() }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (AndroidContext.activity === this) {
            AndroidContext.activity = null
        }
    }
}
