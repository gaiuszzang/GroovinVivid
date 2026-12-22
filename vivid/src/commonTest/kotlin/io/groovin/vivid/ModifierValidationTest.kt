package io.groovin.vivid

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class ModifierValidationTest {
    @Test
    fun rejectsInvalidValues() {
        assertFailsWith<IllegalArgumentException> { Modifier.backgroundBlur(radius = (-1).dp) }
        assertFailsWith<IllegalArgumentException> { Modifier.backgroundBlur(radius = Float.NaN.dp) }
        assertFailsWith<IllegalArgumentException> { Modifier.backgroundLiquidGlass(CircleShape, refraction = Float.POSITIVE_INFINITY.dp) }
        assertFailsWith<IllegalArgumentException> { Modifier.backgroundLiquidGlass(CircleShape, highlight = 1.5f) }
        assertFailsWith<IllegalArgumentException> { Modifier.backgroundBlur(8.dp, saturation = -0.1f) }
        assertFailsWith<IllegalArgumentException> { Modifier.backgroundBlur(8.dp, saturation = 5f) }
        assertFailsWith<IllegalArgumentException> { Modifier.backgroundBlur(8.dp, noise = 1.1f) }
        assertFailsWith<IllegalArgumentException> { Modifier.backgroundLiquidGlass(CircleShape, dispersion = -1f) }
        assertFailsWith<IllegalArgumentException> { BlurProgression.vertical(startIntensity = 2f) }
        assertFailsWith<IllegalArgumentException> { BlurProgression.horizontal(endIntensity = Float.NaN) }
    }

    @Test
    fun equalParametersProduceEqualModifiers() {
        // Value equality lets Compose skip node updates on recomposition.
        assertEquals(Modifier.backgroundBlur(12.dp), Modifier.backgroundBlur(12.dp))
        assertNotEquals(Modifier.backgroundBlur(12.dp), Modifier.backgroundBlur(13.dp))
        assertEquals(
            Modifier.backgroundBlur(12.dp, progressive = BlurProgression.vertical()),
            Modifier.backgroundBlur(12.dp, progressive = BlurProgression.vertical()),
        )
        assertNotEquals(
            Modifier.backgroundBlur(12.dp, progressive = BlurProgression.vertical()),
            Modifier.backgroundBlur(12.dp, progressive = BlurProgression.horizontal()),
        )
    }
}
