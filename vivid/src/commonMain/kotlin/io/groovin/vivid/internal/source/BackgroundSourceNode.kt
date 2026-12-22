package io.groovin.vivid.internal.source

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import io.groovin.vivid.BackgroundSource
import io.groovin.vivid.internal.platform.platformUsesBackgroundSource

internal data class BackgroundSourceElement(val source: BackgroundSource) :
    ModifierNodeElement<BackgroundSourceNode>() {
    override fun create(): BackgroundSourceNode = BackgroundSourceNode(source)

    override fun update(node: BackgroundSourceNode) {
        node.updateSource(source)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "backgroundSource"
    }
}

/**
 * Records its content into the source layer and draws that layer, so effects can replay it.
 * On platforms that never use a source (Android) it only draws its content.
 */
internal class BackgroundSourceNode(
    private var source: BackgroundSource,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {

    fun updateSource(newSource: BackgroundSource) {
        if (newSource === source) return
        clear()
        source = newSource
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        if (platformUsesBackgroundSource) source.coordinates = coordinates
    }

    override fun ContentDrawScope.draw() {
        if (!platformUsesBackgroundSource) {
            drawContent()
            return
        }
        val layer = source.layer ?: requireGraphicsContext().createGraphicsLayer().also { source.layer = it }
        source.isRecording = true
        try {
            layer.record { this@draw.drawContent() }
        } finally {
            source.isRecording = false
        }
        drawLayer(layer)
    }

    override fun onDetach() {
        clear()
    }

    private fun clear() {
        source.layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        source.layer = null
        source.coordinates = null
        source.isRecording = false
    }
}
