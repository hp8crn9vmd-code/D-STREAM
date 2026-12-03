package com.yegorkapomidorka.headswap.ui

import kotlin.math.pow
import kotlin.math.roundToInt

/** Opaque frosted-glass surfaces: no live blur, render effects or extra frame buffers. */
object GlassPalette {
    data class Surface(val top: Int, val bottom: Int, val edge: Int)

    private fun channel(color: Int, shift: Int) = (color ushr shift) and 255

    fun mix(base: Int, tint: Int, amount: Double): Int {
        val a = amount.coerceIn(0.0, 1.0)
        fun c(shift: Int) = (channel(base, shift) * (1 - a) + channel(tint, shift) * a).roundToInt()
        return (255 shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0)
    }

    private fun luminance(color: Int): Double {
        fun linear(shift: Int): Double {
            val s = channel(color, shift) / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(16) + 0.7152 * linear(8) + 0.0722 * linear(0)
    }

    fun contrast(a: Int, b: Int): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    fun surface(fill: Int, primaryText: Int, secondaryText: Int, border: Int): Surface {
        val dark = luminance(fill) < 0.25
        val ice = 0xFF91C8F4.toInt()
        val white = 0xFFFFFFFF.toInt()
        val top = mix(fill, white, if (dark) 0.045 else 0.18)
        val bottom = mix(fill, ice, if (dark) 0.07 else 0.12)
        // Preserve existing text contrast; don't worsen an already noncompliant source palette.
        val minPrimary = minOf(4.5, contrast(fill, primaryText))
        val minSecondary = minOf(4.5, contrast(fill, secondaryText))
        fun allowed(c: Int) = contrast(c, primaryText) + 1e-8 >= minPrimary &&
            contrast(c, secondaryText) + 1e-8 >= minSecondary
        val edge = mix(border, white, if (dark) 0.16 else 0.28)
        return if (allowed(top) && allowed(bottom)) Surface(top, bottom, edge)
            else Surface(fill, fill, border)
    }
}
