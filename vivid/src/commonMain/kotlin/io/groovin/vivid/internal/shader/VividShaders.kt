package io.groovin.vivid.internal.shader

/**
 * Shader sources shared by Android (AGSL) and skiko (SkSL). Portability rules (docs/06 §4):
 * - entry point `half4 main(float2 coord)`, input via `uniform shader` + `.eval()`
 * - coordinates and distances in `float`, colors in `half`
 * - no `#version`, extensions, platform-only intrinsics or uniform arrays
 *
 * Input coordinates are surface-local (origin at the surface's top-left) on every path.
 * Colors are premultiplied; every adjustment keeps `rgb <= a`.
 */
internal object VividShaders {
    /** Name of the child shader that receives the (optionally blurred) backdrop. */
    const val CONTENT: String = "content"

    // Uniform names, shared by the sources and the code that sets them.
    const val U_SIZE: String = "size"
    const val U_RADIUS: String = "radius"
    const val U_REFRACTION: String = "refraction"
    const val U_EDGE_WIDTH: String = "edgeWidth"
    const val U_HIGHLIGHT: String = "highlight"
    const val U_DISPERSION: String = "dispersion"
    const val U_SATURATION: String = "saturation"
    const val U_NOISE: String = "noise"
    const val U_MASK_START: String = "maskStart"
    const val U_MASK_END: String = "maskEnd"
    const val U_MASK_INTENSITY: String = "maskIntensity"

    /** Saturation (Rec. 709 luma) and grain, shared by both effects. */
    private const val MATERIAL_FUNCTIONS: String = """
half3 vividSaturate(half3 rgb, float amount) {
    half luma = dot(rgb, half3(0.2126, 0.7152, 0.0722));
    return mix(half3(luma, luma, luma), rgb, half(amount));
}

half4 vividMaterial(half4 color, float2 coord, float saturation, float noise) {
    color.rgb = vividSaturate(color.rgb, saturation);
    if (noise > 0.0) {
        float grain = fract(sin(dot(floor(coord), float2(12.9898, 78.233))) * 43758.5453) - 0.5;
        color.rgb = color.rgb + half(grain * noise * 0.2) * color.a;
    }
    color.rgb = clamp(color.rgb, half3(0.0, 0.0, 0.0), half3(color.a, color.a, color.a));
    return color;
}
"""

    /**
     * Blur finishing stage: saturation, grain and a linear intensity mask (progressive blur).
     * The mask scales the whole output, so the sharp content already drawn behind shows through.
     * `maskIntensity = (1, 1)` disables the mask.
     */
    const val BLUR_MATERIAL: String = """
uniform shader $CONTENT;
uniform float $U_SATURATION;
uniform float $U_NOISE;
uniform float2 $U_MASK_START;
uniform float2 $U_MASK_END;
uniform float2 $U_MASK_INTENSITY;
$MATERIAL_FUNCTIONS
half4 main(float2 coord) {
    half4 color = vividMaterial($CONTENT.eval(coord), coord, $U_SATURATION, $U_NOISE);
    float2 axis = $U_MASK_END - $U_MASK_START;
    float t = clamp(dot(coord - $U_MASK_START, axis) / max(dot(axis, axis), 0.0001), 0.0, 1.0);
    return color * half(mix($U_MASK_INTENSITY.x, $U_MASK_INTENSITY.y, t));
}
"""

    /**
     * Liquid glass optics (docs/03 §4): a 2D screen-space approximation, not a physical simulation.
     *
     * - Geometry: signed distance to a rounded rectangle (`d < 0` inside), standard formulation.
     * - Refraction: inside a band of `edgeWidth` from the edge, the sample position moves towards the
     *   center by `refraction * edge²`. Sampling inwards keeps every sample inside the surface, so no
     *   extra input margin is needed and the edge looks magnified like a convex lens.
     * - Dispersion: red and blue are displaced by `1 ± dispersion` times the green displacement.
     * - Highlight: a fixed top-left light; the rim brightens where the edge normal faces it, and
     *   weaker on the opposite side. Mixed towards white in premultiplied space (alpha preserved).
     */
    const val LIQUID_GLASS: String = """
uniform shader $CONTENT;
uniform float2 $U_SIZE;
uniform float $U_RADIUS;
uniform float $U_REFRACTION;
uniform float $U_EDGE_WIDTH;
uniform float $U_HIGHLIGHT;
uniform float $U_DISPERSION;
uniform float $U_SATURATION;
uniform float $U_NOISE;
$MATERIAL_FUNCTIONS
float roundedRectSdf(float2 p, float2 b, float r) {
    float2 q = abs(p) - (b - float2(r, r));
    return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 coord) {
    float2 halfSize = $U_SIZE * 0.5;
    float2 p = coord - halfSize;
    float d = roundedRectSdf(p, halfSize, $U_RADIUS);
    if (d > 0.0) {
        return $CONTENT.eval(coord);
    }
    float edge = 1.0 - smoothstep(0.0, max($U_EDGE_WIDTH, 0.001), -d);

    float2 grad = float2(
        roundedRectSdf(p + float2(0.5, 0.0), halfSize, $U_RADIUS) - roundedRectSdf(p - float2(0.5, 0.0), halfSize, $U_RADIUS),
        roundedRectSdf(p + float2(0.0, 0.5), halfSize, $U_RADIUS) - roundedRectSdf(p - float2(0.0, 0.5), halfSize, $U_RADIUS)
    );
    float gradLength = length(grad);
    float2 normal = gradLength > 0.0001 ? grad / gradLength : float2(0.0, 0.0);
    float2 offset = normal * ($U_REFRACTION * edge * edge);

    half4 color = $CONTENT.eval(coord - offset);
    if ($U_DISPERSION > 0.0) {
        half4 red = $CONTENT.eval(coord - offset * (1.0 + $U_DISPERSION));
        half4 blue = $CONTENT.eval(coord - offset * (1.0 - $U_DISPERSION));
        color = half4(min(red.r, color.a), color.g, min(blue.b, color.a), color.a);
    }
    color = vividMaterial(color, coord, $U_SATURATION, $U_NOISE);

    float facing = dot(normal, float2(-0.70710678, -0.70710678));
    float rim = $U_HIGHLIGHT * edge * edge * edge * (max(facing, 0.0) + 0.4 * max(-facing, 0.0));
    half amount = half(clamp(rim, 0.0, 1.0));
    color.rgb = color.rgb + (half3(color.a, color.a, color.a) - color.rgb) * amount;
    return color;
}
"""
}
