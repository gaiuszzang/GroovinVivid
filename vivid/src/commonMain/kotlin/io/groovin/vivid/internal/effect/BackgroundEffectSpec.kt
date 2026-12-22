package io.groovin.vivid.internal.effect

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.groovin.vivid.BlurProgression

/** Immutable description of one background effect. Shared by every rendering strategy. */
internal data class BackgroundEffectSpec(
    val kind: Kind,
    val shape: Shape,
    val blurRadius: Dp,
    val tint: Color,
    val saturation: Float,
    val noise: Float,
    val progression: BlurProgression?,
    val refraction: Dp,
    val edgeWidth: Dp,
    val highlight: Float,
    val dispersion: Float,
) {
    enum class Kind { Blur, LiquidGlass }

    val isLiquidGlass: Boolean get() = kind == Kind.LiquidGlass

    /** Saturation, grain or progression need the runtime shader stage. */
    val hasMaterialAdjustments: Boolean get() = saturation != 1f || noise > 0f || progression != null

    companion object {
        fun blur(
            radius: Dp,
            shape: Shape,
            tint: Color,
            saturation: Float,
            noise: Float,
            progression: BlurProgression?,
        ) = BackgroundEffectSpec(
            Kind.Blur, shape, radius, tint, saturation, noise, progression, 0.dp, 0.dp, 0f, 0f,
        )

        fun liquidGlass(
            shape: Shape,
            blurRadius: Dp,
            refraction: Dp,
            edgeWidth: Dp,
            highlight: Float,
            dispersion: Float,
            saturation: Float,
            noise: Float,
            tint: Color,
        ) = BackgroundEffectSpec(
            Kind.LiquidGlass, shape, blurRadius, tint, saturation, noise, null, refraction, edgeWidth, highlight, dispersion,
        )
    }
}

internal fun requireFiniteNonNegative(value: Dp, name: String) {
    require(value.value.isFinite() && value.value >= 0f) { "$name must be finite and >= 0: $value" }
}

internal fun requireUnit(value: Float, name: String) {
    require(value.isFinite() && value in 0f..1f) { "$name must be in 0..1: $value" }
}

internal fun requireSaturation(value: Float) {
    require(value.isFinite() && value in 0f..MAX_SATURATION) { "saturation must be in 0..$MAX_SATURATION: $value" }
}

internal const val MAX_SATURATION: Float = 4f
