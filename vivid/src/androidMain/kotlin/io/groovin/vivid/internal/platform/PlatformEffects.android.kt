package io.groovin.vivid.internal.platform

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.setOutline
import androidx.compose.ui.graphics.nativeCanvas
import io.groovin.vivid.BackgroundEffectFallbackReason
import io.groovin.vivid.internal.effect.RuntimeStage
import io.groovin.vivid.internal.plan.PlatformCapabilities
import io.groovin.vivid.internal.shader.VividShaders
import android.graphics.RenderEffect as AndroidRenderEffect

private val ApiTooLowForBlur = PlatformCapabilities(false, false, BackgroundEffectFallbackReason.UnsupportedApi)
private val SoftwareCanvas = PlatformCapabilities(false, false, BackgroundEffectFallbackReason.SoftwareCanvas)
private val BlurOnly = PlatformCapabilities(true, false, BackgroundEffectFallbackReason.UnsupportedApi)

internal actual fun DrawScope.currentPlatformCapabilities(): PlatformCapabilities = when {
    Build.VERSION.SDK_INT < 31 -> ApiTooLowForBlur
    !drawContext.canvas.nativeCanvas.isHardwareAccelerated -> SoftwareCanvas
    Build.VERSION.SDK_INT < 33 -> BlurOnly
    else -> PlatformCapabilities.Full
}

// The official backdrop handles translucent ancestors, so an explicit source is never needed.
internal actual val platformUsesBackgroundSource: Boolean = false

/**
 * Uses Compose's official `GraphicsLayer.backdropRenderEffect` (androidx compose-ui 1.14.0-alpha03+):
 * the framework replays what the window drew before this layer and filters it. No host needed.
 *
 * The effect's input coordinates are layer-local, so shader stages need no position and the effect is
 * not rebuilt when the surface moves.
 */
internal actual class PlatformBackdropRenderer actual constructor() {
    private var layer: GraphicsLayer? = null
    private val factory = BackdropEffectFactory()
    private var applied: BackdropEffect? = null

    actual fun draw(
        scope: DrawScope,
        graphicsContext: GraphicsContext,
        outline: Outline,
        blurRadiusPx: Float,
        stage: RuntimeStage?,
    ): Boolean {
        val layer = layer ?: graphicsContext.createGraphicsLayer().also { layer = it }
        val effect = factory.create(blurRadiusPx, stage)
        if (effect !== applied) {
            applied = effect
            layer.backdropRenderEffect = effect.renderEffect
        }
        layer.setOutline(outline)
        layer.clip = true
        with(scope) {
            layer.record { }
            drawLayer(layer)
        }
        return !effect.stageFailed
    }

    actual fun release(graphicsContext: GraphicsContext) {
        layer?.let(graphicsContext::releaseGraphicsLayer)
        layer = null
        applied = null
        factory.release()
    }
}

internal actual class BackdropEffectFactory actual constructor() {
    private var lastBlur = Float.NaN
    private var lastStage: RuntimeStage? = null
    private var last: BackdropEffect? = null

    // One RuntimeShader per shader source and surface: RenderEffect snapshots the uniforms when created.
    private val shaders = HashMap<String, RuntimeShader>()
    private val failedShaders = HashSet<String>()

    actual fun create(blurRadiusPx: Float, stage: RuntimeStage?): BackdropEffect {
        val cached = last
        if (cached != null && blurRadiusPx == lastBlur && stage == lastStage) return cached
        val result = build(blurRadiusPx, stage)
        lastBlur = blurRadiusPx
        lastStage = stage
        last = result
        return result
    }

    private fun build(blurRadiusPx: Float, stage: RuntimeStage?): BackdropEffect {
        if (Build.VERSION.SDK_INT < 31) return BackdropEffect.None
        if (stage == null || Build.VERSION.SDK_INT < 33) return blurOnly(blurRadiusPx, stageFailed = false)
        val stageEffect = stageEffect(stage) ?: return blurOnly(blurRadiusPx, stageFailed = true)
        val effect = if (blurRadiusPx > 0f) {
            val blur = AndroidRenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
            // chain(outer, inner): inner (blur) runs first, then the stage reads the blurred input.
            AndroidRenderEffect.createChainEffect(stageEffect, blur)
        } else {
            stageEffect
        }
        return BackdropEffect(effect.asComposeRenderEffect(), stageFailed = false)
    }

    // Clamp: the shape clip keeps sampling inside the bounds (like BlurredEdgeTreatment(shape)).
    private fun blurOnly(blurRadiusPx: Float, stageFailed: Boolean): BackdropEffect = BackdropEffect(
        if (blurRadiusPx > 0f) BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp) else null,
        stageFailed,
    )

    @RequiresApi(33)
    private fun stageEffect(stage: RuntimeStage): AndroidRenderEffect? {
        if (stage.shader in failedShaders) return null
        val shader = shaders[stage.shader] ?: try {
            RuntimeShader(stage.shader).also { shaders[stage.shader] = it }
        } catch (e: IllegalArgumentException) {
            // AGSL compile errors surface as IllegalArgumentException.
            failedShaders += stage.shader
            return null
        }
        for (uniform in stage.uniforms) {
            shader.setFloatUniform(uniform.name, uniform.values.toFloatArray())
        }
        return AndroidRenderEffect.createRuntimeShaderEffect(shader, VividShaders.CONTENT)
    }

    actual fun release() {
        last = null
        lastStage = null
        lastBlur = Float.NaN
        shaders.clear()
        failedShaders.clear()
    }
}
