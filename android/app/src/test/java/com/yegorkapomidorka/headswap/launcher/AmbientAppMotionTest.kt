package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class AmbientAppMotionTest {
    private fun initial() = FloatingAppLayout.initial(FloatingAppLayout.Space(600f, 900f))!!
    private fun validate(previous: FloatingAppLayout.Layout, current: FloatingAppLayout.Layout, dt: Float) {
        assertEquals(previous.bubbles.map { it.role }, current.bubbles.map { it.role })
        val margin = current.diameter / 2 + FloatingAppLayout.GAP_DP
        for ((index, bubble) in current.bubbles.withIndex()) {
            val before = previous.bubbles[index].center
            val after = bubble.center
            assertTrue(hypot(after.x-before.x, after.y-before.y) <= AmbientAppMotion.MAX_SPEED_DP_PER_SECOND * dt + 0.001f)
            assertTrue(after.x in (margin-0.001f)..(current.space.width-margin+0.001f))
            assertTrue(after.y in (margin-0.001f)..(current.space.height-margin+0.001f))
            for (other in current.bubbles.drop(index+1)) {
                assertTrue(hypot(after.x-other.center.x, after.y-other.center.y) + 0.001f >= current.diameter + FloatingAppLayout.GAP_DP)
            }
        }
    }

    @Test fun longRunningMotionIsBoundedAndCollisionFree() {
        for (seed in listOf(1L, 42L, 100L)) {
            val engine = AmbientAppMotion(seed)
            val start = initial()
            var layout = start
            repeat(6000) {
                val next = engine.advance(layout, 0.05f, true, false, false)
                validate(layout, next, 0.05f)
                layout = next
            }
            assertTrue(start.bubbles.zip(layout.bubbles).all { (a,b) -> a.center != b.center })
        }
    }

    @Test fun differentSeedsCreateDifferentTrajectoriesAndSameSeedReproduces() {
        val first = AmbientAppMotion(7L)
        val same = AmbientAppMotion(7L)
        val different = AmbientAppMotion(31L)
        var a = initial()
        var b = a
        var c = a
        repeat(200) {
            a = first.advance(a, 0.05f, true, false, false)
            b = same.advance(b, 0.05f, true, false, false)
            c = different.advance(c, 0.05f, true, false, false)
            assertEquals(a,b)
        }
        assertNotEquals(a,c)
    }

    @Test fun motionPausesAndDoesNotCatchUpAfterSuspension() {
        val engine = AmbientAppMotion(42L)
        var layout = initial()
        repeat(60) { layout = engine.advance(layout, 0.05f, true, false, false) }
        assertEquals(layout, engine.advance(layout, 60f, false, false, false))
        assertEquals(layout, engine.advance(layout, 60f, true, true, false))
        assertEquals(layout, engine.advance(layout, 60f, true, false, true))
        assertEquals(layout, engine.advance(layout, Float.NaN, true, false, false))
        val resumed = engine.advance(layout, 60f, true, false, false)
        validate(layout, resumed, AmbientAppMotion.MAX_FRAME_SECONDS)
        for ((before, after) in layout.bubbles.zip(resumed.bubbles)) {
            assertTrue(hypot(after.center.x-before.center.x,after.center.y-before.center.y) <= 0.021f)
        }
    }
}
