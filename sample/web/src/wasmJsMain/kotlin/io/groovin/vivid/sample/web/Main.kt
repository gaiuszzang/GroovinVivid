package io.groovin.vivid.sample.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import io.groovin.vivid.sample.SampleApp

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport { SampleApp() }
}
