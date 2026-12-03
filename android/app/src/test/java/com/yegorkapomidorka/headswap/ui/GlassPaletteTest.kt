package com.yegorkapomidorka.headswap.ui

import org.junit.Assert.*
import org.junit.Test

class GlassPaletteTest {
    private fun color(hex: Long) = hex.toInt()

    @Test fun glassPreservesReadableTextForLightAndDarkThemes() {
        val cases = listOf(
            intArrayOf(color(0xFFFFFFFF), color(0xFF151C1F), color(0xFF46555C), color(0xFFC0CCD1)),
            intArrayOf(color(0xFF172026), color(0xFFE0E8EB), color(0xFFA6B6BC), color(0xFF3A484E))
        )
        for ((fill, primary, secondary, edge) in cases) {
            val glass = GlassPalette.surface(fill, primary, secondary, edge)
            assertNotEquals(glass.top, glass.bottom)
            for (step in 0..20) {
                val shade = GlassPalette.mix(glass.top, glass.bottom, step / 20.0)
                assertTrue(GlassPalette.contrast(shade, primary) >= 4.5)
                assertTrue(GlassPalette.contrast(shade, secondary) >= 4.5)
                assertEquals(255, shade ushr 24)
            }
        }
    }

    @Test fun fallbackDoesNotWorsenAlreadyLowContrast() {
        val fill = color(0xFF777777)
        val white = color(0xFFFFFFFF)
        val black = color(0xFF000000)
        val glass = GlassPalette.surface(fill, white, black, black)
        assertEquals(fill, glass.top)
        assertEquals(fill, glass.bottom)
        assertEquals(black, glass.edge)
    }

    @Test fun contrastIsSymmetricAndIdenticalColorsHaveUnitRatio() {
        val first = color(0xFF172026)
        val second = color(0xFFE0E8EB)
        assertEquals(GlassPalette.contrast(first, second), GlassPalette.contrast(second, first), 1e-9)
        assertEquals(1.0, GlassPalette.contrast(first, first), 1e-9)
    }

    @Test fun blendClampsAndKeepsAlphaOpaque() {
        val black = color(0xFF000000)
        val white = color(0xFFFFFFFF)
        assertEquals(black, GlassPalette.mix(black, white, -1.0))
        assertEquals(white, GlassPalette.mix(black, white, 2.0))
        assertEquals(color(0xFF808080), GlassPalette.mix(black, white, 0.5))
        assertEquals(21.0, GlassPalette.contrast(black, white), 1e-9)
    }
}
