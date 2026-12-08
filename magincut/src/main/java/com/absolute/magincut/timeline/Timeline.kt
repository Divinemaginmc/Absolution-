package com.absolute.magincut.timeline

/** Half-open source interval [inUs, outUs); all authoritative times are microseconds. */
data class SourceRange(val inUs: Long, val outUs: Long) {
    init { require(inUs >= 0 && outUs > inUs) }
    val durationUs: Long get() = outUs - inUs

    fun trimEnd(newOutUs: Long): SourceRange {
        require(newOutUs > inUs && newOutUs <= outUs)
        return copy(outUs = newOutUs)
    }

    fun splitAt(offsetUs: Long): Pair<SourceRange, SourceRange> {
        require(offsetUs > 0 && offsetUs < durationUs)
        val cut = inUs + offsetUs
        return SourceRange(inUs, cut) to SourceRange(cut, outUs)
    }
}

/** Sequential track position, with overflow checks rather than silently wrapping. */
fun startTimes(durationsUs: List<Long>): List<Long> {
    var cursor = 0L
    return durationsUs.map { duration ->
        require(duration > 0)
        val start = cursor
        cursor = Math.addExact(cursor, duration)
        start
    }
}
