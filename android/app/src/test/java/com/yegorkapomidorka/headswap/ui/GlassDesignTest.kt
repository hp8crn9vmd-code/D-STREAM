package com.yegorkapomidorka.headswap.ui

import org.junit.Assert.*
import org.junit.Test

class GlassDesignTest {
    @Test fun touchHeightIsNeverBelowMinimumAndRetainsLargerRequests() {
        for (height in listOf(-1, 0, 32, 47, 48, 52, 56, 64, 100)) {
            assertEquals(maxOf(48, height), GlassDesign.touchHeight(height))
        }
    }

    @Test fun controlHierarchyAndContentSpaceAreConsistent() {
        assertTrue(GlassDesign.PRIMARY_HEIGHT > GlassDesign.CONTAINER_HEIGHT)
        assertTrue(GlassDesign.CONTAINER_HEIGHT >= GlassDesign.SECONDARY_HEIGHT)
        assertTrue(GlassDesign.SECONDARY_HEIGHT >= GlassDesign.MIN_TOUCH)
        assertTrue(GlassDesign.CONTROL_ICON + 2 * GlassDesign.CONTROL_VERTICAL_PADDING <= GlassDesign.MIN_TOUCH)
        assertTrue(GlassDesign.HEADER_ICON <= GlassDesign.MIN_TOUCH)
        assertTrue(GlassDesign.CONTROL_RADIUS < GlassDesign.CARD_RADIUS)
        assertTrue(GlassDesign.CARD_RADIUS < GlassDesign.HERO_RADIUS)
        assertTrue(GlassDesign.STATUS_TEXT > GlassDesign.ACTION_TEXT)
        assertTrue(GlassDesign.ACTION_TEXT > GlassDesign.BODY_TEXT)
    }
}
