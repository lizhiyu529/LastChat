package me.rerere.rikkahub.ui.components.liquid

internal object GlassProbe {
    val current: GlassSwitches = GlassSwitches()
}

internal data class GlassSwitches(
    val navContainerEffects: Boolean = true,
    val navContainerHighlight: Boolean = true,
    val navContainerLayer: Boolean = true,
    val navContainerSample: Boolean = true,
    val navContainerShadow: Boolean = true,
)
