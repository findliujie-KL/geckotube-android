package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class NativePlaybackPolicyTest {
 @Test fun defaultsTo1080AndHonorsAvailableLowerQuality(){
  assertEquals(1080,NativePlaybackPolicy.height(listOf(2160,1440,1080,720),1080))
  assertEquals(720,NativePlaybackPolicy.height(listOf(2160,720),1080))
  assertEquals(1440,NativePlaybackPolicy.height(listOf(2160,1440),720))
 }
 @Test fun pipPreservesNonWidescreenAndAnamorphicRatio(){
  assertEquals(4f/3f,NativePlaybackPolicy.pipRatio(1440,1080,1f),0.001f)
  assertEquals(16f/9f,NativePlaybackPolicy.pipRatio(1440,1080,4f/3f),0.001f)
  assertEquals(2.39f,NativePlaybackPolicy.pipRatio(4000,1000,1f),0.001f)
  assertEquals(16f/9f,NativePlaybackPolicy.pipRatio(0,0,Float.NaN),0.001f)
 }
 @Test fun browsingPipRequiresReadyPlayingVideoAndAvailablePresentation(){
  assertTrue(NativePlaybackPolicy.browsePipReady(true,false,false,true,true,1920,true))
  assertFalse(NativePlaybackPolicy.browsePipReady(false,false,false,true,true,1920,true))
  assertFalse(NativePlaybackPolicy.browsePipReady(true,true,false,true,true,1920,true))
  assertFalse(NativePlaybackPolicy.browsePipReady(true,false,true,true,true,1920,true))
  assertFalse(NativePlaybackPolicy.browsePipReady(true,false,false,false,true,1920,true))
  assertFalse(NativePlaybackPolicy.browsePipReady(true,false,false,true,false,1920,true))
  assertFalse(NativePlaybackPolicy.browsePipReady(true,false,false,true,true,0,true))
  assertFalse(NativePlaybackPolicy.browsePipReady(true,false,false,true,true,1920,false))
 }
}
