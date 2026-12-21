package com.ropa.cleanfotos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwipeTest {
    @Test
    fun flickDirectionIsConsistentAtDifferentScreenWidths() {
        for (width in listOf(320, 720, 1080, 1920)) {
            assertEquals(Choice.KEEP, swipeChoice(.3f * width, 30f, width))
            assertEquals(Choice.MARK, swipeChoice(-.3f * width, -30f, width))
        }
    }

    @Test
    fun tapShortDragsAndVerticalGesturesDoNotCommit() {
        assertNull(swipeChoice(0f, 0f, 1080))
        assertNull(swipeChoice(-210f, 0f, 1080))
        assertNull(swipeChoice(200f, 0f, 1080))
        assertNull(swipeChoice(-400f, 410f, 1080))
        assertNull(swipeChoice(400f, -650f, 1080))
        assertNull(swipeChoice(-400f, 0f, 0))
    }
}
