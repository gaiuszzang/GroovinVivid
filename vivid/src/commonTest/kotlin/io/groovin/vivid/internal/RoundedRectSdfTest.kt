package io.groovin.vivid.internal

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.groovin.vivid.internal.geometry.RoundedRectSdf
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoundedRectSdfTest {
    private val density = Density(2f)
    private val size = Size(200f, 40f)

    private fun sdfOf(shape: androidx.compose.ui.graphics.Shape) =
        RoundedRectSdf.fromOutline(shape.createOutline(size, LayoutDirection.Ltr, density))

    @Test
    fun supportedShapesMapToUniformRadius() {
        assertEquals(0f, sdfOf(RectangleShape)?.cornerRadius)
        assertEquals(16f, sdfOf(RoundedCornerShape(8.dp))?.cornerRadius)
        assertEquals(20f, sdfOf(CircleShape)?.cornerRadius) // capsule
    }

    @Test
    fun signedDistanceSignAndEdges() {
        // 100 x 60 box, radius 10, center-relative.
        assertTrue(RoundedRectSdf.signedDistance(0f, 0f, 50f, 30f, 10f) < 0f)
        assertNear(0f, RoundedRectSdf.signedDistance(50f, 0f, 50f, 30f, 10f))
        assertNear(5f, RoundedRectSdf.signedDistance(55f, 0f, 50f, 30f, 10f))
        assertNear(-30f, RoundedRectSdf.signedDistance(0f, 0f, 50f, 30f, 10f))
        assertNear(10f * (1.4142135f - 1f), RoundedRectSdf.signedDistance(50f, 30f, 50f, 30f, 10f))
        // Local (top-left origin) variant.
        assertNear(-30f, RoundedRectSdf(100f, 60f, 10f).signedDistance(50f, 30f))
    }

    private fun assertNear(expected: Float, actual: Float) =
        assertTrue(abs(expected - actual) < 1e-3f, "expected $expected but was $actual")
}
