package me.rerere.rikkahub.ui.components.liquid

/**
 * Static switches for the glass surfaces. Sonify exposes these through an on-device
 * tuning panel; here they are fixed to the values that ship by default.
 */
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
