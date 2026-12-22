package io.groovin.vivid.spike

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Rect
import kotlin.test.Test

/**
 * P0 spike: hostless Skia backdrop vs. explicit source capture (Haze / Cloudy style) when the
 * surface's parent has alpha < 1.
 *
 * Scene: 200 x 100 px, left half red, right half blue. Surface at x = 50..150, y = 25..75 draws a
 * green marker at its top-left so we can tell whether the surface itself rendered.
 */
class AlphaParentComparisonSpikeTest {

    private enum class Mode { HostlessBackdrop, ExplicitSource }

    private fun render(mode: Mode, parentAlpha: Float): Bitmap {
        val scene = ImageComposeScene(width = 200, height = 100, density = Density(1f)) {
            val source = rememberGraphicsLayer()
            Box(Modifier.fillMaxSize()) {
                Background(if (mode == Mode.ExplicitSource) Modifier.recordInto(source) else Modifier)
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = parentAlpha }) {
                    val surface = Modifier.offset(50.dp, 25.dp).size(100.dp, 50.dp)
                    when (mode) {
                        Mode.HostlessBackdrop -> Box(surface.hostlessBackdrop().marker())
                        Mode.ExplicitSource -> Box(surface.explicitSource(source, Offset(50f, 25f)).marker())
                    }
                }
            }
        }
        val image = scene.render()
        scene.close()
        return Bitmap.makeFromImage(image)
    }

    @Composable
    private fun Background(modifier: Modifier) {
        Row(modifier.fillMaxSize()) {
            Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Red))
            Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Blue))
        }
    }

    /** Hostless: Skia saveLayer backdrop filter reads whatever is already on the device. */
    private fun Modifier.hostlessBackdrop(): Modifier = drawWithContent {
        drawIntoCanvas {
            val canvas = it.skiaCanvas
            canvas.save()
            canvas.clipRect(Rect.makeWH(size.width, size.height))
            canvas.saveLayer(
                Canvas.SaveLayerRec(
                    bounds = Rect.makeWH(size.width, size.height),
                    backdrop = ImageFilter.makeBlur(10f, 10f, FilterTileMode.CLAMP),
                ),
            )
            canvas.restore()
            canvas.restore()
        }
        drawContent()
    }

    /** Explicit source: background recorded into a layer, replayed + blurred by the surface. */
    private fun Modifier.recordInto(layer: GraphicsLayer): Modifier = drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }

    private fun Modifier.explicitSource(source: GraphicsLayer, surfaceOrigin: Offset): Modifier =
        this.graphicsLayer {
            renderEffect = BlurEffect(10f, 10f, TileMode.Clamp)
            clip = true
        }.drawWithContent {
            translate(-surfaceOrigin.x, -surfaceOrigin.y) { drawLayer(source) }
            drawContent()
        }

    private fun Modifier.marker(): Modifier = drawWithContent {
        drawContent()
        drawRect(Color.Green, topLeft = Offset.Zero, size = Size(4f, 4f))
    }

    private fun Bitmap.rgb(x: Int, y: Int): String {
        val c = getColor(x, y)
        return "(r=${(c shr 16) and 0xFF}, g=${(c shr 8) and 0xFF}, b=${c and 0xFF})"
    }

    @Test
    fun compare() {
        for (mode in Mode.entries) {
            for (alpha in listOf(1f, 0.999f, 0.5f)) {
                val bitmap = render(mode, alpha)
                println(
                    "alpha-compare [$mode alpha=$alpha] seam(100,50)=${bitmap.rgb(100, 50)} " +
                        "marker(51,26)=${bitmap.rgb(51, 26)} outside(10,10)=${bitmap.rgb(10, 10)}",
                )
            }
        }
    }
}
