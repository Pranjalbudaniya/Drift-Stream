package com.drift.stream.spike

import org.junit.Test
import kotlin.test.assertEquals

class SpikeMetricsTest {
    @Test
    fun SM1_percentile_nearestRank() {
        val values = (1..100).map { it.toDouble() }
        assertEquals(50.0, percentileNearestRank(values, 50))
        assertEquals(95.0, percentileNearestRank(values, 95))
    }

    @Test
    fun SM2_percentile_emptyListIsZero() {
        assertEquals(0.0, percentileNearestRank(emptyList(), 50))
        assertEquals(0.0, percentileNearestRank(emptyList(), 95))
    }

    @Test
    fun SM3_lateFrames_countsGapsAbove1Point5Intervals() {
        val intervalMs = 1000.0 / 30.0
        val timestamps = listOf(0L, 33L, 66L, 99L, 179L, 212L, 245L)
        assertEquals(1, countLateFrames(timestamps, intervalMs))
    }
}
