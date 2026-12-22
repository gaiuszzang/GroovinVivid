package io.groovin.vivid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Saturation, grain, progressive blur and dispersion on Desktop (Skia raster), on both the default
 * (hostless) path and the explicit source path.
 *
 * Scene: 200 x 100 px, red up to [splitX], blue after. Surface: 100 x 50 at (50, 25).
 */
class MaterialRenderTest {

    private fun render(
        useSource: Boolean = false,
        splitX: Int = 100,
        effect: Modifier.(BackgroundSource?) -> Modifier,
    ): Bitmap {
        val scene = ImageComposeScene(width = 200, height = 100, density = Density(1f)) {
            val source = rememberBackgroundSource()
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize().then(if (useSource) Modifier.backgroundSource(source) else Modifier)) {
                    Box(Modifier.width(splitX.dp).fillMaxHeight().background(Color.Red))
                    Box(Modifier.fillMaxSize().background(Color.Blue))
                }
                Box(Modifier.offset(50.dp, 25.dp).size(100.dp, 50.dp).effect(if (useSource) source else null))
            }
        }
        scene.render()
        val image = scene.render()
        scene.close()
        return Bitmap.makeFromImage(image)
    }

    private fun Bitmap.rgb(x: Int, y: Int): Triple<Int, Int, Int> {
        val c = getColor(x, y)
        return Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    }

    @Test
    fun saturationZeroIsGrayscale() {
        for (useSource in listOf(false, true)) {
            val bitmap = render(useSource) { backgroundBlur(4.dp, saturation = 0f, source = it) }
            val (r, g, b) = bitmap.rgb(70, 50) // inside, over red
            assertTrue(abs(r - g) <= 2 && abs(g - b) <= 2, "source=$useSource: gray expected, was ($r,$g,$b)")
            assertEquals(Triple(255, 0, 0), bitmap.rgb(40, 50), "source=$useSource: outside untouched")
        }
    }

    @Test
    fun noiseAddsGrain() {
        val plain = render { backgroundBlur(0.dp, noise = 0f) }
        val grainy = render { backgroundBlur(0.dp, noise = 1f) }
        val plainValues = (60..80).map { plain.rgb(it, 50).first }.toSet()
        val grainyValues = (60..80).map { grainy.rgb(it, 50).first }.toSet()
        assertEquals(1, plainValues.size, "uniform red without grain")
        assertTrue(grainyValues.size > 3, "grain varies pixel to pixel: $grainyValues")
    }

    @Test
    fun progressiveBlurFadesFromTopToBottom() {
        for (useSource in listOf(false, true)) {
            val bitmap = render(useSource) {
                backgroundBlur(10.dp, progressive = BlurProgression.vertical(1f, 0f), source = it)
            }
            val (topR, _, topB) = bitmap.rgb(100, 27)
            assertTrue(topR in 40..215 && topB in 40..215, "source=$useSource: top blurred, was r=$topR b=$topB")
            // y = 73 is 96% down the ramp: intensity 0.04, almost sharp.
            val (r, _, b) = bitmap.rgb(100, 73)
            assertTrue(r < 15 && b > 240, "source=$useSource: bottom nearly sharp (blue side), was r=$r b=$b")
            assertTrue(bitmap.rgb(99, 73).first > 240, "source=$useSource: bottom nearly sharp (red side)")
        }
    }

    @Test
    fun horizontalProgressionFollowsLayoutDirection() {
        // LTR: start (left) blurred, end (right) clear. Seam placed near each side.
        val left = render(splitX = 60) { backgroundBlur(10.dp, progressive = BlurProgression.horizontal(1f, 0f)) }
        val right = render(splitX = 140) { backgroundBlur(10.dp, progressive = BlurProgression.horizontal(1f, 0f)) }
        val (lr, _, lb) = left.rgb(60, 50)
        assertTrue(lr in 40..215 && lb in 40..215, "start side blurred, was r=$lr b=$lb")
        assertTrue(right.rgb(139, 50).first > 230 && right.rgb(141, 50).third > 230, "end side sharp")
    }

    @Test
    fun dispersionSeparatesChannelsAtTheEdgeOnly() {
        val shape = RoundedCornerShape(10.dp)
        // Seam just inside the left edge so the displaced samples straddle it.
        val plain = render(splitX = 58) { backgroundLiquidGlass(shape, blurRadius = 0.dp, refraction = 8.dp, highlight = 0f) }
        val dispersed = render(splitX = 58) {
            backgroundLiquidGlass(shape, blurRadius = 0.dp, refraction = 8.dp, highlight = 0f, dispersion = 1f)
        }
        val edge = (51..56).map { x -> plain.rgb(x, 50) to dispersed.rgb(x, 50) }
        assertTrue(edge.any { (a, b) -> a != b }, "dispersion changes the edge: $edge")
        assertEquals(plain.rgb(100, 50), dispersed.rgb(100, 50), "centre unchanged")
    }

    @Test
    fun statusIsFullWithMaterialAdjustments() {
        var status: BackgroundEffectStatus? = null
        render { backgroundBlur(8.dp, saturation = 1.5f, noise = 0.3f, onStatusChanged = { s -> status = s }) }
        assertEquals(BackgroundEffectTier.Full, status?.tier)
    }
}
