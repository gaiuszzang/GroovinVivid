package io.groovin.vivid.internal.plan

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.ceil

/**
 * Input region planning (docs/03 §2).
 *
 * The effect *output* is clipped to the surface, but blur and refraction read pixels outside it,
 * so the *input* region is the surface inflated by `padding = ceil(D + Q + A)` and intersected
 * with the source bounds.
 */
internal object RoiPlanner {
    /** Anti-aliasing margin `A`. */
    const val AA_MARGIN_PX: Float = 1f

    /**
     * Blur support `D`. Initial experimental value (3 × radius + 2px), to be validated per backend in P1.
     * This does not claim radius == sigma.
     */
    fun blurSupportPx(blurRadiusPx: Float): Float =
        if (blurRadiusPx <= 0f) 0f else blurRadiusPx * 3f + 2f

    /** `ceil(D + Q + A)` where `Q` is the maximum refraction displacement. */
    fun paddingPx(blurRadiusPx: Float, refractionPx: Float): Int {
        require(blurRadiusPx.isFinite() && blurRadiusPx >= 0f) { "blurRadiusPx: $blurRadiusPx" }
        require(refractionPx.isFinite() && refractionPx >= 0f) { "refractionPx: $refractionPx" }
        return ceil(blurSupportPx(blurRadiusPx) + refractionPx + AA_MARGIN_PX).toInt()
    }

    /**
     * Source-space input region for a surface, or `null` when it does not intersect the source.
     * Parts outside the source are treated as transparent input, never clamped/stretched.
     *
     * @param surfaceInSource the surface bounds already mapped into source coordinates.
     */
    fun sourceRoi(surfaceInSource: Rect, paddingPx: Int, sourceSize: Size): Rect? {
        if (surfaceInSource.isEmpty || sourceSize.isEmpty()) return null
        val expanded = surfaceInSource.inflate(paddingPx.toFloat())
        val roi = expanded.intersect(Rect(0f, 0f, sourceSize.width, sourceSize.height))
        return if (roi.width <= 0f || roi.height <= 0f) null else roi
    }
}
