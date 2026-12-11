package me.rerere.rikkahub.ui.components.liquid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.isSystemInDarkTheme

@Composable
fun LiquidSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    visibilityThreshold: Float = 0.001f
) {
    val isLightTheme = !isSystemInDarkTheme()
    val accentColor = MaterialTheme.colorScheme.primary
    val trackColor =
        if (isLightTheme) Color(0xFF787878).copy(0.2f)
        else Color(0xFF787880).copy(0.36f)

    val trackBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .testTag("liquid_slider"),
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = constraints.maxWidth
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val currentTrackWidth by rememberUpdatedState(trackWidth)
        val currentValueRange by rememberUpdatedState(valueRange)
        val currentValue by rememberUpdatedState(value)
        val currentOnValueChange by rememberUpdatedState(onValueChange)
        var didDrag by remember { mutableStateOf(false) }
        var isInteracting by remember { mutableStateOf(false) }
        var downX by remember { mutableFloatStateOf(0f) }
        var dragTargetValue by remember { mutableFloatStateOf(currentValue().coerceIn(valueRange)) }

        fun xToValue(x: Float): Float {
            val safeWidth = currentTrackWidth.coerceAtLeast(1)
            val range = currentValueRange
            val p = (x / safeWidth).coerceIn(0f, 1f)
            val span = range.endInclusive - range.start
            return (if (isLtr) range.start + span * p else range.endInclusive - span * p)
                .coerceIn(range)
        }

        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = currentValue(),
                valueRange = valueRange,
                visibilityThreshold = visibilityThreshold,
                initialScale = 1f,
                pressedScale = 1.5f,
                onDragStarted = { position ->
                    isInteracting = true
                    didDrag = false
                    downX = position.x
                    dragTargetValue = targetValue
                },
                onDragStopped = {
                    val next = if (didDrag) dragTargetValue else xToValue(downX)
                    if (!didDrag) {
                        updateValue(next)
                    }
                    currentOnValueChange(next)
                    didDrag = false
                    isInteracting = false
                    val externalValue = currentValue().coerceIn(currentValueRange)
                    if (targetValue != externalValue || dragTargetValue != externalValue) {
                        dragTargetValue = externalValue
                        updateValue(externalValue)
                    }
                },
                onDragCancelled = {
                    if (didDrag) {
                        currentOnValueChange(dragTargetValue)
                    }
                    didDrag = false
                    isInteracting = false
                    val externalValue = currentValue().coerceIn(currentValueRange)
                    if (targetValue != externalValue || dragTargetValue != externalValue) {
                        dragTargetValue = externalValue
                        updateValue(externalValue)
                    }
                },
                onDrag = { _, dragAmount ->
                    if (!didDrag) {
                        didDrag = dragAmount.x != 0f
                    }
                    val safeWidth = currentTrackWidth.coerceAtLeast(1)
                    val range = currentValueRange
                    val delta = (range.endInclusive - range.start) * (dragAmount.x / safeWidth)
                    val next = (if (isLtr) dragTargetValue + delta else dragTargetValue - delta).coerceIn(range)
                    dragTargetValue = next
                    dragTo(next)
                    currentOnValueChange(next)
                },
                horizontalClaim = true
            )
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentValue() }
                .collectLatest { v ->
                    if (!isInteracting && dampedDragAnimation.targetValue != v) {
                        dragTargetValue = v
                        dampedDragAnimation.updateValue(v)
                    }
                }
        }

        Box(
            Modifier.layerBackdrop(trackBackdrop),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .clip(Capsule)
                    .background(trackColor)
                    .height(6f.dp)
                    .fillMaxWidth()
            )

            Box(
                Modifier
                    .clip(Capsule)
                    .background(accentColor)
                    .height(6f.dp)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val width = (constraints.maxWidth * dampedDragAnimation.progress).fastRoundToInt()
                        layout(width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .then(dampedDragAnimation.modifier)
        )

        Box(
            Modifier
                .graphicsLayer {
                    val width = trackWidth
                    translationX = if (width <= 0) {
                        0f
                    } else {
                        (-size.width / 2f + width * dampedDragAnimation.progress)
                            .fastCoerceIn(-size.width / 4f, width - size.width * 3f / 4f) * if (isLtr) 1f else -1f
                    }
                }
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(
                        backdrop,
                        rememberBackdrop(trackBackdrop) { drawBackdrop ->
                            val progress = dampedDragAnimation.pressProgress
                            val scaleX = lerp(2f / 3f, 1f, progress)
                            val scaleY = lerp(0f, 1f, progress)
                            scale(scaleX, scaleY) {
                                drawBackdrop()
                            }
                        }
                    ),
                    shape = { Capsule },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        blur(8f.dp.toPx() * (1f - progress))
                        lens(
                            10f.dp.toPx() * progress,
                            14f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Ambient.copy(
                            width = Highlight.Ambient.width / 1.5f,
                            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                            alpha = progress
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 4f.dp,
                            color = Color.Black.copy(alpha = 0.05f)
                        )
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 4f.dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(Color.White.copy(alpha = 1f - progress))
                    }
                )
                .size(40f.dp, 24f.dp)
        )
    }
}

@Composable
fun YosSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    contentBackdrop: Backdrop? = null,
    steps: Int = 0,
    origin: Float? = null,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val cardColor = MaterialTheme.colorScheme.onSecondary
    val backdrop = contentBackdrop ?: rememberCanvasBackdrop {
        drawRect(cardColor.copy(alpha = 0.08f))
    }
    LiquidSlider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        backdrop = backdrop,
        modifier = modifier,
    )
    if (onValueChangeFinished != null) {
        LaunchedEffect(value()) { }
    }
}
