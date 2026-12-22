package io.groovin.vivid.internal.platform

import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.groovin.vivid.internal.effect.RuntimeStage
import io.groovin.vivid.internal.plan.PlatformCapabilities

/*
 * Platform seams (docs/08). Everything else lives in commonMain. Platform graphics types never leak
 * into common signatures.
 */

/** Capabilities of the platform and of the canvas currently being drawn into. */
internal expect fun DrawScope.currentPlatformCapabilities(): PlatformCapabilities

/**
 * Whether an explicit `BackgroundSource` is honoured on this platform.
 * `false` on Android (the official backdrop already supports translucent ancestors), `true` on skiko.
 */
internal expect val platformUsesBackgroundSource: Boolean

/**
 * Default, hostless backdrop strategy: filters whatever was drawn behind the surface.
 * - Android: `GraphicsLayer.backdropRenderEffect` (official, androidx compose-ui 1.14.0-alpha03+, API 31+)
 * - skiko: `Canvas.saveLayer(SaveLayerRec(backdrop = ImageFilter))`
 *
 * Owned by one surface node; holds per-surface resources.
 */
internal expect class PlatformBackdropRenderer() {
    /**
     * Draws the filtered backdrop clipped to [outline]: `stage(content = blur(backdrop))`.
     * The effect input is surface-local on every platform, so [stage] needs no position.
     *
     * @return `false` when the shader stage could not be created (blur only was drawn).
     */
    fun draw(
        scope: DrawScope,
        graphicsContext: GraphicsContext,
        outline: Outline,
        blurRadiusPx: Float,
        stage: RuntimeStage?,
    ): Boolean

    fun release(graphicsContext: GraphicsContext)
}

/**
 * Builds `stage(content = blur(input))` (or just `blur`) as a Compose [RenderEffect] and caches the
 * last one, so an unchanged request returns the same instance.
 */
internal expect class BackdropEffectFactory() {
    fun create(blurRadiusPx: Float, stage: RuntimeStage?): BackdropEffect

    fun release()
}

/** @property stageFailed the shader stage failed; [renderEffect] then contains the blur only. */
internal class BackdropEffect(val renderEffect: RenderEffect?, val stageFailed: Boolean) {
    companion object {
        val None = BackdropEffect(null, false)
    }
}

/** Radius → sigma conversion shared by Android's native blur and Skia (`r * 1/sqrt(3) + 0.5`). */
internal fun blurRadiusToSigma(radiusPx: Float): Float =
    if (radiusPx > 0f) radiusPx * 0.57735f + 0.5f else 0f
