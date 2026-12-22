package io.groovin.vivid.sample.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.groovin.vivid.sample.SampleApp

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Vivid Sample",
        state = rememberWindowState(width = 420.dp, height = 820.dp),
    ) {
        SampleApp()
    }
}
