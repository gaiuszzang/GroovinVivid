package io.groovin.vivid

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import io.groovin.vivid.internal.effect.BackgroundEffectElement
import io.groovin.vivid.internal.effect.BackgroundEffectSpec
import io.groovin.vivid.internal.effect.requireFiniteNonNegative
import io.groovin.vivid.internal.effect.requireSaturation
import io.groovin.vivid.internal.effect.requireUnit

/**
 * Blurs what is drawn behind this element, inside its bounds and [shape].
 *
 * No backdrop needs to be declared: content drawn earlier in the same window is used.
 * Content placed after this modifier (text, icons, children) is drawn sharp on top.
 *
 * Modifier order matters: in `padding(outer).backgroundBlur(...).padding(inner)` the outer padding
 * is outside the effect and the inner padding inside it. An opaque `background` placed after this
 * modifier hides the effect.
 *
 * Platform support:
 * - Android 12 (API 31)+: real blur. Older versions draw [tint] only.
 * - iOS, Desktop, Web: real blur. If an ancestor has `alpha < 1` the blur disappears; pass a
 *   [source] in that case (see [BackgroundSource]).
 *
 * Saturation, [noise] and [progressive] need runtime shaders (Android 13+ / all Skia platforms). On
 * Android 12 the plain blur is drawn and [BackgroundEffectTier.Reduced] is reported.
 *
 * @param radius blur strength. Not a guaranteed Gaussian sigma; results may differ slightly per platform.
 * @param tint color drawn over the blurred backdrop, and alone on fallback paths.
 * @param saturation backdrop color saturation in `0..4`. `1` keeps colors; above `1` gives the vivid
 *   look of system materials.
 * @param noise grain amount in `0..1`. Adds texture and hides banding in wide blurs.
 * @param progressive fades the effect across the element (see [BlurProgression]). `null` is uniform.
 * @param source optional explicit backdrop. Only needed on iOS / Desktop / Web under a translucent
 *   ancestor. Ignored on Android.
 * @param onStatusChanged called (outside of drawing) when what is actually rendered changes.
 */
@Stable
public fun Modifier.backgroundBlur(
    radius: Dp,
    shape: Shape = RectangleShape,
    tint: Color = Color.Unspecified,
    saturation: Float = 1f,
    noise: Float = 0f,
    progressive: BlurProgression? = null,
    source: BackgroundSource? = null,
    enabled: Boolean = true,
    onStatusChanged: ((BackgroundEffectStatus) -> Unit)? = null,
): Modifier {
    requireFiniteNonNegative(radius, "radius")
    requireSaturation(saturation)
    requireUnit(noise, "noise")
    return this then BackgroundEffectElement(
        spec = BackgroundEffectSpec.blur(radius, shape, tint, saturation, noise, progressive),
        source = source,
        enabled = enabled,
        onStatusChanged = onStatusChanged,
    )
}
