package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class FloatingAppLayoutTest {
    private fun verify(layout: FloatingAppLayout.Layout) {
        assertEquals(5, layout.bubbles.size)
        assertEquals(5, layout.bubbles.map { it.role }.distinct().size)
        assertFalse(layout.bubbles.any { it.role == DriveProfile.Role.GEMINI })
        assertTrue(layout.diameter >= FloatingAppLayout.MIN_TOUCH_DP)
        val margin = layout.diameter / 2 + FloatingAppLayout.GAP_DP
        for ((i, bubble) in layout.bubbles.withIndex()) {
            assertTrue(bubble.center.x >= margin - 0.001f)
            assertTrue(bubble.center.x <= layout.space.width - margin + 0.001f)
            assertTrue(bubble.center.y >= margin - 0.001f)
            assertTrue(bubble.center.y <= layout.space.height - margin + 0.001f)
            for (other in layout.bubbles.drop(i + 1)) {
                val distance = hypot(bubble.center.x - other.center.x, bubble.center.y - other.center.y)
                assertTrue(distance + 0.001f >= layout.diameter + FloatingAppLayout.GAP_DP)
            }
        }
    }

    @Test fun adaptsToPortraitLandscapeSquareAndNarrowAreas() {
        for ((w,h) in listOf(360f to 720f, 720f to 360f, 500f to 500f,
                             200f to 600f, 900f to 120f, 320f to 280f)) {
            verify(FloatingAppLayout.initial(FloatingAppLayout.Space(w,h))!!)
        }
        assertNull(FloatingAppLayout.initial(FloatingAppLayout.Space(100f,100f)))
        assertNull(FloatingAppLayout.initial(FloatingAppLayout.Space(Float.NaN,400f)))
    }

    @Test fun positionsCanMoveFreelyAndStayInsideViewport() {
        val start = FloatingAppLayout.initial(FloatingAppLayout.Space(900f,700f))!!
        val first = start.bubbles.first()
        val moved = FloatingAppLayout.move(start, first.role,
            FloatingAppLayout.Point(first.center.x - 73f, first.center.y - 29f))
        assertNotEquals(first.center, moved.bubbles.first().center)
        assertEquals(first.center.x - 73f, moved.bubbles.first().center.x, 0.01f)
        assertEquals(first.center.y - 29f, moved.bubbles.first().center.y, 0.01f)
        verify(moved)
        verify(FloatingAppLayout.move(moved, first.role, FloatingAppLayout.Point(-1000f,-1000f)))
    }

    @Test fun refusesOverlappingOrCrossingAnotherBubble() {
        val start = FloatingAppLayout.initial(FloatingAppLayout.Space(900f,700f))!!
        val a = start.bubbles[0]
        val b = start.bubbles[1]
        assertEquals(start, FloatingAppLayout.move(start, a.role, b.center))
        val beyond = FloatingAppLayout.Point(2*b.center.x - a.center.x, 2*b.center.y - a.center.y)
        assertEquals(start, FloatingAppLayout.move(start, a.role, beyond))
    }

    @Test fun motionFreezesForTouchReducedMotionAndUnknownVehicleState() {
        val start = FloatingAppLayout.initial(FloatingAppLayout.Space(900f,700f))!!
        val role = start.bubbles.first().role
        val direction = FloatingAppLayout.Point(-1f,-1f)
        for (parked in listOf(false,true)) for (reduced in listOf(false,true)) for (touch in listOf(false,true)) {
            val next = FloatingAppLayout.drift(start, role, direction, 0.1f, parked, reduced, touch)
            if (parked && !reduced && !touch) {
                assertNotEquals(start, next)
                verify(next)
            } else assertEquals(start, next)
        }
    }
}
