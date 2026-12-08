package com.absolute.magincut.timeline

import org.junit.Assert.*
import org.junit.Test

class TimelineTest {
    @Test fun splitPreservesSourceAndDuration() {
        val original = SourceRange(2_000_000, 9_000_000)
        val (a, b) = original.splitAt(3_000_000)
        assertEquals(SourceRange(2_000_000, 5_000_000), a)
        assertEquals(SourceRange(5_000_000, 9_000_000), b)
        assertEquals(original.durationUs, a.durationUs + b.durationUs)
    }
    @Test fun trimEndKeepsInPoint() {
        assertEquals(SourceRange(1, 5), SourceRange(1, 10).trimEnd(5))
    }
    @Test fun positionsAreSequential() {
        assertEquals(listOf(0L, 3L, 10L), startTimes(listOf(3, 7, 5)))
    }
    @Test fun rejectsBoundarySplit() {
        assertThrows(IllegalArgumentException::class.java) { SourceRange(0, 10).splitAt(10) }
    }
    @Test fun rejectsEmptyTrim() {
        assertThrows(IllegalArgumentException::class.java) { SourceRange(5, 10).trimEnd(5) }
    }
    @Test fun rejectsOverflow() {
        assertThrows(ArithmeticException::class.java) { startTimes(listOf(Long.MAX_VALUE, 1)) }
    }
}
