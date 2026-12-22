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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * P0 spike: can a surface on skiko filter "whatever was already drawn behind it" without the caller
 * declaring a backdrop source, using Skia's saveLayer backdrop filter?
 *
 * Scene: 200 x 100 px. Left half red, right half blue. Surface at x = 50..150, y = 25..75.
 */
class SkiaBackdropSpikeTest {

    private fun Modifier.skiaBackdrop(filter: () -> ImageFilter): Modifier = drawWithContent {
        drawIntoCanvas { composeCanvas ->
            val canvas = composeCanvas.skiaCanvas
            canvas.save()
            canvas.clipRRect(RRect.makeXYWH(0f, 0f, size.width, size.height, 0f), true)
            canvas.saveLayer(
                Canvas.SaveLayerRec(bounds = Rect.makeWH(size.width, size.height), backdrop = filter()),
            )
            canvas.restore()
            canvas.restore()
        }
        drawContent()
    }

    private fun render(surfaceWrapper: @Composable (@Composable () -> Unit) -> Unit = { it() }, filter: () -> ImageFilter): Bitmap {
        val scene = ImageComposeScene(width = 200, height = 100, density = Density(1f)) {
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Red))
                    Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Blue))
                }
                surfaceWrapper {
                    Box(Modifier.offset(50.dp, 25.dp).size(100.dp, 50.dp).skiaBackdrop(filter))
                }
            }
        }
        val image = scene.render()
        scene.close()
        return Bitmap.makeFromImage(image)
    }

    private fun blur() = ImageFilter.makeBlur(10f, 10f, FilterTileMode.CLAMP)

    private fun Bitmap.rgb(x: Int, y: Int): Triple<Int, Int, Int> {
        val c = getColor(x, y)
        return Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    }

    private fun assertMixedAtSeam(bitmap: Bitmap) {
        val (r, _, b) = bitmap.rgb(100, 50)
        assertTrue(r in 40..215 && b in 40..215, "seam inside surface should be blurred purple, was r=$r b=$b")
    }

    private fun assertUntouchedOutside(bitmap: Bitmap) {
        assertEquals(Triple(255, 0, 0), bitmap.rgb(100 - 1, 10), "outside surface must stay red")
        assertEquals(Triple(0, 0, 255), bitmap.rgb(100, 10), "outside surface must stay blue")
    }

    @Test
    fun blursWhatWasDrawnBehindWithoutDeclaringSource() {
        val bitmap = render(filter = ::blur)
        assertMixedAtSeam(bitmap)
        assertUntouchedOutside(bitmap)
    }

    private fun seamIn(label: String, wrapper: @Composable (@Composable () -> Unit) -> Unit) {
        val (r, _, b) = render(surfaceWrapper = wrapper, filter = ::blur).rgb(100, 50)
        println("layer case [$label]: seam r=$r b=$b")
    }

    @Test
    fun layerCases() {
        seamIn("graphicsLayer{} empty") { c -> Box(Modifier.graphicsLayer { }) { c() } }
        seamIn("translationX") { c -> Box(Modifier.graphicsLayer { translationX = 0.5f }) { c() } }
        seamIn("alpha 0.999") { c -> Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.999f }) { c() } }
        seamIn("clip") { c -> Box(Modifier.fillMaxSize().graphicsLayer { clip = true }) { c() } }
        seamIn("surface own graphicsLayer") { c -> Box(Modifier.graphicsLayer { translationY = 1f }) { c() } }
        seamIn("LazyColumn item") { c ->
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) { item { c() } }
        }
    }

    @Test
    fun offscreenAncestorHidesBackdrop() {
        // Known limitation: an ancestor that composites through saveLayer starts from transparent,
        // so the backdrop only sees what that ancestor drew itself.
        val bitmap = render(
            surfaceWrapper = { content ->
                Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { content() }
            },
            filter = ::blur,
        )
        val (r, _, b) = bitmap.rgb(100, 50)
        println("offscreen ancestor: seam r=$r b=$b")
    }

    @Test
    fun runtimeShaderBackdropUsesSurfaceLocalCoordinates() {
        // Red where coord.x < 25, blue otherwise. Local coordinates -> surface x 50..75 red.
        val sksl = """
            uniform shader content;
            half4 main(float2 coord) {
                half4 c = content.eval(coord);
                return coord.x < 25.0 ? half4(1, 0, 0, 1) : half4(0, 1, 0, 1);
            }
        """.trimIndent()
        val bitmap = render {
            ImageFilter.makeRuntimeShader(RuntimeShaderBuilder(RuntimeEffect.makeForShader(sksl)), "content", null)
        }
        println("shader coords: x=60 -> ${bitmap.rgb(60, 50)}, x=90 -> ${bitmap.rgb(90, 50)}, x=140 -> ${bitmap.rgb(140, 50)}")
    }

    @Test
    fun liquidChainShaderAfterBlurRuns() {
        // Refraction-like: sample shifted toward the surface center, after blur.
        val sksl = """
            uniform shader content;
            uniform float2 size;
            half4 main(float2 coord) {
                float2 toCenter = size * 0.5 - coord;
                return content.eval(coord + toCenter * 0.1);
            }
        """.trimIndent()
        val bitmap = render {
            val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(sksl))
            builder.uniform("size", 100f, 50f)
            ImageFilter.makeRuntimeShader(builder, "content", blur())
        }
        assertMixedAtSeam(bitmap)
        assertUntouchedOutside(bitmap)
    }
}
