package io.groovin.vivid.internal.plan

import io.groovin.vivid.BackgroundEffectFallbackReason
import io.groovin.vivid.BackgroundEffectStatus
import io.groovin.vivid.BackgroundEffectTier

/** What the current platform/canvas can do. Produced by `currentPlatformCapabilities()`. */
internal data class PlatformCapabilities(
    /** Real backdrop blur is possible. */
    val blur: Boolean,
    /** Runtime shader (AGSL / SkSL) backdrop effects are possible. */
    val runtimeShader: Boolean,
    /** Why a capability is missing, if any. */
    val reason: BackgroundEffectFallbackReason?,
) {
    companion object {
        val Full = PlatformCapabilities(blur = true, runtimeShader = true, reason = null)
    }
}

/** The single place that maps platform facts + effect state to a render tier. */
internal object CapabilityResolver {
    fun resolve(
        isLiquidGlass: Boolean,
        active: Boolean,
        visible: Boolean,
        capabilities: PlatformCapabilities,
        blurNeedsShader: Boolean = false,
        shapeSupportsRefraction: Boolean = true,
        shaderFailed: Boolean = false,
    ): BackgroundEffectStatus = when {
        !active -> status(BackgroundEffectTier.Disabled, null)
        !visible -> status(BackgroundEffectTier.NotVisible, null)
        !capabilities.blur -> status(BackgroundEffectTier.Fallback, capabilities.reason)
        // Blur: saturation / grain / progression need the runtime shader stage.
        !isLiquidGlass && blurNeedsShader && !capabilities.runtimeShader ->
            status(BackgroundEffectTier.Reduced, capabilities.reason)
        !isLiquidGlass && blurNeedsShader && shaderFailed ->
            status(BackgroundEffectTier.Reduced, BackgroundEffectFallbackReason.ShaderFailure)
        !isLiquidGlass -> status(BackgroundEffectTier.Full, null)
        !capabilities.runtimeShader -> status(BackgroundEffectTier.Reduced, capabilities.reason)
        !shapeSupportsRefraction -> status(BackgroundEffectTier.Reduced, BackgroundEffectFallbackReason.UnsupportedShape)
        shaderFailed -> status(BackgroundEffectTier.Reduced, BackgroundEffectFallbackReason.ShaderFailure)
        else -> status(BackgroundEffectTier.Full, null)
    }

    private fun status(tier: BackgroundEffectTier, reason: BackgroundEffectFallbackReason?) =
        BackgroundEffectStatus(tier, reason)
}
