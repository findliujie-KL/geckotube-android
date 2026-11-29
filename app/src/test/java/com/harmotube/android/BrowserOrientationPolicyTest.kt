package com.harmotube.android
import android.content.pm.ActivityInfo
import org.junit.Assert.*
import org.junit.Test
class BrowserOrientationPolicyTest {
 @Test fun landscapeMediaUsesSensorLandscape(){assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,BrowserOrientationPolicy.orientation(false))}
 @Test fun portraitAndUnknownDoNotForceLandscape(){assertEquals(ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT,BrowserOrientationPolicy.orientation(true));assertNull(BrowserOrientationPolicy.orientation(null))}
}
