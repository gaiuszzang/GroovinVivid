package io.groovin.vivid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.groovin.vivid.internal.log.VividLog
import org.jetbrains.skia.Bitmap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** An effect inside its own source: the source is ignored (default backdrop) and a warning is logged once. */
class SourceCycleTest {
    private val originalSink = VividLog.sink

    @AfterTest
    fun restore() {
        VividLog.sink = originalSink
    }

    @Test
    fun effectInsideItsOwnSourceFallsBackAndWarnsOnce() {
        val warnings = mutableListOf<String>()
        VividLog.sink = { warnings += it }

        val scene = ImageComposeScene(width = 200, height = 100, density = Density(1f)) {
            val source = rememberBackgroundSource()
            Box(Modifier.fillMaxSize().backgroundSource(source)) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Red))
                    Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Blue))
                }
                Box(Modifier.offset(50.dp, 25.dp).size(100.dp, 50.dp).backgroundBlur(10.dp, source = source))
            }
        }
        scene.render()
        val image = scene.render()
        scene.close()

        val c = Bitmap.makeFromImage(image).getColor(100, 50)
        val r = (c shr 16) and 0xFF
        val b = c and 0xFF
        assertTrue(r in 40..215 && b in 40..215, "default backdrop still blurs, was r=$r b=$b")
        assertEquals(1, warnings.size, "warned once: $warnings")
        assertTrue(warnings.single().contains("inside its own BackgroundSource"))
    }
}
