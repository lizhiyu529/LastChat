package me.rerere.rikkahub.ui.components.liquid

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import androidx.compose.material3.MaterialTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

import me.rerere.rikkahub.ui.components.liquid.DampedDragAnimation
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

import com.kyant.shapes.Capsule
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign
import com.kyant.shapes.RoundedRectangularShape

private val NavContainerOnDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = {
    if (GlassProbe.current.navContainerSample) it()
}

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    onTabReselected: () -> Unit = {},
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    enableInteractiveHighlight: Boolean = true,
    solidCapsule: Boolean = false,
    containerGlassEnabled: Boolean = true,
    hiddenProducerEnabled: Boolean = true,
    tabGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    freezeSample: (() -> Boolean)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val isLightTheme = !isSystemInDarkTheme()
    val accentColor = MaterialTheme.colorScheme.primary
    val containerColor =
        if (isLightTheme) Color.White.copy(0.5f)
        else Color(0xFF1C1C1E).copy(0.5f)
    val solidCapsuleColor =
        if (isLightTheme) Color.White.copy(0.85f)
        else Color(0xFF1C1C1E).copy(0.55f)

    val containerOnDrawBackdrop = NavContainerOnDrawBackdrop
    val latestContainerTintProvider = rememberUpdatedState(containerTintProvider)

    val containerSurfaceDraw: DrawScope.() -> Unit = remember(containerColor) {
        {
            drawRect(containerColor)
            latestContainerTintProvider.value?.invoke()?.let { tint ->
                if (tint.alpha > 0.005f) drawRect(tint)
            }
        }
    }

    val solidCapsuleSurfaceDraw: DrawScope.() -> Unit = remember(solidCapsuleColor) {
        {
            drawRect(solidCapsuleColor)
            latestContainerTintProvider.value?.invoke()?.let { tint ->
                if (tint.alpha > 0.005f) drawRect(tint)
            }
        }
    }

    val containerHighlightOverlay = remember {
        Modifier.ios27GlassEdge(
            shape = { Capsule() },
            enabled = { GlassProbe.current.navContainerHighlight },
            drawSurfaceShading = true,
        )
    }

    val tabsBackdrop = rememberLayerBackdrop()
    val containerSurfaceBackdrop = rememberLayerBackdrop()
    val combinedTabBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val safeTabsCount = tabsCount.coerceAtLeast(1)
        val maxTabIndex = (safeTabsCount - 1).coerceAtLeast(0)
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / safeTabsCount
        }

        val latestMaxWidth = rememberUpdatedState(constraints.maxWidth.coerceAtLeast(1))
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / latestMaxWidth.value).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val latestSelectedTabIndex = rememberUpdatedState(selectedTabIndex)
        val latestOnTabSelected = rememberUpdatedState(onTabSelected)
        val latestOnTabReselected = rememberUpdatedState(onTabReselected)
        var currentIndex by remember {
            mutableIntStateOf(selectedTabIndex().fastCoerceIn(0, maxTabIndex))
        }
        val dampedDragAnimation = remember(animationScope, tabWidth, isLtr, safeTabsCount) {
            var dragOffsetX = 0f
            var offsetJob: Job? = null
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = latestSelectedTabIndex.value().toFloat().fastCoerceIn(0f, maxTabIndex.toFloat()),
                valueRange = 0f..maxTabIndex.toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 65f / 50f,
                onDragStarted = {
                    dragOffsetX = offsetAnimation.value
                },
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, maxTabIndex)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    dragOffsetX = 0f
                    offsetJob?.cancel()
                    offsetJob = animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 300f, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, maxTabIndex.toFloat())
                    )
                    dragOffsetX += dragAmount.x
                    val nextOffset = dragOffsetX
                    offsetJob?.cancel()
                    offsetJob = animationScope.launch {
                        offsetAnimation.snapTo(nextOffset)
                    }
                }
            )
        }
        val isPressingTabs by remember(dampedDragAnimation) {
            derivedStateOf { dampedDragAnimation.pressProgress > 0.001f }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { latestSelectedTabIndex.value() }
                .collectLatest { index ->
                    if (index in 0..maxTabIndex) {
                        currentIndex = index
                    }
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    val clamped = index.fastCoerceIn(0, maxTabIndex)
                    dampedDragAnimation.animateToValue(clamped.toFloat())
                    latestOnTabSelected.value(clamped)
                }
        }

        val interactiveHighlight = remember(animationScope, tabWidth, isLtr, safeTabsCount, dampedDragAnimation) {
            InteractiveHighlight(
                animationScope = animationScope,
                onTap = { latestOnTabReselected.value() },
                position = { size, offset ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        val glassScale = glassBlurScale
        val frostedScale = frostedBlurScale
        val containerCapsuleShape: () -> com.kyant.shapes.RoundedRectangularShape = remember { { Capsule() } }
        val containerHighlight: () -> Highlight? = remember { { null } }
        val solidEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(frostedScale) {
            { blur(12.dp.toPx() * frostedScale) }
        }
        val solidShadow: () -> Shadow? = remember { { Shadow.Default } }
        val noInnerShadow: () -> InnerShadow? = remember { { null } }
        val glassEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(glassScale) {
            {
                if (GlassProbe.current.navContainerEffects) {
                    vibrancy()
                    blur(4f.dp.toPx() * glassScale)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        lens(16f.dp.toPx(), 32f.dp.toPx())
                    }
                }
            }
        }
        val glassShadow: () -> Shadow? = remember {
            { if (GlassProbe.current.navContainerShadow) Shadow.Default else null }
        }
        val glassLayerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)? = remember(dampedDragAnimation) {
            if (!GlassProbe.current.navContainerLayer) null else {
                {
                    val progress = dampedDragAnimation.pressProgress
                    val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
        val containerFallbackDraw: DrawScope.() -> Unit = remember(containerSurfaceDraw) {
            { containerSurfaceDraw() }
        }
        val panelTranslationLayer: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = remember(density) {
            { translationX = panelOffset }
        }
        val latestIsPressingTabs = rememberUpdatedState(isPressingTabs)
        val latestContainerGlassEnabled = rememberUpdatedState(containerGlassEnabled)
        val hiddenProducerEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
            remember(dampedDragAnimation, glassScale) {
                {
                    if (latestIsPressingTabs.value || !latestContainerGlassEnabled.value) {
                        val progress = dampedDragAnimation.pressProgress
                        vibrancy()
                        blur(4f.dp.toPx() * glassScale)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            lens(
                                16f.dp.toPx() * progress,
                                32f.dp.toPx() * progress
                            )
                        }
                    }
                }
            }
        val pressDynamicHighlight: () -> Highlight? = remember(dampedDragAnimation) {
            {
                val progress = dampedDragAnimation.pressProgress
                if (progress <= 0.001f) null else Highlight.Default.copy(alpha = progress)
            }
        }
        val hiddenProducerSurfaceDraw: DrawScope.() -> Unit = remember(containerColor) {
            {
                if (latestIsPressingTabs.value || !latestContainerGlassEnabled.value) {
                    drawRect(containerColor)
                }
            }
        }
        val tabIndicatorEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
            remember(dampedDragAnimation) {
                {
                    val progress = dampedDragAnimation.pressProgress
                    lens(
                        10f.dp.toPx() * progress,
                        14f.dp.toPx() * progress,
                        chromaticAberration = true
                    )
                }
            }
        val tabIndicatorShadow: () -> Shadow? = remember(dampedDragAnimation) {
            {
                val progress = dampedDragAnimation.pressProgress
                if (progress <= 0.001f) null else Shadow(alpha = progress)
            }
        }
        val tabIndicatorInnerShadow: () -> InnerShadow? = remember(dampedDragAnimation) {
            {
                val progress = dampedDragAnimation.pressProgress
                if (progress <= 0.001f) null else InnerShadow(
                    radius = 8f.dp * progress,
                    alpha = progress
                )
            }
        }
        val tabIndicatorLayerBlock: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit =
            remember(dampedDragAnimation) {
                {
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                }
            }
        val tabIndicatorSurfaceDraw: DrawScope.() -> Unit =
            remember(dampedDragAnimation, isLightTheme) {
                {
                    val progress = dampedDragAnimation.pressProgress
                    drawRect(
                        if (isLightTheme) Color.Black.copy(0.1f)
                        else Color.White.copy(0.1f),
                        alpha = 1f - progress
                    )
                    drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    latestContainerTintProvider.value?.invoke()?.let { tint ->
                        if (tint.alpha > 0.005f) drawRect(tint)
                    }
                }
            }

        CompositionLocalProvider(
        ) {
            key(solidCapsule) {
                Row(
                    Modifier
                        .graphicsLayer(panelTranslationLayer)
                        .then(
                            if (solidCapsule) {
                                Modifier.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = containerCapsuleShape,
                                    effects = solidEffects,
                                    highlight = containerHighlight,
                                    shadow = solidShadow,
                                    innerShadow = noInnerShadow,
                                    onDrawSurface = solidCapsuleSurfaceDraw,
                                    freezeSample = freezeSample
                                )
                                    .then(containerHighlightOverlay)
                            }
                            else if (!containerGlassEnabled) {
                                Modifier.drawBehind(containerFallbackDraw)
                            } else {
                                Modifier.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = containerCapsuleShape,
                                    effects = glassEffects,
                                    highlight = containerHighlight,
                                    shadow = glassShadow,
                                    layerBlock = glassLayerBlock,
                                    exportedBackdrop = containerSurfaceBackdrop,
                                    onDrawBackdrop = containerOnDrawBackdrop,
                                    onDrawSurface = containerSurfaceDraw,
                                    freezeSample = freezeSample
                                )
                                .then(containerHighlightOverlay)
                            }
                        )
                        .clip(Capsule())
                        .then(if (enableInteractiveHighlight) interactiveHighlight.modifier else Modifier)
                        .height(58f.dp)
                        .fillMaxWidth()
                        .padding(4f.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            }
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .then(
                        if (hiddenProducerEnabled && !solidCapsule) {
                            Modifier.layerBackdrop(
                                backdrop = tabsBackdrop,
                                enabled = { freezeSample?.invoke() != true || tabsBackdrop.contentVersion == 0 }
                            )
                        } else Modifier
                    )
                    .graphicsLayer(panelTranslationLayer)
                    .then(
                        if (hiddenProducerEnabled && !solidCapsule) Modifier.drawBackdrop(
                            backdrop = if (!isPressingTabs && containerGlassEnabled) containerSurfaceBackdrop else backdrop,
                            shape = containerCapsuleShape,
                            effects = hiddenProducerEffects,
                            highlight = pressDynamicHighlight,
                            onDrawBackdrop = containerOnDrawBackdrop,
                            onDrawSurface = hiddenProducerSurfaceDraw,
                            freezeSample = freezeSample
                        ) else Modifier
                    )
                    .clip(Capsule())
                    .then(if (enableInteractiveHighlight) interactiveHighlight.modifier else Modifier)
                    .height(50f.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4f.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    val raw = if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                    else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    translationX =
                        raw.coerceIn(
                            0f,
                            maxOf(0f, constraints.maxWidth - size.width - 4f.dp.toPx())
                        )
                    transformOrigin = TransformOrigin(
                        (dampedDragAnimation.value / maxTabIndex.coerceAtLeast(1))
                            .fastCoerceIn(0f, 1f),
                        0.5f
                    )
                }
                .then(if (enableInteractiveHighlight) interactiveHighlight.gestureModifier else Modifier)
                .then(dampedDragAnimation.modifier)
                .then(
                    if (solidCapsule) {
                        Modifier
                            .background(
                                if (isLightTheme) Color.Black.copy(0.1f) else Color.White.copy(0.1f),
                                Capsule()
                            )
                            .drawBehind {
                                containerTintProvider?.invoke()?.let { tint ->
                                    if (tint.alpha > 0.005f) {
                                        drawOutline(
                                            outline = Capsule().createOutline(
                                                size,
                                                layoutDirection,
                                                this
                                            ),
                                            color = tint
                                        )
                                    }
                                }
                            }
                    }
                    else if (!tabGlassEnabled) Modifier else Modifier.drawBackdrop(
                    backdrop = if (isPressingTabs || !containerGlassEnabled) combinedTabBackdrop else tabsBackdrop,
                    shape = containerCapsuleShape,
                    effects = tabIndicatorEffects,
                    highlight = pressDynamicHighlight,
                    shadow = tabIndicatorShadow,
                    innerShadow = tabIndicatorInnerShadow,
                    layerBlock = tabIndicatorLayerBlock,
                    onDrawSurface = tabIndicatorSurfaceDraw,
                    freezeSample = freezeSample
                    )
                )
                .height(50f.dp)
                .fillMaxWidth(1f / safeTabsCount)
        )
    }
}

@Composable
fun LiquidCompactNavigationButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    solidCapsule: Boolean = false,
    containerGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    freezeSample: (() -> Boolean)? = null,
    content: @Composable () -> Unit
) {
    val isLightTheme = !isSystemInDarkTheme()
    val interactionSource = remember { MutableInteractionSource() }
    val hapticFeedback = LocalHapticFeedback.current
    val animationScope = rememberCoroutineScope()
    val latestOnClick = rememberUpdatedState(onClick)
    val latestEnabled = rememberUpdatedState(enabled)
    val performClick = {
        if (latestEnabled.value) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
            latestOnClick.value()
        }
    }
    val interactiveHighlight = remember(animationScope, isLightTheme) {
        InteractiveHighlight(
            animationScope = animationScope,
            onTap = performClick,
            isDarkMode = !isLightTheme,
        )
    }
    val surface = rememberCompactNavigationContainerSurface(
        backdrop = backdrop,
        solidCapsule = solidCapsule,
        containerGlassEnabled = containerGlassEnabled,
        containerTintProvider = containerTintProvider,
        freezeSample = freezeSample,
    )
    key(solidCapsule) {
        Box(
            modifier
                .graphicsLayer {
                    val progress = interactiveHighlight.pressProgress
                    val scale = 1f + 6.dp.toPx() / size.height.coerceAtLeast(1f) * progress
                    scaleX = scale
                    scaleY = scale
                    val offset = interactiveHighlight.offset
                    val dragGain = size.minDimension * 0.05f / size.maxDimension.coerceAtLeast(1f)
                    translationX = dragGain * offset.x
                    translationY = dragGain * offset.y
                }
                .then(if (!containerGlassEnabled && !solidCapsule) Modifier.clip(Capsule()) else Modifier)
                .then(surface)
                .clip(Capsule())
                .drawBehind {
                    drawCircle(Color.Black.copy(alpha = 0.03f * interactiveHighlight.pressProgress))
                }
                .then(interactiveHighlight.modifier)
                .then(
                    if (enabled) Modifier
                        .semantics {
                            onClick { performClick(); true }
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = {},
                        )
                        .then(interactiveHighlight.gestureModifier)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
private fun rememberCompactNavigationContainerSurface(
    backdrop: Backdrop,
    solidCapsule: Boolean,
    containerGlassEnabled: Boolean,
    containerTintProvider: (() -> Color)?,
    freezeSample: (() -> Boolean)?,
): Modifier {
    val isLightTheme = !isSystemInDarkTheme()
    val containerColor =
        if (isLightTheme) Color.White.copy(0.5f)
        else Color(0xFF1C1C1E).copy(0.5f)
    val solidCapsuleColor =
        if (isLightTheme) Color.White.copy(0.85f)
        else Color(0xFF1C1C1E).copy(0.55f)
    val latestContainerTintProvider = rememberUpdatedState(containerTintProvider)
    val containerSurfaceDraw: DrawScope.() -> Unit = remember(containerColor) {
        {
            drawRect(containerColor)
            latestContainerTintProvider.value?.invoke()?.let { tint ->
                if (tint.alpha > 0.005f) drawRect(tint)
            }
        }
    }
    val solidCapsuleSurfaceDraw: DrawScope.() -> Unit = remember(solidCapsuleColor) {
        {
            drawRect(solidCapsuleColor)
            latestContainerTintProvider.value?.invoke()?.let { tint ->
                if (tint.alpha > 0.005f) drawRect(tint)
            }
        }
    }
    val containerHighlightOverlay = remember {
        Modifier.ios27GlassEdge(
            shape = { Capsule() },
            enabled = { GlassProbe.current.navContainerHighlight },
            drawSurfaceShading = true,
        )
    }
    val glassScale = glassBlurScale
    val frostedScale = frostedBlurScale
    val containerCapsuleShape: () -> com.kyant.shapes.RoundedRectangularShape = remember { { Capsule() } }
    val containerHighlight: () -> Highlight? = remember { { null } }
    val solidEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(frostedScale) {
        { blur(12.dp.toPx() * frostedScale) }
    }
    val solidShadow: () -> Shadow? = remember { { Shadow.Default } }
    val noInnerShadow: () -> InnerShadow? = remember { { null } }
    val glassEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(glassScale) {
        {
            if (GlassProbe.current.navContainerEffects) {
                vibrancy()
                blur(4f.dp.toPx() * glassScale)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lens(8f.dp.toPx(), 24f.dp.toPx())
                }
            }
        }
    }
    val glassShadow: () -> Shadow? = remember {
        { if (GlassProbe.current.navContainerShadow) Shadow.Default else null }
    }
    val containerFallbackDraw: DrawScope.() -> Unit = remember(containerSurfaceDraw) {
        { containerSurfaceDraw() }
    }

    return when {
        solidCapsule -> Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = containerCapsuleShape,
                effects = solidEffects,
                highlight = containerHighlight,
                shadow = solidShadow,
                innerShadow = noInnerShadow,
                onDrawSurface = solidCapsuleSurfaceDraw,
                freezeSample = freezeSample,
            )
            .then(containerHighlightOverlay)
        !containerGlassEnabled -> Modifier.drawBehind(containerFallbackDraw)
        else -> Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = containerCapsuleShape,
                effects = glassEffects,
                highlight = containerHighlight,
                shadow = glassShadow,
                onDrawBackdrop = NavContainerOnDrawBackdrop,
                onDrawSurface = containerSurfaceDraw,
                freezeSample = freezeSample,
            )
            .then(containerHighlightOverlay)
    }
}
