package com.harmotube.android

import org.junit.Assert.*
import org.junit.Test

class SeekTapSeriesTest {
    @Test fun completedTapsAddOneStepEachInEitherDirection() {
        for (side in listOf(-1, 1)) {
            val series = SeekTapSeries(300, 40)
            assertEquals(0, series.finish(side, 100, 10f, 10f))
            for ((index, time) in listOf(240L, 600L, 1200L).withIndex()) {
                assertTrue(series.continues(side, time, 12f, 10f))
                assertEquals(index + 1, series.finish(side, time + 40, 12f, 10f))
            }
            assertFalse(series.continues(side, 2041, 12f, 10f))
            assertFalse(series.continues(-side, 1300, 12f, 10f))
            series.reset()
            assertFalse(series.continues(side, 1300, 12f, 10f))
        }
    }

    @Test fun openingPairUsesDoubleTapTimeAndDistance() {
        val series = SeekTapSeries(300, 40)
        series.finish(1, 100, 10f, 10f)
        assertFalse(series.continues(1, 401, 10f, 10f))
        assertFalse(series.continues(1, 250, 60f, 10f))
    }
}
