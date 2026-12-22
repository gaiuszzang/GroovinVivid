package io.groovin.vivid.sample

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.groovin.vivid.BackgroundEffectStatus
import io.groovin.vivid.BackgroundSource
import io.groovin.vivid.BlurProgression
import io.groovin.vivid.backgroundBlur
import io.groovin.vivid.backgroundLiquidGlass

/** How a floating surface (app bar, tab bar, dialog) is rendered. */
@Immutable
internal sealed interface SurfaceStyle {
    data class Blur(
        val radius: Dp,
        val tint: Color,
        val saturation: Float = 1f,
        val noise: Float = 0f,
    ) : SurfaceStyle

    data class Liquid(
        val blurRadius: Dp,
        val refraction: Dp,
        val edgeWidth: Dp,
        val highlight: Float,
        val dispersion: Float,
        val tint: Color,
        val saturation: Float = 1f,
    ) : SurfaceStyle
}

/** Full-width progressive blur at the top and bottom edges of the screen. */
@Immutable
internal data class EdgeStyle(
    val radius: Dp,
    val tint: Color,
    val saturation: Float,
    val noise: Float = 0f,
)

@Immutable
internal data class GalleryStyle(
    val name: String,
    val description: String,
    val surface: SurfaceStyle,
    val edges: EdgeStyle?,
    val content: Color,
    val secondaryContent: Color,
    val page: Color,
    val scrim: Color,
) {
    /** Dark page: the host should use light system bar icons. */
    val isDark: Boolean get() = 0.2126f * page.red + 0.7152f * page.green + 0.0722f * page.blue < 0.5f
}

internal val GalleryStyles: List<GalleryStyle> = listOf(
    GalleryStyle(
        name = "Frosted",
        description = "Light blur, richer colors, fine grain",
        surface = SurfaceStyle.Blur(radius = 20.dp, tint = Color.White.copy(alpha = 0.45f), saturation = 1.5f, noise = 0.12f),
        edges = null,
        content = Color(0xFF16161A),
        secondaryContent = Color(0xFF16161A).copy(alpha = 0.55f),
        page = Color(0xFFF4F4F6),
        scrim = Color.Black.copy(alpha = 0.15f),
    ),
    GalleryStyle(
        name = "Liquid Glass",
        description = "Refracting edges with a soft highlight",
        surface = SurfaceStyle.Liquid(
            blurRadius = 4.dp, refraction = 12.dp, edgeWidth = 18.dp, highlight = 0.55f,
            dispersion = 0.25f, tint = Color.White.copy(alpha = 0.3f), saturation = 1.3f,
        ),
        edges = null,
        content = Color(0xFF16161A),
        secondaryContent = Color(0xFF16161A).copy(alpha = 0.55f),
        page = Color(0xFFF4F4F6),
        scrim = Color.Black.copy(alpha = 0.15f),
    ),
    GalleryStyle(
        name = "Prism",
        description = "Clear glass with strong color dispersion",
        surface = SurfaceStyle.Liquid(
            blurRadius = 0.dp, refraction = 18.dp, edgeWidth = 26.dp, highlight = 0.8f,
            dispersion = 0.8f, tint = Color.Black.copy(alpha = 0.18f),
        ),
        edges = null,
        content = Color.White,
        secondaryContent = Color.White.copy(alpha = 0.7f),
        page = Color(0xFF0E0E10),
        scrim = Color.Black.copy(alpha = 0.3f),
    ),
    GalleryStyle(
        name = "Dark Material",
        description = "Deep blur with progressive top and bottom edges",
        surface = SurfaceStyle.Blur(radius = 24.dp, tint = Color.Black.copy(alpha = 0.45f), saturation = 1.8f, noise = 0.15f),
        edges = EdgeStyle(radius = 20.dp, tint = Color.Black.copy(alpha = 0.35f), saturation = 1.6f, noise = 0.1f),
        content = Color.White,
        secondaryContent = Color.White.copy(alpha = 0.65f),
        page = Color(0xFF0E0E10),
        scrim = Color.Black.copy(alpha = 0.35f),
    ),
    GalleryStyle(
        name = "Soft Edges",
        description = "Light progressive blur fading into the content",
        surface = SurfaceStyle.Blur(radius = 12.dp, tint = Color.White.copy(alpha = 0.55f), saturation = 1.3f),
        edges = EdgeStyle(radius = 24.dp, tint = Color.White.copy(alpha = 0.5f), saturation = 1.4f),
        content = Color(0xFF16161A),
        secondaryContent = Color(0xFF16161A).copy(alpha = 0.55f),
        page = Color(0xFFF4F4F6),
        scrim = Color.Black.copy(alpha = 0.15f),
    ),
    GalleryStyle(
        name = "Monochrome",
        description = "Grayscale blur with visible grain",
        surface = SurfaceStyle.Blur(radius = 18.dp, tint = Color.White.copy(alpha = 0.35f), saturation = 0f, noise = 0.3f),
        edges = null,
        content = Color(0xFF16161A),
        secondaryContent = Color(0xFF16161A).copy(alpha = 0.55f),
        page = Color(0xFFF4F4F6),
        scrim = Color.Black.copy(alpha = 0.15f),
    ),
)

/** Applies a [SurfaceStyle] as a Vivid background effect. */
internal fun Modifier.vividSurface(
    style: SurfaceStyle,
    shape: Shape,
    source: BackgroundSource? = null,
    onStatusChanged: ((BackgroundEffectStatus) -> Unit)? = null,
): Modifier = when (style) {
    is SurfaceStyle.Blur -> backgroundBlur(
        radius = style.radius,
        shape = shape,
        tint = style.tint,
        saturation = style.saturation,
        noise = style.noise,
        source = source,
        onStatusChanged = onStatusChanged,
    )
    is SurfaceStyle.Liquid -> backgroundLiquidGlass(
        shape = shape,
        blurRadius = style.blurRadius,
        refraction = style.refraction,
        edgeWidth = style.edgeWidth,
        highlight = style.highlight,
        dispersion = style.dispersion,
        saturation = style.saturation,
        tint = style.tint,
        source = source,
        onStatusChanged = onStatusChanged,
    )
}

/** Progressive blur for a screen edge: fully applied at the screen edge, clear towards the content. */
internal fun Modifier.vividEdge(style: EdgeStyle, top: Boolean): Modifier = backgroundBlur(
    radius = style.radius,
    tint = style.tint,
    saturation = style.saturation,
    noise = style.noise,
    progressive = if (top) BlurProgression.vertical(1f, 0f) else BlurProgression.vertical(0f, 1f),
)
