package me.rerere.rikkahub.ui.components.liquid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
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
import kotlin.math.abs
import androidx.compose.foundation.isSystemInDarkTheme

@Composable
fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    switchHeight: Dp = 28.dp,
    checkedState: (() -> Boolean)? = null,
    contentBackdrop: Backdrop? = null,
) {
    val s = switchHeight / 28.dp
    val isDark = isSystemInDarkTheme()
    val accentColor = MaterialTheme.colorScheme.primary
    val trackColor =
        if (!isDark) Color(0xFF787878).copy(0.2f)
        else Color(0xFF787880).copy(0.36f)
    val backgroundColor =
        if (!isDark) MaterialTheme.colorScheme.surfaceContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh

    val trackWidth = 64f * s
    val thumbWidth = 40f * s
    val thumbHeight = 24f * s
    val edgePadding = 2f * s
    val dragWidth = 20f * s
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr

    val interactive = onCheckedChange != null
    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val currentCheckedState by rememberUpdatedState(checkedState)
    val animationScope = rememberCoroutineScope()
    val touchSlop = LocalViewConfiguration.current.touchSlop
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var fraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    fun readActualChecked(): Boolean = currentCheckedState?.invoke() ?: currentChecked
    val dampedDragAnimation = remember(animationScope) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = fraction,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.5f,
            onDragStarted = {},
            onDragStopped = {
                val horizontal = abs(dragX) >= touchSlop
                val verticalSwipe = abs(dragY) >= touchSlop * 2f && abs(dragY) > abs(dragX) * 1.5f
                when {
                    horizontal -> {
                        fraction = if (targetValue >= 0.5f) 1f else 0f
                        currentOnCheckedChange?.invoke(fraction == 1f)
                    }
                    verticalSwipe -> {
                        fraction = if (readActualChecked()) 1f else 0f
                    }
                    else -> {
                        fraction = if (readActualChecked()) 0f else 1f
                        currentOnCheckedChange?.invoke(fraction == 1f)
                    }
                }
                dragX = 0f
                dragY = 0f
            },
            onDragCancelled = {
                dragX = 0f
                dragY = 0f
                fraction = if (readActualChecked()) 1f else 0f
            },
            onDrag = { _, dragAmount ->
                dragX += dragAmount.x
                dragY += dragAmount.y
                val delta = dragAmount.x / with(density) { dragWidth.dp.toPx() }
                fraction = if (isLtr) {
                    (fraction + delta).fastCoerceIn(0f, 1f)
                } else {
                    (fraction - delta).fastCoerceIn(0f, 1f)
                }
            },
            exclusiveDrag = true
        )
    }
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { fraction }
            .collectLatest { dampedDragAnimation.updateValue(it) }
    }
    LaunchedEffect(checkedState) {
        snapshotFlow { currentCheckedState?.invoke() ?: currentChecked }
            .collectLatest { isChecked ->
                val target = if (isChecked) 1f else 0f
                if (target != fraction) {
                    fraction = target
                    dampedDragAnimation.animateToValue(target)
                }
            }
    }

    val trackBackdrop = rememberLayerBackdrop()
    val backgroundBackdrop = rememberCanvasBackdrop { drawRect(backgroundColor) }
    val trackScaleBackdrop = rememberBackdrop(trackBackdrop) { drawBackdrop ->
        val progress = dampedDragAnimation.pressProgress
        val scaleX = lerp(2f / 3f, 0.75f, progress)
        val scaleY = lerp(0f, 0.75f, progress)
        scale(scaleX, scaleY) {
            drawBackdrop()
        }
    }
    val thumbBackdrop = if (contentBackdrop != null) {
        rememberCombinedBackdrop(contentBackdrop, trackScaleBackdrop)
    } else {
        rememberCombinedBackdrop(backgroundBackdrop, trackScaleBackdrop)
    }

    Box(
        modifier
            .semantics { role = Role.Switch }
            .then(if (interactive) dampedDragAnimation.modifier else Modifier),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .layerBackdrop(trackBackdrop)
                .clip(Capsule)
                .drawBehind {
                    drawRect(lerp(trackColor, accentColor, dampedDragAnimation.value))
                }
                .size(trackWidth.dp, switchHeight)
        )

        Box(
            Modifier
                .graphicsLayer {
                    val fraction = dampedDragAnimation.value
                    translationX =
                        if (isLtr) lerp(edgePadding, edgePadding + dragWidth, fraction).dp.toPx()
                        else lerp(-edgePadding, -(edgePadding + dragWidth), fraction).dp.toPx()
                }
                .drawBackdrop(
                    backdrop = thumbBackdrop,
                    shape = { Capsule },
                    effects = {
                        downsampleScale = 1f
                        val progress = dampedDragAnimation.pressProgress
                        blur((8f * s).dp.toPx() * (1f - progress) * glassBlurScale)
                        lens(
                            (5f * s).dp.toPx() * progress,
                            (10f * s).dp.toPx() * progress,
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
                            radius = (4f * s).dp,
                            color = Color.Black.copy(alpha = 0.05f)
                        )
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = (4f * s).dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 50f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(Color.White.copy(alpha = 1f - progress))
                    }
                )
                .size(thumbWidth.dp, thumbHeight.dp)
        )
    }
}

@Composable
fun YosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    switchHeight: Dp = 28.dp,
    checkedState: (() -> Boolean)? = null,
    contentBackdrop: Backdrop? = null,
    enabled: Boolean = true,
) {
    LiquidSwitch(
        checked = checked,
        onCheckedChange = if (enabled) onCheckedChange else null,
        modifier = modifier,
        switchHeight = switchHeight,
        checkedState = checkedState,
        contentBackdrop = contentBackdrop
    )
}
