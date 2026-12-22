package io.groovin.vivid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import io.groovin.vivid.internal.source.BackgroundSourceElement

/**
 * An explicitly declared backdrop for [backgroundBlur] / [backgroundLiquidGlass].
 *
 * **Most screens do not need this.** By default effects use whatever is drawn behind them. On iOS,
 * Desktop and Web that default stops working while an ancestor has `alpha < 1` (for example during
 * a fade animation). Mark the backdrop with [Modifier.backgroundSource] and pass the same source to
 * the effect to keep it working there. On Android a source is ignored.
 *
 * With a source, the effect input is only what the source draws; siblings drawn between the source
 * and the effect are not included.
 *
 * Limitations:
 * - An effect placed inside its own source ignores the source (a warning is logged once).
 * - Until the source has been drawn (first frame) or after it leaves the composition, the effect
 *   uses the default backdrop instead. This is not reported through `onStatusChanged`.
 * - Only translation between the source and the effect is supported. If the effect is rotated or
 *   scaled relative to the source, the backdrop will be misaligned.
 * - Parts of the effect outside the source read transparent pixels.
 *
 * This is a workaround for a current Skia/skiko limitation and is planned to be deprecated once
 * that is fixed.
 */
@Stable
public class BackgroundSource internal constructor() {
    internal var layer: GraphicsLayer? = null
    internal var coordinates: LayoutCoordinates? = null

    /** True while the source records its content; effects drawn now are inside the source. */
    internal var isRecording: Boolean = false
}

/** Creates and remembers a [BackgroundSource]. */
@Composable
public fun rememberBackgroundSource(): BackgroundSource = remember { BackgroundSource() }

/** Marks this element's drawing as the backdrop provided by [source]. */
@Stable
public fun Modifier.backgroundSource(source: BackgroundSource): Modifier =
    this then BackgroundSourceElement(source)
