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
 * Optics shader on Desktop (Skia raster): verifies it runs, that its geometry lines up with the surface
 * on every path (hostless at the root, hostless under a translated layer, explicit source), and the
 * refraction direction (inwards).
 *
 * Scene: 200 x 100 px. Surface: 100 x 50 at (50 + shift, 25).
 */
class LiquidGlassRenderTest {

    private enum class Path { Hostless, HostlessTranslatedLayer, Source, SourceTranslucentParent }

    private fun render(
        path: Path,
        splitX: Int,
        refraction: Int,
        highlight: Float,
        onStatus: (BackgroundEffectStatus) -> Unit = {},
    ): Pair<Bitmap, Int> {
        val shift = if (path == Path.HostlessTranslatedLayer) 20 else 0
        val useSource = path == Path.Source || path == Path.SourceTranslucentParent
        val scene = ImageComposeScene(width = 200, height = 100, density = Density(1f)) {
            val source = rememberBackgroundSource()
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize().then(if (useSource) Modifier.backgroundSource(source) else Modifier)) {
                    Box(Modifier.width(splitX.dp).fillMaxHeight().background(Color.Red))
                    Box(Modifier.fillMaxSize().background(Color.Blue))
                }
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        translationX = shift.toFloat()
                        if (path == Path.SourceTranslucentParent) alpha = 0.999f
                    },
                ) {
                    Box(
                        Modifier.offset(50.dp, 25.dp).size(100.dp, 50.dp).backgroundLiquidGlass(
                            shape = RoundedCornerShape(10.dp),
                            blurRadius = 0.dp,
                            refraction = refraction.dp,
                            edgeWidth = 16.dp,
                            highlight = highlight,
                            source = if (useSource) source else null,
                            onStatusChanged = onStatus,
                        ),
                    )
                }
            }
        }
        val image = scene.render()
        scene.render() // status is published after the first frame
        scene.close()
        return Bitmap.makeFromImage(image) to shift
    }

    private fun Bitmap.rgb(x: Int, y: Int): Triple<Int, Int, Int> {
        val c = getColor(x, y)
        return Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    }

    @Test
    fun refractionPullsBackdropInwardsOnEveryPath() {
        for (path in Path.entries) {
            // Backdrop: red up to x = 56 + shift, blue after. Surface left edge at 50 + shift.
            val shift = if (path == Path.HostlessTranslatedLayer) 20 else 0
            val (plain, _) = render(path, splitX = 56 + shift, refraction = 0, highlight = 0f)
            val (refracted, _) = render(path, splitX = 56 + shift, refraction = 8, highlight = 0f)
            val x = 52 + shift
            assertEquals(255, plain.rgb(x, 50).first, "$path: without refraction the edge shows red")
            assertTrue(refracted.rgb(x, 50).third > 200, "$path: refraction samples inwards (blue), was ${refracted.rgb(x, 50)}")
            // Centre and outside are unchanged.
            assertEquals(Triple(0, 0, 255), refracted.rgb(100 + shift, 50), "$path: centre")
            assertEquals(Triple(255, 0, 0), refracted.rgb(48 + shift, 50), "$path: outside")
        }
    }

    @Test
    fun highlightFollowsSurfaceGeometryOnEveryPath() {
        for (path in Path.entries) {
            val shift = if (path == Path.HostlessTranslatedLayer) 20 else 0
            // Uniform blue backdrop (split at 0).
            val (bitmap, _) = render(path, splitX = 0, refraction = 0, highlight = 1f)
            val left = bitmap.rgb(52 + shift, 50)
            val right = bitmap.rgb(147 + shift, 50)
            val centre = bitmap.rgb(100 + shift, 50)
            assertEquals(Triple(0, 0, 255), centre, "$path: centre untouched")
            assertTrue(left.first > 100, "$path: lit (top-left facing) edge brightens, was $left")
            assertTrue(right.first in 1 until left.first, "$path: far edge is dimmer, left=$left right=$right")
        }
    }

    @Test
    fun statusIsFullWhenOpticsRun() {
        var status: BackgroundEffectStatus? = null
        render(Path.Hostless, splitX = 100, refraction = 8, highlight = 0.35f) { status = it }
        assertEquals(BackgroundEffectTier.Full, status?.tier)
    }
}
