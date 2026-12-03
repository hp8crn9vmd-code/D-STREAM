package com.yegorkapomidorka.headswap.launcher

import kotlin.math.min
import kotlin.math.sqrt

/**
 * Free-position app bubbles, in logical dp. Positions are not tied to grid cells after initialization.
 * A caller may drag or animate a bubble through unoccupied space; all moves preserve hit areas.
 */
object FloatingAppLayout {
    const val MIN_TOUCH_DP = 48f
    const val PREFERRED_DIAMETER_DP = 88f
    const val GAP_DP = 12f
    const val MAX_DRIFT_DP_PER_SECOND = 8f

    data class Point(val x: Float, val y: Float)
    data class Space(val width: Float, val height: Float)
    data class Bubble(val role: DriveProfile.Role, val center: Point)
    data class Layout(val space: Space, val diameter: Float, val bubbles: List<Bubble>)

    /**
     * Start with a balanced, staggered arrangement. Return null rather than overlap or
     * shrink touch targets when the safe viewport cannot accommodate all five bubbles.
     */
    fun initial(space: Space): Layout? {
        if (!space.width.isFinite() || !space.height.isFinite() ||
            space.width <= 0 || space.height <= 0) return null
        val count = DriveProfile.VISIBLE_APP_COUNT
        val fit = (1..count).map { columns ->
            val rows = (count + columns - 1) / columns
            val diameter = min(PREFERRED_DIAMETER_DP,
                min((space.width - (columns + 1) * GAP_DP) / columns,
                    (space.height - (rows + 1) * GAP_DP) / rows))
            Triple(columns, rows, diameter)
        }.filter { it.third >= MIN_TOUCH_DP }
            .maxWithOrNull(compareBy<Triple<Int, Int, Float>> { it.third }
                .thenBy { -kotlin.math.abs(it.first - it.second) }) ?: return null
        val (columns, rows, diameter) = fit
        val roles = DriveProfile.Role.entries.filter { it != DriveProfile.Role.GEMINI }
        val bubbles = roles.mapIndexed { index, role ->
            val row = index / columns
            val col = index % columns
            val inRow = min(columns, count - row * columns)
            val centerX = space.width / 2 + (col - (inRow - 1) / 2f) * (diameter + GAP_DP)
            val centerY = space.height / 2 + (row - (rows - 1) / 2f) * (diameter + GAP_DP)
            Bubble(role, Point(centerX, centerY))
        }
        return Layout(space, diameter, bubbles)
    }

    /** Move freely in two dimensions, not by swapping fixed tiles. Stop before collisions. */
    fun move(layout: Layout, role: DriveProfile.Role, target: Point): Layout {
        if (!target.x.isFinite() || !target.y.isFinite()) return layout
        val moving = layout.bubbles.firstOrNull { it.role == role } ?: return layout
        val radius = layout.diameter / 2
        val limitX = layout.space.width - radius - GAP_DP
        val limitY = layout.space.height - radius - GAP_DP
        val minCenter = radius + GAP_DP
        if (limitX < minCenter || limitY < minCenter) return layout
        val to = Point(target.x.coerceIn(minCenter, limitX), target.y.coerceIn(minCenter, limitY))
        // Check the entire travel segment, not only the endpoint (no passing through another icon).
        val dx = to.x - moving.center.x
        val dy = to.y - moving.center.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0f) return layout
        val distance = layout.diameter + GAP_DP
        val clear = layout.bubbles.filter { it.role != role }.all { other ->
            val t = (((other.center.x - moving.center.x) * dx +
                (other.center.y - moving.center.y) * dy) / lengthSquared).coerceIn(0f, 1f)
            val x = moving.center.x + t * dx - other.center.x
            val y = moving.center.y + t * dy - other.center.y
            x * x + y * y >= distance * distance - 0.001f
        }
        return if (clear) layout.copy(bubbles = layout.bubbles.map {
            if (it.role == role) it.copy(center = to) else it
        }) else layout
    }

    /**
     * Gentle automatic movement only when a safe stationary state is verified.
     * Unknown motion, touch interaction or reduced-motion setting freezes the actual hit positions.
     */
    fun drift(layout: Layout, role: DriveProfile.Role, direction: Point, elapsedSeconds: Float,
              parkedVerified: Boolean, reducedMotion: Boolean, interacting: Boolean): Layout {
        if (!parkedVerified || reducedMotion || interacting || !elapsedSeconds.isFinite() ||
            elapsedSeconds <= 0 || !direction.x.isFinite() || !direction.y.isFinite()) return layout
        val from = layout.bubbles.firstOrNull { it.role == role }?.center ?: return layout
        val length = sqrt(direction.x * direction.x + direction.y * direction.y)
        if (!length.isFinite() || length == 0f) return layout
        val step = MAX_DRIFT_DP_PER_SECOND * elapsedSeconds.coerceAtMost(0.1f)
        return move(layout, role, Point(from.x + direction.x / length * step, from.y + direction.y / length * step))
    }
}
