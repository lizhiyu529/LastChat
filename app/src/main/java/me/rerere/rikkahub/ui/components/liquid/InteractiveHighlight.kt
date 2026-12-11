package me.rerere.rikkahub.ui.components.liquid

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastFirstOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class InteractiveHighlight(
    private val animationScope: CoroutineScope,
    private val position: (Size, Offset) -> Offset = { _, offset -> offset },
    private val onTap: () -> Unit = {},
    private val radiusScale: () -> Float = { 1f },
    private val radiusBaseDp: Dp? = null,
    private val lightPeakAlpha: () -> Float = { 0.15f },
    private val isDarkMode: Boolean = false,
) {
    private val press = Animatable(0f, 0.001f)
    private val location = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)
    private var start = Offset.Zero
    private var dragDistance = 0f

    val pressProgress: Float get() = press.value
    val offset: Offset get() = location.value - start

    fun externalDragStart(position: Offset) {
        start = position
        animationScope.launch {
            launch { press.animateTo(1f, spring(0.5f, 300f, 0.001f)) }
            launch { location.snapTo(start) }
        }
    }

    fun externalDragMove(position: Offset) {
        animationScope.launch { location.snapTo(position) }
    }

    fun externalDragEnd() {
        animationScope.launch {
            launch { press.animateTo(0f, spring(0.5f, 300f, 0.001f)) }
            launch { location.animateTo(start, spring(0.5f, 300f, Offset.VisibilityThreshold)) }
        }
    }

    private var shader: RuntimeShader? = null

    private fun obtainShader(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return shader ?: RuntimeShader(
            """
uniform float2 size;
layout(color) uniform half4 color;
uniform float radius;
uniform float2 position;

half4 main(float2 coord) {
    float dist = distance(coord, position);
    float intensity = smoothstep(radius, radius * 0.5, dist);
    return color * intensity;
}"""
        ).also { shader = it }
    }

    val modifier = Modifier.drawWithContent {
        val progress = press.value
        if (progress > 0f) {
            val center = position(size, location.value)
            val peak = (if (isDarkMode) 0.15f else lightPeakAlpha()) * progress
            val radiusBase = radiusBaseDp
            val radius = (if (radiusBase != null) minOf(size.minDimension, radiusBase.toPx())
            else size.minDimension) * 1.5f * radiusScale()
            val haloCenter = Offset(
                center.x.fastCoerceIn(0f, size.width),
                center.y.fastCoerceIn(0f, size.height)
            )
            val activeShader = obtainShader()
            if (activeShader != null) {
                drawRect(
                    Color.White.copy(0.08f * progress),
                    blendMode = BlendMode.Plus
                )
                activeShader.apply {
                    setFloatUniform("size", size.width, size.height)
                    setColorUniform("color", Color.White.copy(peak).toArgb())
                    setFloatUniform("radius", radius)
                    setFloatUniform("position", haloCenter.x, haloCenter.y)
                }
                drawRect(
                    ShaderBrush(activeShader),
                    blendMode = BlendMode.Plus
                )
            } else {
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color.White.copy(peak), Color.Transparent),
                        center = haloCenter,
                        radius = radius
                    ),
                    radius = radius,
                    center = haloCenter,
                    blendMode = BlendMode.Plus
                )
            }
        }
        drawContent()
    }
    private fun releasePress() {
        animationScope.launch {
            launch { press.animateTo(0f, spring(0.5f, 300f, 0.001f)) }
            launch { location.animateTo(start, spring(0.5f, 300f, Offset.VisibilityThreshold)) }
        }
    }

    val gestureModifier = Modifier.pointerInput(this) {
        try {
            inspectDragGestures(
                onDragStart = { down ->
                    start = down.position
                    dragDistance = 0f
                    animationScope.launch {
                        launch { press.animateTo(1f, spring(0.5f, 300f, 0.001f)) }
                        launch { location.snapTo(start) }
                    }
                },
                onDragEnd = {
                    releasePress()
                    if (dragDistance < viewConfiguration.touchSlop) {
                        onTap()
                    }
                },
                onDragCancel = {
                    releasePress()
                }
            ) { change, _ ->
                dragDistance += change.positionChange().getDistance()
                animationScope.launch { location.snapTo(change.position) }
            }
        } finally {
            releasePress()
        }
    }

    val claimingGestureModifier: Modifier = Modifier.pointerInput(this) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            start = down.position
            dragDistance = 0f
            animationScope.launch {
                launch { press.animateTo(1f, spring(0.5f, 300f, 0.001f)) }
                launch { location.snapTo(start) }
            }

            var pointer = down.id
            var claimed = false
            var total = 0f
            var released = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.fastFirstOrNull { it.id == pointer }
                if (change == null) break
                if (change.changedToUpIgnoreConsumed()) {
                    released = true
                    break
                }
                val delta = change.positionChange()
                val distance = delta.getDistance()
                total += distance
                dragDistance += distance
                if (!claimed) {
                    if (total <= viewConfiguration.touchSlop) continue
                    claimed = true
                }
                change.consume()
                animationScope.launch { location.snapTo(change.position) }
            }

            animationScope.launch {
                launch { press.animateTo(0f, spring(0.5f, 300f, 0.001f)) }
                launch { location.animateTo(start, spring(0.5f, 300f, Offset.VisibilityThreshold)) }
            }
            if (released && !claimed) {
                onTap()
            }
        }
    }

    val pressOnlyModifier: Modifier =
        Modifier.pointerInput(this) {
            awaitEachGesture {
                val down = awaitFirstDown()
                start = down.position
                animationScope.launch {
                    location.snapTo(down.position)
                    press.animateTo(1f, spring(0.5f, 300f, 0.001f))
                }
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                } while (event.changes.any { it.pressed })
                animationScope.launch {
                    press.animateTo(0f, spring(0.5f, 300f, 0.001f))
                }
            }
        }
}
