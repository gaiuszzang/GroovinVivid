package io.groovin.vivid.internal.effect

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.dp
import io.groovin.vivid.BackgroundEffectStatus
import io.groovin.vivid.BackgroundEffectTier
import io.groovin.vivid.BackgroundSource
import io.groovin.vivid.internal.geometry.RoundedRectSdf
import io.groovin.vivid.internal.plan.CapabilityResolver
import io.groovin.vivid.internal.plan.PlatformCapabilities
import io.groovin.vivid.internal.shader.VividShaders
import io.groovin.vivid.BlurProgression
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.LayoutDirection
import io.groovin.vivid.internal.platform.PlatformBackdropRenderer
import io.groovin.vivid.internal.platform.currentPlatformCapabilities
import io.groovin.vivid.internal.platform.platformUsesBackgroundSource
import kotlinx.coroutines.launch

internal data class BackgroundEffectElement(
    val spec: BackgroundEffectSpec,
    val source: BackgroundSource?,
    val enabled: Boolean,
    val onStatusChanged: ((BackgroundEffectStatus) -> Unit)?,
) : ModifierNodeElement<BackgroundEffectNode>() {
    override fun create(): BackgroundEffectNode = BackgroundEffectNode(spec, source, enabled, onStatusChanged)

    override fun update(node: BackgroundEffectNode) {
        node.update(spec, source, enabled, onStatusChanged)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = if (spec.isLiquidGlass) "backgroundLiquidGlass" else "backgroundBlur"
        properties["spec"] = spec
        properties["source"] = source
        properties["enabled"] = enabled
    }
}

/**
 * Draws, in order: processed backdrop → tint → rim (liquid glass) → original content.
 * Content is never passed through the effect.
 *
 * Backdrop strategy (docs/08):
 * - default: [PlatformBackdropRenderer] (Android official backdrop / Skia backdrop filter)
 * - skiko + usable [BackgroundSource]: [SourceReplayRenderer]
 */
