package me.rerere.rikkahub.ui.components.liquid

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.kyant.backdrop.highlight.Highlight

val classyabaBlackRim: () -> Highlight? = { null }

fun Modifier.classyabaWhiteEdge(shape: Shape): Modifier = classyabaWhiteEdge(shape = { shape })

fun Modifier.classyabaWhiteEdge(shape: () -> Shape): Modifier =
    this.ios27GlassEdge(shape = shape, drawSurfaceShading = true)
