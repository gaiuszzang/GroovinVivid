package io.groovin.vivid

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.groovin.vivid.internal.effect.BackgroundEffectElement
import io.groovin.vivid.internal.effect.BackgroundEffectSpec
import io.groovin.vivid.internal.effect.requireFiniteNonNegative
import io.groovin.vivid.internal.effect.requireSaturation
import io.groovin.vivid.internal.effect.requireUnit

/**
 * Renders what is drawn behind this element as liquid glass: edge refraction, a rim highlight and an
 * optional blur, inside its bounds and [shape].
 *
 * Like [backgroundBlur], no backdrop needs to be declared, and content placed after this modifier is
 * drawn sharp on top.
 *
 * Refraction needs an exact shape distance field, so it is applied only to rectangles and uniformly
 * rounded rectangles (including `RoundedCornerShape` and `CircleShape`). Other shapes render without
 * refraction and report [BackgroundEffectTier.Reduced] with [BackgroundEffectFallbackReason.UnsupportedShape].
 *
 * Platform support:
 * - Android 13 (API 33)+: full. Android 12: blur + tint + rim. Older: tint + rim.
 * - iOS, Desktop, Web: full. Under an ancestor with `alpha < 1` pass a [source] (see [BackgroundSource]).
 *
 * @param blurRadius blur applied before refraction. `0.dp` for clear glass.
 * @param refraction maximum backdrop displacement at the edge.
 * @param edgeWidth inner band from the edge where refraction and the rim apply.
 * @param highlight rim highlight intensity in `0..1`.
 * @param dispersion color separation at the refracting edge in `0..1` (prism-like fringes). `0` is off.
 * @param saturation backdrop color saturation in `0..4`. `1` keeps colors.
 * @param noise grain amount in `0..1`.
 * @param tint color drawn over the processed backdrop.
 * @param source optional explicit backdrop for iOS / Desktop / Web. Ignored on Android.
 * @param onStatusChanged called (outside of drawing) when what is actually rendered changes.
 */
@Stable
public fun Modifier.backgroundLiquidGlass(
    shape: Shape,
    blurRadius: Dp = 4.dp,
    refraction: Dp = 8.dp,
    edgeWidth: Dp = 16.dp,
    highlight: Float = 0.35f,
    dispersion: Float = 0f,
    saturation: Float = 1f,
    noise: Float = 0f,
    tint: Color = Color.Unspecified,
    source: BackgroundSource? = null,
    enabled: Boolean = true,
    onStatusChanged: ((BackgroundEffectStatus) -> Unit)? = null,
): Modifier {
    requireFiniteNonNegative(blurRadius, "blurRadius")
    requireFiniteNonNegative(refraction, "refraction")
    requireFiniteNonNegative(edgeWidth, "edgeWidth")
    requireUnit(highlight, "highlight")
    requireUnit(dispersion, "dispersion")
    requireSaturation(saturation)
    requireUnit(noise, "noise")
    return this then BackgroundEffectElement(
        spec = BackgroundEffectSpec.liquidGlass(
            shape, blurRadius, refraction, edgeWidth, highlight, dispersion, saturation, noise, tint,
        ),
        source = source,
        enabled = enabled,
        onStatusChanged = onStatusChanged,
    )
}
