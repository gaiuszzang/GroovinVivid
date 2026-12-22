package io.groovin.vivid.internal.effect

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.setOutline
import androidx.compose.ui.layout.LayoutCoordinates
import io.groovin.vivid.BackgroundSource
import io.groovin.vivid.internal.log.VividLog
import io.groovin.vivid.internal.platform.BackdropEffect
import io.groovin.vivid.internal.platform.BackdropEffectFactory

/**
 * Optional strategy for skiko platforms: replays an explicit [BackgroundSource] behind the surface
 * and filters it. Unlike the Skia backdrop filter it survives ancestors with `alpha < 1`.
 *
 * Planned to be removed together with [BackgroundSource] once skiko supports backdrop filters under
 * translucent ancestors (docs/08 "제거 계획").
 */
internal class SourceReplayRenderer {
    private var layer: GraphicsLayer? = null
    private val factory = BackdropEffectFactory()
    private var applied: BackdropEffect? = null
    private var warnedCycle = false

    /**
     * @param stage shader after the blur; the effect layer is surface-local like every other path.
     * @return `null` when the source is unusable (the caller then falls back to the platform backdrop),
     *   otherwise whether the shader stage was applied (or not requested).
     */
    fun draw(
        scope: DrawScope,
        graphicsContext: GraphicsContext,
        source: BackgroundSource,
        surfaceCoordinates: LayoutCoordinates,
        outline: Outline,
        blurRadiusPx: Float,
        stage: RuntimeStage?,
    ): Boolean? {
        // Drawn while the source records: the surface is inside its own source (cycle).
        if (source.isRecording) {
            if (!warnedCycle) {
                warnedCycle = true
                VividLog.warn(
                    "An effect is placed inside its own BackgroundSource, so the source is ignored. " +
                        "Move the effect outside the element marked with Modifier.backgroundSource(source).",
                )
            }
            return null
        }
        val sourceLayer = source.layer ?: return null
        val sourceCoordinates = source.coordinates?.takeIf { it.isAttached } ?: return null
        if (!surfaceCoordinates.isAttached) return null

        // Translation-only mapping. Rotation / scale between source and surface are not supported
        // (documented on BackgroundSource) and are not detected.
        val surfaceOrigin = sourceCoordinates.localPositionOf(surfaceCoordinates, Offset.Zero)

        val effectLayer = layer ?: graphicsContext.createGraphicsLayer().also { layer = it }
        val effect = factory.create(blurRadiusPx, stage)
        if (effect !== applied) {
            applied = effect
            effectLayer.renderEffect = effect.renderEffect
        }
        effectLayer.setOutline(outline)
        effectLayer.clip = true
        with(scope) {
            effectLayer.record {
                translate(-surfaceOrigin.x, -surfaceOrigin.y) { drawLayer(sourceLayer) }
            }
            drawLayer(effectLayer)
        }
        return !effect.stageFailed
    }

    fun release(graphicsContext: GraphicsContext) {
        layer?.let(graphicsContext::releaseGraphicsLayer)
        layer = null
        applied = null
        factory.release()
    }
}
