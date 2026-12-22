package io.groovin.vivid.sample.android

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.groovin.vivid.sample.SampleApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        applySystemBars(darkContent = false)
        super.onCreate(savedInstanceState)
        // The gallery scrolls under transparent system bars so the bottom edge effects stay visible.
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        setContent {
            SampleApp(onDarkStyleChanged = { dark -> applySystemBars(darkContent = dark) })
        }
    }

    private fun applySystemBars(darkContent: Boolean) {
        val style = if (darkContent) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}
