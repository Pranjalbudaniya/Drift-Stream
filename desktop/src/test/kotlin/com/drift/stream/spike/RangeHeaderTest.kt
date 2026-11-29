package com.drift.stream.spike

import kotlin.test.Test
import kotlin.test.assertEquals

class RangeHeaderTest {
    @Test
    fun `RH1_closedRange`() {
        assertEquals(RangeResult.Partial(0L, 99L), parseRange("bytes=0-99", 1000L))
        assertEquals(RangeResult.Partial(900L, 999L), parseRange("bytes=900-5000", 1000L))
        assertEquals(RangeResult.Full, parseRange(null, 1000L))
        assertEquals(RangeResult.Full, parseRange("   ", 1000L))
    }

    @Test
    fun `RH2_openEndedRange`() {
        assertEquals(RangeResult.Partial(500L, 999L), parseRange("bytes=500-", 1000L))
        assertEquals(RangeResult.Partial(0L, 999L), parseRange("bytes=0-", 1000L))
    }

    @Test
    fun `RH3_suffixRange`() {
        assertEquals(RangeResult.Partial(900L, 999L), parseRange("bytes=-100", 1000L))
        assertEquals(RangeResult.Partial(0L, 999L), parseRange("bytes=-5000", 1000L))
    }

    @Test
    fun `RH4_invalidOrBeyondSize_isNotSatisfiable`() {
        val unsatisfiable =
            listOf(
                "bytes=1000-1500",
                "bytes=1000-",
                "bytes=-0",
                "bytes=200-100",
                "bytes=abc",
                "bytes=",
                "bytes=-",
                "bytes=0-1,2-3",
                "items=0-9",
            )
        for (header in unsatisfiable) {
            assertEquals(RangeResult.NotSatisfiable, parseRange(header, 1000L), "Failed for header=$header")
        }
        assertEquals(RangeResult.NotSatisfiable, parseRange("bytes=0-0", 0L))
    }
}
