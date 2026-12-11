package me.rerere.rikkahub.ui.components.liquid

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

internal const val GlassDragScaleMaxDp = 4f

internal fun GraphicsLayerScope.applyGlassDragScale(
    pressProgress: Float,
    offset: Offset,
) {
    val progress = pressProgress.coerceIn(0f, 1f)
    if (progress <= 0f && offset == Offset.Zero) return

    val maxDpPx = GlassDragScaleMaxDp.dp.toPx()
    val controlHeight = size.height.coerceAtLeast(1f)
    val width = size.width.coerceAtLeast(1f)
    val maxDimension = size.maxDimension.coerceAtLeast(1f)
    val maxOffset = size.minDimension.coerceAtLeast(1f)

    val baseScale = lerp(1f, 1f + maxDpPx / controlHeight, progress)
    val maxDragScale = maxDpPx / controlHeight
    val angle = atan2(offset.y, offset.x)

    translationX += maxOffset * tanh(0.05f * offset.x / maxOffset)
    translationY += maxOffset * tanh(0.05f * offset.y / maxOffset)

    val extraScaleX = maxDragScale * abs(cos(angle) * offset.x / maxDimension) *
        (width / controlHeight).fastCoerceAtMost(1f)
    val extraScaleY = maxDragScale * abs(sin(angle) * offset.y / maxDimension) *
        (controlHeight / width).fastCoerceAtMost(1f)

    scaleX *= (baseScale + extraScaleX)
    scaleY *= (baseScale + extraScaleY)
}
