package com.harmotube.android

import android.content.pm.ActivityInfo
import org.junit.Assert.*
import org.junit.Test

class FoldOrientationTest {
    @Test fun closedHingeHasHysteresis() {
        assertTrue(FoldOrientation.isClosed(0f, false))
        assertTrue(FoldOrientation.isClosed(6f, true))
        assertFalse(FoldOrientation.isClosed(6f, false))
        assertFalse(FoldOrientation.isClosed(90f, true))
        assertFalse(FoldOrientation.isClosed(-1f, true))
    }

    @Test fun foldedLockAppliesOnlyWhileBrowsingInTheAppWindow() {
        for (request in listOf(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                               ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                               ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT)) {
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, FoldOrientation.effectiveRequest(request, true, true, false))
            assertEquals(request, FoldOrientation.effectiveRequest(request, true, true, true))
            assertEquals(request, FoldOrientation.effectiveRequest(request, false, true, false))
            assertEquals(request, FoldOrientation.effectiveRequest(request, true, false, false))
        }
    }
}
