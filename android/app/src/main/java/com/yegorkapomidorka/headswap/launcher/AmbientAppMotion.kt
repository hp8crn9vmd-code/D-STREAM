package com.yegorkapomidorka.headswap.launcher

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Independent, slowly wandering app positions. A seeded generator makes the same
 * motion reproducible in tests; rendering and scheduling are owned by the caller.
 */
class AmbientAppMotion(seed: Long) {
    companion object {
        const val MAX_SPEED_DP_PER_SECOND = 3f
        const val MIN_SPEED_DP_PER_SECOND = 1.2f
        const val MIN_DIRECTION_SECONDS = 3f
        const val MAX_DIRECTION_SECONDS = 7f
        const val MAX_TURN_RADIANS_PER_SECOND = 0.45f
        const val MAX_ACCEL_DP_PER_SECOND_SQUARED = 2f
        const val MAX_FRAME_SECONDS = 0.1f
    }

    private data class Track(
        var angle: Float,
        var targetAngle: Float,
        var speed: Float = 0f,
        var targetSpeed: Float,
        var remaining: Float,
    )
    private val random = Random(seed)
    private val tracks = mutableMapOf<DriveProfile.Role, Track>()
    private fun range(min: Float, max: Float) = min + random.nextFloat() * (max - min)
    private fun direction() = range(-PI.toFloat(), PI.toFloat())
    private fun duration() = range(MIN_DIRECTION_SECONDS, MAX_DIRECTION_SECONDS)
    private fun speed() = range(MIN_SPEED_DP_PER_SECOND, MAX_SPEED_DP_PER_SECOND)
    private fun track(): Track {
        val angle = direction()
        return Track(angle, angle, targetSpeed = speed(), remaining = duration())
    }

    private fun wrap(angle: Float): Float {
        val pi = PI.toFloat()
        val full = 2f * pi
        return ((angle + pi) % full + full) % full - pi
    }

    /**
     * Each frame moves at most 0.3 dp per bubble. No accumulated elapsed time
     * after suspension, and no movement while touched, driving or reduced motion.
     */
    fun advance(layout: FloatingAppLayout.Layout, elapsedSeconds: Float,
                parkedVerified: Boolean, reducedMotion: Boolean, interacting: Boolean): FloatingAppLayout.Layout {
        if (!parkedVerified || reducedMotion || interacting) {
            // Resume from rest, not the velocity before the interruption.
            tracks.values.forEach { it.speed = 0f }
            return layout
        }
        if (!elapsedSeconds.isFinite() || elapsedSeconds <= 0f) return layout
        val dt = elapsedSeconds.coerceAtMost(MAX_FRAME_SECONDS)
        var next = layout
        for (bubble in layout.bubbles) {
            val role = bubble.role
            if (role == DriveProfile.Role.GEMINI) continue
            val t = tracks.getOrPut(role) { track() }
            t.remaining -= dt
            if (t.remaining <= 0f) {
                t.targetAngle = direction()
                t.targetSpeed = speed()
                t.remaining = duration()
            }
            val turn = MAX_TURN_RADIANS_PER_SECOND * dt
            t.angle = wrap(t.angle + wrap(t.targetAngle - t.angle).coerceIn(-turn, turn))
            val acceleration = MAX_ACCEL_DP_PER_SECOND_SQUARED * dt
            t.speed += (t.targetSpeed - t.speed).coerceIn(-acceleration, acceleration)
            val distance = t.speed * dt
            val current = next.bubbles.first { it.role == role }.center
            val target = FloatingAppLayout.Point(
                current.x + cos(t.angle) * distance,
                current.y + sin(t.angle) * distance,
            )
            val moved = FloatingAppLayout.move(next, role, target)
            val actual = moved.bubbles.first { it.role == role }.center
            val dx = actual.x - current.x
            val dy = actual.y - current.y
            if (sqrt(dx * dx + dy * dy) < distance * 0.5f) {
                // Turn away gradually when blocked by an edge or another bubble.
                // Keep this target until the track has time to turn, not every frame.
                if (t.remaining > 0f && kotlin.math.abs(wrap(t.targetAngle - t.angle)) < 0.2f) {
                    t.targetAngle = wrap(t.angle + range(1.2f, 2.8f) * if (random.nextBoolean()) 1f else -1f)
                    t.remaining = MAX_DIRECTION_SECONDS
                }
            }
            next = moved
        }
        return next
    }
}
