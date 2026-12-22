package io.groovin.vivid.internal.effect

/** One float uniform (1–4 components). Value equality so unchanged stages are reused. */
internal data class StageUniform(val name: String, val values: List<Float>)

/**
 * A runtime shader applied after the blur: `stage(content = blur(backdrop))`.
 * Both backends snapshot uniforms when an effect is created, so a change means a new effect.
 * Input coordinates are surface-local on every path.
 */
internal data class RuntimeStage(val shader: String, val uniforms: List<StageUniform>)

internal fun uniform(name: String, vararg values: Float) = StageUniform(name, values.toList())
