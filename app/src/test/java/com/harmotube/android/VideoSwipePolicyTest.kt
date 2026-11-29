package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class VideoSwipePolicyTest {
 @Test fun downwardGestureDoesNotCaptureSidewaysOrUpwardScroll(){
  assertTrue(VideoSwipePolicy.downward(10f,90f,80f));assertFalse(VideoSwipePolicy.downward(100f,90f,80f));assertFalse(VideoSwipePolicy.downward(0f,-100f,80f))
 }
}
