package io.groovin.vivid

import androidx.compose.runtime.Immutable

/** What a background effect is actually rendering. Reported on transitions only. */
@Immutable
public class BackgroundEffectStatus internal constructor(
    public val tier: BackgroundEffectTier,
    /** Why the effect is not at [BackgroundEffectTier.Full], when known. */
    public val reason: BackgroundEffectFallbackReason?,
) {
    override fun equals(other: Any?): Boolean =
        other is BackgroundEffectStatus && other.tier == tier && other.reason == reason

    override fun hashCode(): Int = 31 * tier.hashCode() + (reason?.hashCode() ?: 0)

    override fun toString(): String = "BackgroundEffectStatus(tier=$tier, reason=$reason)"
}

@Immutable
public class BackgroundEffectTier private constructor(private val name: String) {
    override fun toString(): String = name

    public companion object {
        /** The requested effect is rendered completely. */
        public val Full: BackgroundEffectTier = BackgroundEffectTier("Full")

        /** Liquid glass without refraction: blur + tint + rim. */
        public val Reduced: BackgroundEffectTier = BackgroundEffectTier("Reduced")

        /** No backdrop processing: tint (and rim for liquid glass) only. */
        public val Fallback: BackgroundEffectTier = BackgroundEffectTier("Fallback")

        /** `enabled = false`. Only content is drawn. */
        public val Disabled: BackgroundEffectTier = BackgroundEffectTier("Disabled")

        /** Zero size; effect work is skipped. */
        public val NotVisible: BackgroundEffectTier = BackgroundEffectTier("NotVisible")
    }
}

@Immutable
public class BackgroundEffectFallbackReason private constructor(private val name: String) {
    override fun toString(): String = name

    public companion object {
        /** The platform version lacks the needed graphics API (Android < 12 for blur, < 13 for refraction). */
        public val UnsupportedApi: BackgroundEffectFallbackReason = BackgroundEffectFallbackReason("UnsupportedApi")

        /** Drawing into a non hardware-accelerated canvas. */
        public val SoftwareCanvas: BackgroundEffectFallbackReason = BackgroundEffectFallbackReason("SoftwareCanvas")

        /** The shape has no exact distance field, so refraction is skipped. */
        public val UnsupportedShape: BackgroundEffectFallbackReason = BackgroundEffectFallbackReason("UnsupportedShape")

        /** The optics shader failed to compile or instantiate. */
        public val ShaderFailure: BackgroundEffectFallbackReason = BackgroundEffectFallbackReason("ShaderFailure")
    }
}
