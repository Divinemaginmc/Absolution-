package com.absolute.magincut.motion

import org.junit.Assert.*
import org.junit.Test

class MotionEngineTest {
    @Test fun layerIsVisibleOnlyInsideHalfOpenInterval() {
        assertFalse(motionFrame(MotionPreset.RISE, 1_000_000, 3_000_000, 999_999).visible)
        assertTrue(motionFrame(MotionPreset.RISE, 1_000_000, 3_000_000, 1_000_000).visible)
        assertFalse(motionFrame(MotionPreset.RISE, 1_000_000, 3_000_000, 3_000_000).visible)
    }
    @Test fun riseSettlesAndFadesOut() {
        val beginning = motionFrame(MotionPreset.RISE, 0, 3_000_000, 0)
        val middle = motionFrame(MotionPreset.RISE, 0, 3_000_000, 1_500_000)
        val ending = motionFrame(MotionPreset.RISE, 0, 3_000_000, 2_900_000)
        assertEquals(0f, beginning.alpha, 0.001f)
        assertTrue(beginning.offsetY > 0f)
        assertEquals(0f, middle.offsetY, 0.001f)
        assertEquals(1f, middle.alpha, 0.001f)
        assertTrue(ending.alpha in 0f..0.2f)
    }
    @Test fun popAndTypewriterAreDeterministic() {
        assertTrue(motionFrame(MotionPreset.POP, 0, 2_000_000, 100_000).scale < 1f)
        assertEquals(0.5f, motionFrame(MotionPreset.TYPEWRITER, 0, 2_000_000, 300_000).revealedFraction, 0.001f)
        assertEquals(motionFrame(MotionPreset.RISE, 0, 2_000_000, 750_000), motionFrame(MotionPreset.RISE, 0, 2_000_000, 750_000))
    }
    @Test fun shortAndInvalidRangesAreSafe() {
        assertFalse(motionFrame(MotionPreset.FADE, 10, 10, 10).visible)
        assertTrue(motionFrame(MotionPreset.FADE, 0, 1, 0).visible)
    }
}
