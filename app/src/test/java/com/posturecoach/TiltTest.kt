package com.posturecoach

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TiltTest {
    @Test fun knowsWhichWayIsUp() {
        assertEquals("standing", 0.0, Tilt.turn(0.0, 9.8), .01); assertEquals("leaning back", 0.0, Tilt.turn(0.0, 6.0), .01)
        // With its right edge up, the top of the phone points left, and the camera sees heads on the left of its picture.
        assertEquals("right edge up", 90.0, Tilt.turn(9.8, 0.0), .01); assertEquals("left edge up", -90.0, Tilt.turn(-9.8, 0.0), .01)
        assertEquals("upside down", 180.0, Tilt.turn(0.0, -9.8), .01); assertEquals("flat on the floor", 0.0, Tilt.turn(.5, .5), .01)
        // The back camera sees it the other way round.
        assertEquals("standing", 0.0, Tilt.turn(0.0, 9.8, true), .01); assertEquals("right edge up", -90.0, Tilt.turn(9.8, 0.0, true), .01); assertEquals("left edge up", 90.0, Tilt.turn(-9.8, 0.0, true), .01); assertEquals("upside down", 180.0, Tilt.turn(0.0, -9.8, true), .01)
    }

    @Test fun noticesThatThePhoneIsMoved() {
        var moved = 0; val t = Tilt(RuntimeEnvironment.getApplication()) { moved++ }
        repeat(50) { t.feel(0.0, 9.5, 2.0) }; repeat(3) { t.feel(.8, 9.0, 2.5); t.feel(-.8, 9.9, 1.5) }; assertEquals("a weight was dropped", 0, moved)
        repeat(20) { t.feel(3.0, 7.0, 6.0) }; assert(moved > 0)
        repeat(100) { t.feel(3.0, 7.0, 6.0) }; val then = moved; repeat(50) { t.feel(3.0, 7.0, 6.0) }; assertEquals("put down again", then, moved)
    }
}
