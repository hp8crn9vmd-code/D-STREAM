package com.yegorkapomidorka.headswap.ui

/** Shared phone View design tokens. Dimensions are dp, text sizes are sp. */
internal object GlassDesign {
    const val MIN_TOUCH = 48
    const val PRIMARY_HEIGHT = 64
    const val SECONDARY_HEIGHT = 52
    const val CONTAINER_HEIGHT = 56
    const val CONTROL_RADIUS = 16
    const val CARD_RADIUS = 20
    const val HERO_RADIUS = 24
    const val CONTROL_GAP = 10
    const val CONTROL_PADDING = 20
    const val CONTROL_VERTICAL_PADDING = 10
    const val CONTROL_ICON = 22
    const val HEADER_ICON = 24
    const val PANEL_GAP = 16
    const val PAGE_PADDING = 20
    const val BOTTOM_PADDING = 24
    const val STATUS_TEXT = 28f
    const val ACTION_TEXT = 18f
    const val BODY_TEXT = 16f
    const val STATUS_ROTATION_MS = 1400L

    fun touchHeight(requested: Int): Int = requested.coerceAtLeast(MIN_TOUCH)
}
