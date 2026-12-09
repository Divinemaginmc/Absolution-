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
    @Test fun slidesEnterFromTheSideAndSettle() {
        val start = motionFrame(MotionPreset.SLIDE_L, 0, 3_000_000, 0)
        val middle = motionFrame(MotionPreset.SLIDE_L, 0, 3_000_000, 300_000)
        val settled = motionFrame(MotionPreset.SLIDE_L, 0, 3_000_000, 900_000)
        assertTrue(start.offsetX < -0.4f)
        assertTrue(middle.offsetX < 0f)
        assertEquals(0f, settled.offsetX, 0.01f)
        assertTrue(motionFrame(MotionPreset.SLIDE_R, 0, 3_000_000, 0).offsetX > 0.4f)
    }
    @Test fun zoomGrowsFromSmallToFull() {
        val start = motionFrame(MotionPreset.ZOOM, 0, 3_000_000, 0)
        val settled = motionFrame(MotionPreset.ZOOM, 0, 3_000_000, 900_000)
        assertTrue(start.scale < 0.5f)
        assertEquals(1f, settled.scale, 0.01f)
    }
    @Test fun glitchIsDeterministicAndBounded() {
        val a = motionFrame(MotionPreset.GLITCH, 0, 2_000_000, 120_000)
        val b = motionFrame(MotionPreset.GLITCH, 0, 2_000_000, 120_000)
        assertEquals(a, b)
        assertTrue(kotlin.math.abs(a.offsetX) <= 0.04f)
        assertTrue(kotlin.math.abs(a.rotation) <= 2f)
    }
    @Test fun trackInTightensLettersOverTime() {
        val start = motionFrame(MotionPreset.TRACK, 0, 2_000_000, 0)
        val settled = motionFrame(MotionPreset.TRACK, 0, 2_000_000, 900_000)
        assertTrue(start.letterSpacingEm > 0.4f)
        assertEquals(0f, settled.letterSpacingEm, 0.01f)
    }
    @Test fun waveChangesDirectionAndBounceBulges() {
        val up = motionFrame(MotionPreset.WAVE, 0, 4_000_000, 30_000)
        val down = motionFrame(MotionPreset.WAVE, 0, 4_000_000, 90_000)
        assertTrue(up.offsetY > 0f)
        assertTrue(down.offsetY < 0f)
        assertTrue(motionFrame(MotionPreset.BOUNCE, 0, 3_000_000, 300_000).scale > 1f)
    }
    @Test fun titleColorsParseAndFallback() {
        assertEquals(0xFFFFFFFF.toInt(), parseTitleColor("FFFFFF"))
        assertEquals(0xFFFF0000.toInt(), parseTitleColor("#FF0000"))
        assertNull(parseTitleColor("nope"))
        assertNull(parseTitleColor(null))
        assertEquals(0xFFCCFF73.toInt(), autoTitleColorArgb(MotionPreset.POP))
        assertEquals(MotionPreset.RISE, MotionPreset.fromName("MISSING"))
        assertEquals(TitlePlacement.CENTER, TitlePlacement.fromName(null))
    }
}