internal class BackgroundEffectNode(
    private var spec: BackgroundEffectSpec,
    private var source: BackgroundSource?,
    private var enabled: Boolean,
    private var onStatusChanged: ((BackgroundEffectStatus) -> Unit)?,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {

    private var coordinates: LayoutCoordinates? = null
    private var lastStatus: BackgroundEffectStatus? = null
    private var platformBackdrop: PlatformBackdropRenderer? = null
    private var sourceReplay: SourceReplayRenderer? = null

    fun update(
        spec: BackgroundEffectSpec,
        source: BackgroundSource?,
        enabled: Boolean,
        onStatusChanged: ((BackgroundEffectStatus) -> Unit)?,
    ) {
        val changed = this.spec != spec || this.source !== source || this.enabled != enabled
        this.spec = spec
        this.source = source
        this.enabled = enabled
        this.onStatusChanged = onStatusChanged
        if (changed) invalidateDraw()
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    override fun ContentDrawScope.draw() {
        val outline = spec.shape.createOutline(size, layoutDirection, this)
        val sdf = if (spec.isLiquidGlass) RoundedRectSdf.fromOutline(outline) else null
        val capabilities = currentPlatformCapabilities()
        var status = resolveStatus(capabilities, shapeSupportsRefraction = sdf != null, shaderFailed = false)

        val tier = status.tier
        var stageApplied = false
        if (tier == BackgroundEffectTier.Full || tier == BackgroundEffectTier.Reduced) {
            val stage = if (capabilities.runtimeShader) runtimeStage(sdf) else null
            val stageOk = drawBackdrop(outline, stage)
            stageApplied = stage != null && stageOk
            if (stage != null && !stageOk) {
                status = resolveStatus(capabilities, shapeSupportsRefraction = sdf != null, shaderFailed = true)
            }
        }
        if (tier != BackgroundEffectTier.Disabled && tier != BackgroundEffectTier.NotVisible) {
            drawDecoration(outline, opticsApplied = stageApplied && sdf != null, maskApplied = stageApplied)
        }
        drawContent()
        publish(status)
    }

    private fun ContentDrawScope.resolveStatus(
        capabilities: PlatformCapabilities,
        shapeSupportsRefraction: Boolean,
        shaderFailed: Boolean,
    ): BackgroundEffectStatus = CapabilityResolver.resolve(
        isLiquidGlass = spec.isLiquidGlass,
        active = enabled,
        visible = size.width > 0f && size.height > 0f,
        capabilities = capabilities,
        blurNeedsShader = spec.hasMaterialAdjustments,
        shapeSupportsRefraction = shapeSupportsRefraction,
        shaderFailed = shaderFailed,
    )

    /**
     * The shader stage after the blur, or `null` when the plain blur is enough.
     * Liquid glass on an SDF shape uses the optics shader (which includes saturation / grain);
     * everything else uses the material shader when adjustments are requested.
     */
    private fun DrawScope.runtimeStage(sdf: RoundedRectSdf?): RuntimeStage? {
        if (sdf != null) {
            return RuntimeStage(
                VividShaders.LIQUID_GLASS,
                listOf(
                    uniform(VividShaders.U_SIZE, sdf.width, sdf.height),
                    uniform(VividShaders.U_RADIUS, sdf.cornerRadius),
                    uniform(VividShaders.U_REFRACTION, spec.refraction.toPx()),
                    uniform(VividShaders.U_EDGE_WIDTH, spec.edgeWidth.toPx()),
                    uniform(VividShaders.U_HIGHLIGHT, spec.highlight),
                    uniform(VividShaders.U_DISPERSION, spec.dispersion),
                    uniform(VividShaders.U_SATURATION, spec.saturation),
                    uniform(VividShaders.U_NOISE, spec.noise),
                ),
            )
        }
        if (!spec.hasMaterialAdjustments) return null
        val mask = progressionMask()
        return RuntimeStage(
            VividShaders.BLUR_MATERIAL,
            listOf(
                uniform(VividShaders.U_SATURATION, spec.saturation),
                uniform(VividShaders.U_NOISE, spec.noise),
                uniform(VividShaders.U_MASK_START, mask.start.x, mask.start.y),
                uniform(VividShaders.U_MASK_END, mask.end.x, mask.end.y),
                uniform(VividShaders.U_MASK_INTENSITY, mask.startIntensity, mask.endIntensity),
            ),
        )
    }

    /** Progression axis in surface-local px. Horizontal follows the layout direction. */
    private fun DrawScope.progressionMask(): ProgressionMask {
        val progression = spec.progression ?: return ProgressionMask.None
        val start: Offset
        val end: Offset
        when {
            progression.orientation == BlurProgression.Orientation.Vertical -> {
                start = Offset.Zero
                end = Offset(0f, size.height)
            }
            layoutDirection == LayoutDirection.Ltr -> {
                start = Offset.Zero
                end = Offset(size.width, 0f)
            }
            else -> {
                start = Offset(size.width, 0f)
                end = Offset.Zero
            }
        }
        return ProgressionMask(start, end, progression.startIntensity, progression.endIntensity)
    }

    /** @return `false` when the shader stage failed (blur only was drawn). */
    private fun ContentDrawScope.drawBackdrop(outline: Outline, stage: RuntimeStage?): Boolean {
        val blurPx = spec.blurRadius.toPx()
        val graphicsContext = requireGraphicsContext()
        val source = source
        if (platformUsesBackgroundSource && source != null) {
            val surfaceCoordinates = coordinates
            val replay = sourceReplay ?: SourceReplayRenderer().also { sourceReplay = it }
            if (surfaceCoordinates != null) {
                replay.draw(this, graphicsContext, source, surfaceCoordinates, outline, blurPx, stage)
                    ?.let { return it }
            }
        }
        val backdrop = platformBackdrop ?: PlatformBackdropRenderer().also { platformBackdrop = it }
        return backdrop.draw(this, graphicsContext, outline, blurPx, stage)
    }

    private fun DrawScope.drawDecoration(outline: Outline, opticsApplied: Boolean, maskApplied: Boolean) {
        if (spec.tint.isSpecified) {
            val mask = if (maskApplied) progressionMask() else ProgressionMask.None
            if (mask === ProgressionMask.None) {
                drawOutline(outline, spec.tint)
            } else {
                // The tint follows the same ramp as the blurred backdrop.
                val brush = Brush.linearGradient(
                    0f to spec.tint.copy(alpha = spec.tint.alpha * mask.startIntensity),
                    1f to spec.tint.copy(alpha = spec.tint.alpha * mask.endIntensity),
                    start = mask.start,
                    end = mask.end,
                )
                drawOutline(outline, brush)
            }
        }
        // Without optics (Reduced / Fallback) a flat rim stands in for the shaded highlight.
        if (!opticsApplied && spec.isLiquidGlass && spec.highlight > 0f) {
            drawOutline(
                outline = outline,
                color = Color.White.copy(alpha = 0.6f * spec.highlight),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }

    /** Status callbacks run outside of draw and only on transitions. */
    private fun publish(status: BackgroundEffectStatus) {
        if (status == lastStatus) return
        lastStatus = status
        val callback = onStatusChanged ?: return
        if (isAttached) coroutineScope.launch { callback(status) }
    }

    override fun onDetach() {
        val graphicsContext = requireGraphicsContext()
        platformBackdrop?.release(graphicsContext)
        platformBackdrop = null
        sourceReplay?.release(graphicsContext)
        sourceReplay = null
        coordinates = null
        lastStatus = null
    }
}

private class ProgressionMask(val start: Offset, val end: Offset, val startIntensity: Float, val endIntensity: Float) {
    companion object {
        val None = ProgressionMask(Offset.Zero, Offset(0f, 1f), 1f, 1f)
    }
}
