package io.groovin.vivid

import androidx.compose.runtime.Immutable

/**
 * Makes [backgroundBlur] fade across the element (progressive blur), e.g. a top bar that is fully
 * blurred at the top and clear at the bottom.
 *
 * The blurred backdrop, grain and tint are blended with the sharp backdrop by a linear intensity
 * ramp. `1` is fully blurred, `0` shows the backdrop unchanged.
 */
@Immutable
public class BlurProgression private constructor(
    internal val orientation: Orientation,
    internal val startIntensity: Float,
    internal val endIntensity: Float,
) {
    internal enum class Orientation { Vertical, Horizontal }

    override fun equals(other: Any?): Boolean = other is BlurProgression &&
        other.orientation == orientation &&
        other.startIntensity == startIntensity &&
        other.endIntensity == endIntensity

    override fun hashCode(): Int =
        (orientation.hashCode() * 31 + startIntensity.hashCode()) * 31 + endIntensity.hashCode()

    override fun toString(): String =
        "BlurProgression($orientation, start=$startIntensity, end=$endIntensity)"

    public companion object {
        /** From the top ([startIntensity]) to the bottom ([endIntensity]). */
        public fun vertical(startIntensity: Float = 1f, endIntensity: Float = 0f): BlurProgression =
            create(Orientation.Vertical, startIntensity, endIntensity)

        /** From the start edge ([startIntensity]) to the end edge ([endIntensity]); follows layout direction. */
        public fun horizontal(startIntensity: Float = 1f, endIntensity: Float = 0f): BlurProgression =
            create(Orientation.Horizontal, startIntensity, endIntensity)

        private fun create(orientation: Orientation, start: Float, end: Float): BlurProgression {
            require(start.isFinite() && start in 0f..1f) { "startIntensity must be in 0..1: $start" }
            require(end.isFinite() && end in 0f..1f) { "endIntensity must be in 0..1: $end" }
            return BlurProgression(orientation, start, end)
        }
    }
}
