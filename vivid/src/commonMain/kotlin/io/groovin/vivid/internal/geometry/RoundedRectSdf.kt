package io.groovin.vivid.internal.geometry

import androidx.compose.ui.graphics.Outline
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Rounded rectangle described by its size and a single corner radius — the only geometry the
 * refraction shader can evaluate exactly. Kotlin mirror of the shader's distance function.
 */
internal data class RoundedRectSdf(val width: Float, val height: Float, val cornerRadius: Float) {

    /**
     * Signed distance from point `(x, y)` in local coordinates (top-left origin) to the edge.
     * Negative inside.
     */
    fun signedDistance(x: Float, y: Float): Float =
        signedDistance(x - width / 2f, y - height / 2f, width / 2f, height / 2f, cornerRadius)

    companion object {
        private const val EPSILON = 0.01f

        /**
         * Returns the SDF geometry for rectangles and rounded rectangles whose four corners share one
         * circular radius (e.g. `RectangleShape`, `RoundedCornerShape(16.dp)`, `CircleShape`), or `null`
         * for anything else (paths, cut corners, mixed radii).
         */
        fun fromOutline(outline: Outline): RoundedRectSdf? = when (outline) {
            is Outline.Rectangle -> RoundedRectSdf(outline.rect.width, outline.rect.height, 0f)
            is Outline.Rounded -> {
                val r = outline.roundRect
                val radii = listOf(r.topLeftCornerRadius, r.topRightCornerRadius, r.bottomRightCornerRadius, r.bottomLeftCornerRadius)
                val first = radii.first()
                val uniform = radii.all { abs(it.x - first.x) < EPSILON && abs(it.y - first.y) < EPSILON } &&
                    abs(first.x - first.y) < EPSILON
                if (!uniform) {
                    null
                } else {
                    val maxRadius = min(r.width, r.height) / 2f
                    RoundedRectSdf(r.width, r.height, first.x.coerceIn(0f, maxRadius))
                }
            }
            is Outline.Generic -> null
        }

        /**
         * Signed distance from point `(x, y)` (relative to the rectangle center) to a rounded rectangle
         * with half extents `(halfWidth, halfHeight)` and corner [radius]. Negative inside.
         */
        fun signedDistance(x: Float, y: Float, halfWidth: Float, halfHeight: Float, radius: Float): Float {
            val r = radius.coerceIn(0f, min(halfWidth, halfHeight))
            val qx = abs(x) - (halfWidth - r)
            val qy = abs(y) - (halfHeight - r)
            val ox = max(qx, 0f)
            val oy = max(qy, 0f)
            return sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - r
        }
    }
}
