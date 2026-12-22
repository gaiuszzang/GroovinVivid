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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Renders the public modifiers on Desktop (Skia raster).
 * Scene: 200 x 100 px, left half red, right half blue. Effect at x = 50..150, y = 25..75.
 */
class BackgroundEffectRenderTest {

    private fun render(
        parentAlpha: Float = 1f,
        useSource: Boolean = false,
        effect: Modifier.(BackgroundSource?) -> Modifier,
    ): Bitmap {
        val scene = ImageComposeScene(width = 200, height = 100, density = Density(1f)) {
            val source = rememberBackgroundSource()
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize().then(if (useSource) Modifier.backgroundSource(source) else Modifier)) {
                    Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Red))
                    Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Blue))
                }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = parentAlpha }) {
                    Box(Modifier.offset(50.dp, 25.dp).size(100.dp, 50.dp).effect(if (useSource) source else null))
                }
            }
        }
        val image = scene.render()
        scene.close()
        return Bitmap.makeFromImage(image)
    }

    private fun Bitmap.rgb(x: Int, y: Int): Triple<Int, Int, Int> {
        val c = getColor(x, y)
        return Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    }

    private fun assertBlurredSeam(bitmap: Bitmap) {
        val (r, _, b) = bitmap.rgb(100, 50)
        assertTrue(r in 40..215 && b in 40..215, "seam inside effect should be blurred, was r=$r b=$b")
    }

    private fun assertOutsideUntouched(bitmap: Bitmap) {
        assertEquals(Triple(255, 0, 0), bitmap.rgb(99, 10))
        assertEquals(Triple(0, 0, 255), bitmap.rgb(100, 10))
    }

    @Test
    fun backgroundBlurWithoutSource() {
        val bitmap = render { backgroundBlur(10.dp) }
        assertBlurredSeam(bitmap)
        assertOutsideUntouched(bitmap)
    }

    @Test
    fun backgroundBlurClipsToShape() {
        val bitmap = render { backgroundBlur(10.dp, shape = RoundedCornerShape(25.dp)) }
        assertBlurredSeam(bitmap)
        // Effect top-left corner (51, 26) is outside the rounded shape: original red.
        assertEquals(Triple(255, 0, 0), bitmap.rgb(51, 26))
    }

    @Test
    fun liquidGlassRendersBlurPath() {
        // Refraction is P2; liquid glass currently renders blur + rim.
        val bitmap = render { backgroundLiquidGlass(RoundedCornerShape(25.dp), blurRadius = 10.dp) }
        assertBlurredSeam(bitmap)
        assertOutsideUntouched(bitmap)
    }

    @Test
    fun translucentParentNeedsSource() {
        // Known skiko limitation without a source: the blur disappears.
        val (r, _, b) = render(parentAlpha = 0.5f) { backgroundBlur(10.dp, source = it) }.rgb(100, 50)
        assertEquals(0 to 255, r to b, "documented limitation changed? (r=$r b=$b) — re-evaluate BackgroundSource")

        // With a source: blurred and composited at the parent's alpha.
        val withSource = render(parentAlpha = 0.5f, useSource = true) { backgroundBlur(10.dp, source = it) }
        val (sr, _, sb) = withSource.rgb(100, 50)
        assertTrue(sr in 30..100 && sb in 150..230, "expected half-alpha blur over blue, was r=$sr b=$sb")
        assertOutsideUntouched(withSource)
    }
}
