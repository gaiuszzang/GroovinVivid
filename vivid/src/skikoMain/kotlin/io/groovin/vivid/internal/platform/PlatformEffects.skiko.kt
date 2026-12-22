package io.groovin.vivid.internal.platform

import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import io.groovin.vivid.internal.effect.RuntimeStage
import io.groovin.vivid.internal.plan.PlatformCapabilities
import io.groovin.vivid.internal.shader.VividShaders
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

// iOS (Metal), Desktop (Metal / D3D / OpenGL / software) and Web (WebGL2) all render through Skia,
// which supports blur image filters and SkSL runtime effects on every backend.
internal actual fun DrawScope.currentPlatformCapabilities(): PlatformCapabilities = PlatformCapabilities.Full

// Skia backdrop filters disappear under ancestors with alpha < 1 (docs/07), so a source is honoured.
internal actual val platformUsesBackgroundSource: Boolean = true

/**
 * Uses Skia's backdrop filter: `saveLayer` initialises the layer with the already drawn pixels
 * filtered by an [ImageFilter]. Evaluated at playback time, so scrolling/animating content behind
 * is picked up without extra invalidation. Verified on Desktop (SkiaBackdropSpikeTest).
 *
 * Skia maps the backdrop into the layer's local space before filtering, so shader stages see
 * surface-local coordinates (verified under a translated layer in LiquidGlassRenderTest).
 */
internal actual class PlatformBackdropRenderer actual constructor() {
    private val factory = SkiaEffectFactory()
    private val clipPath = Path()

    actual fun draw(
        scope: DrawScope,
        graphicsContext: GraphicsContext,
        outline: Outline,
        blurRadiusPx: Float,
        stage: RuntimeStage?,
    ): Boolean {
        val width = scope.size.width
        val height = scope.size.height
        val effect = factory.create(blurRadiusPx, stage)
        val filter = effect.filter ?: return !effect.stageFailed
        clipPath.reset()
        clipPath.addOutline(outline)
        scope.drawIntoCanvas { canvas ->
            val skia: SkiaCanvas = canvas.skiaCanvas
            canvas.save()
            canvas.clipPath(clipPath)
            skia.saveLayer(SkiaCanvas.SaveLayerRec(bounds = SkiaRect.makeWH(width, height), backdrop = filter))
            skia.restore()
            canvas.restore()
        }
        return !effect.stageFailed
    }

    actual fun release(graphicsContext: GraphicsContext) {
        factory.release()
    }
}

internal actual class BackdropEffectFactory actual constructor() {
    private val factory = SkiaEffectFactory()
    private var source: SkiaEffect? = null
    private var last: BackdropEffect? = null

    actual fun create(blurRadiusPx: Float, stage: RuntimeStage?): BackdropEffect {
        val effect = factory.create(blurRadiusPx, stage)
        val cached = last
        if (cached != null && effect === source) return cached
        val result = BackdropEffect(effect.filter?.asComposeRenderEffect(), effect.stageFailed)
        source = effect
        last = result
        return result
    }

    actual fun release() {
        factory.release()
        source = null
        last = null
    }
}

internal class SkiaEffect(val filter: ImageFilter?, val stageFailed: Boolean)

/** Builds `stage(content = blur(backdrop))` as a Skia [ImageFilter], caching the last result. */
internal class SkiaEffectFactory {
    private var lastBlur = Float.NaN
    private var lastStage: RuntimeStage? = null
    private var last: SkiaEffect? = null
    private val builders = HashMap<String, RuntimeShaderBuilder>()

    fun create(blurRadiusPx: Float, stage: RuntimeStage?): SkiaEffect {
        val cached = last
        if (cached != null && blurRadiusPx == lastBlur && stage == lastStage) return cached
        val blur = if (blurRadiusPx > 0f) {
            val sigma = blurRadiusToSigma(blurRadiusPx)
            ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
        } else {
            null
        }
        val result = if (stage == null) {
            SkiaEffect(blur, stageFailed = false)
        } else {
            val builder = builders[stage.shader]
                ?: CompiledEffects.get(stage.shader)?.let(::RuntimeShaderBuilder)?.also { builders[stage.shader] = it }
            if (builder == null) {
                SkiaEffect(blur, stageFailed = true)
            } else {
                for (uniform in stage.uniforms) builder.uniform(uniform.name, uniform.values.toFloatArray())
                // The runtime filter reads `content` from the blurred input.
                SkiaEffect(ImageFilter.makeRuntimeShader(builder, VividShaders.CONTENT, blur), stageFailed = false)
            }
        }
        lastBlur = blurRadiusPx
        lastStage = stage
        last = result
        return result
    }

    fun release() {
        last = null
        lastStage = null
        lastBlur = Float.NaN
        builders.clear()
    }
}

/** Compiled SkSL programs are immutable and shared process-wide; `null` marks a compile failure. */
private object CompiledEffects {
    private val effects = HashMap<String, RuntimeEffect?>()

    fun get(shader: String): RuntimeEffect? = effects.getOrPut(shader) {
        try {
            RuntimeEffect.makeForShader(shader)
        } catch (e: RuntimeException) {
            // SkSL compile errors surface as RuntimeException from makeForShader.
            null
        }
    }
}
