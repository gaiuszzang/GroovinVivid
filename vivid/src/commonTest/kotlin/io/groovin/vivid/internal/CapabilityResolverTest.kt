package io.groovin.vivid.internal

import io.groovin.vivid.BackgroundEffectFallbackReason
import io.groovin.vivid.BackgroundEffectTier
import io.groovin.vivid.internal.plan.CapabilityResolver
import io.groovin.vivid.internal.plan.PlatformCapabilities
import kotlin.test.Test
import kotlin.test.assertEquals

class CapabilityResolverTest {
    private val android30 = PlatformCapabilities(false, false, BackgroundEffectFallbackReason.UnsupportedApi)
    private val android32 = PlatformCapabilities(true, false, BackgroundEffectFallbackReason.UnsupportedApi)
    private val full = PlatformCapabilities.Full

    private fun resolve(
        liquid: Boolean,
        caps: PlatformCapabilities,
        active: Boolean = true,
        visible: Boolean = true,
        shape: Boolean = true,
        shaderFailed: Boolean = false,
    ) = CapabilityResolver.resolve(
        liquid, active, visible, caps,
        shapeSupportsRefraction = shape, shaderFailed = shaderFailed,
    )

    @Test
    fun supportMatrix() {
        assertEquals(BackgroundEffectTier.Full, resolve(liquid = false, caps = full).tier)
        assertEquals(BackgroundEffectTier.Full, resolve(liquid = true, caps = full).tier)
        assertEquals(BackgroundEffectTier.Full, resolve(liquid = false, caps = android32).tier)
        resolve(liquid = true, caps = android32).let {
            assertEquals(BackgroundEffectTier.Reduced, it.tier)
            assertEquals(BackgroundEffectFallbackReason.UnsupportedApi, it.reason)
        }
        resolve(liquid = false, caps = android30).let {
            assertEquals(BackgroundEffectTier.Fallback, it.tier)
            assertEquals(BackgroundEffectFallbackReason.UnsupportedApi, it.reason)
        }
    }

    @Test
    fun blurMaterialAdjustmentsNeedRuntimeShaders() {
        CapabilityResolver.resolve(false, true, true, android32, blurNeedsShader = true).let {
            assertEquals(BackgroundEffectTier.Reduced, it.tier)
            assertEquals(BackgroundEffectFallbackReason.UnsupportedApi, it.reason)
        }
        CapabilityResolver.resolve(false, true, true, full, blurNeedsShader = true, shaderFailed = true).let {
            assertEquals(BackgroundEffectTier.Reduced, it.tier)
            assertEquals(BackgroundEffectFallbackReason.ShaderFailure, it.reason)
        }
        assertEquals(BackgroundEffectTier.Full, CapabilityResolver.resolve(false, true, true, full, blurNeedsShader = true).tier)
        assertEquals(BackgroundEffectTier.Full, CapabilityResolver.resolve(false, true, true, android32).tier)
    }

    @Test
    fun disabledAndInvisibleWinOverCapabilities() {
        assertEquals(BackgroundEffectTier.Disabled, resolve(true, android30, active = false).tier)
        assertEquals(BackgroundEffectTier.NotVisible, resolve(true, full, visible = false).tier)
    }

    @Test
    fun liquidGlassDegradations() {
        resolve(true, full, shape = false).let {
            assertEquals(BackgroundEffectTier.Reduced, it.tier)
            assertEquals(BackgroundEffectFallbackReason.UnsupportedShape, it.reason)
        }
        resolve(true, full, shaderFailed = true).let {
            assertEquals(BackgroundEffectTier.Reduced, it.tier)
            assertEquals(BackgroundEffectFallbackReason.ShaderFailure, it.reason)
        }
        // Blur is unaffected by liquid-only conditions.
        assertEquals(BackgroundEffectTier.Full, resolve(false, full, shape = false, shaderFailed = true).tier)
    }
}
