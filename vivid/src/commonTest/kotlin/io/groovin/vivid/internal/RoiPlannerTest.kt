package io.groovin.vivid.internal

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import io.groovin.vivid.internal.plan.RoiPlanner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RoiPlannerTest {
    @Test
    fun paddingCombinesBlurRefractionAndAa() {
        assertEquals(1, RoiPlanner.paddingPx(0f, 0f))
        assertEquals(33, RoiPlanner.paddingPx(10f, 0f)) // 3*10 + 2 + 1
        assertEquals(45, RoiPlanner.paddingPx(10f, 11.5f)) // ceil(32 + 11.5 + 1)
        assertFailsWith<IllegalArgumentException> { RoiPlanner.paddingPx(Float.NaN, 0f) }
    }

    @Test
    fun roiIsInflatedAndIntersectedWithSource() {
        val source = Size(1000f, 2000f)
        assertEquals(
            Rect(90f, 90f, 310f, 210f),
            RoiPlanner.sourceRoi(Rect(100f, 100f, 300f, 200f), 10, source),
        )
        // Partially outside: clipped to source, never extended.
        assertEquals(
            Rect(0f, 0f, 60f, 60f),
            RoiPlanner.sourceRoi(Rect(-50f, -50f, 50f, 50f), 10, source),
        )
    }

    @Test
    fun fullyOutsideOrEmptyHasNoRoi() {
        val source = Size(100f, 100f)
        assertNull(RoiPlanner.sourceRoi(Rect(200f, 200f, 300f, 300f), 10, source))
        assertNull(RoiPlanner.sourceRoi(Rect(10f, 10f, 10f, 50f), 10, source))
    }
}
