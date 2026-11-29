package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class InlineNativePolicyTest {
 @Test fun onlyTrustedMobileWatchHasInlinePresentation(){
  assertTrue(InlineNativePolicy.eligible("https://m.youtube.com/watch?v=abcdefghijk"))
  for(url in listOf("https://www.youtube.com/watch?v=abcdefghijk","https://m.youtube.com/","https://m.youtube.com/shorts/abcdefghijk","http://m.youtube.com/watch?v=abcdefghijk","https://user@m.youtube.com/watch?v=abcdefghijk","https://m.youtube.com:444/watch?v=abcdefghijk","https://m.youtube.com/watch?v=bad"))assertFalse(url,InlineNativePolicy.eligible(url))
 }
 @Test fun timestampSeeksClampToKnownDurationWithoutInventingPlayback(){
  assertEquals(62000L,InlineNativePolicy.seekMs(62.0,120000));assertEquals(120000L,InlineNativePolicy.seekMs(500.0,120000))
  assertEquals(62000L,InlineNativePolicy.seekMs(62.0,-1));assertEquals(0L,InlineNativePolicy.seekMs(62.0,0))
 }
 @Test fun malformedOrUnboundedSeekMessagesAreRejected(){
  for(seconds in listOf(-1.0,Double.NaN,Double.POSITIVE_INFINITY,604801.0))assertNull(InlineNativePolicy.seekMs(seconds,100000))
 }
 @Test fun doubleTapSeeksTenSecondsAndClamps(){
  assertEquals(20000L,InlineNativePolicy.relativeSeekMs(10000,60000,1))
  assertEquals(0L,InlineNativePolicy.relativeSeekMs(10000,60000,-1))
  assertEquals(60000L,InlineNativePolicy.relativeSeekMs(50000,60000,1))
  assertEquals(60000L,InlineNativePolicy.relativeSeekMs(50000,-1,1))
  assertEquals(Long.MAX_VALUE,InlineNativePolicy.relativeSeekMs(Long.MAX_VALUE,-1,1))
 }
}
