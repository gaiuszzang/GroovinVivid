package io.groovin.vivid.internal

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.groovin.vivid.internal.geometry.RoundedRectSdf
import kotlin.test.Test
import kotlin.test.assertNull

/** Path-based outlines need a real graphics Path, so this lives in desktopTest. */
class UnsupportedShapeSdfTest {
    private fun sdfOf(shape: Shape) =
        RoundedRectSdf.fromOutline(shape.createOutline(Size(200f, 40f), LayoutDirection.Ltr, Density(2f)))

    @Test
    fun unsupportedShapesHaveNoSdf() {
        assertNull(sdfOf(CutCornerShape(8.dp)))
        assertNull(sdfOf(RoundedCornerShape(topStart = 8.dp, topEnd = 0.dp, bottomEnd = 8.dp, bottomStart = 8.dp)))
    }
}
