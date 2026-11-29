package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class NativeBufferStatsTest {
 @Test fun separatesTracksAndSamplesOnlyNewBytes(){
  var time=1000L;val stats=NativeBufferStats{time}
  stats.started(NativeBufferStats.Track.VIDEO);stats.started(NativeBufferStats.Track.AUDIO)
  stats.received(NativeBufferStats.Track.VIDEO,100);stats.received(NativeBufferStats.Track.AUDIO,20)
  time+=5000;val first=stats.sample();assertEquals(5000L,first.intervalMs);assertEquals(100L,first.videoBytes);assertEquals(20L,first.audioBytes);assertEquals(1,first.videoActive);assertEquals(5000L,first.videoIdleMs)
  stats.ended(NativeBufferStats.Track.AUDIO);stats.received(NativeBufferStats.Track.VIDEO,30)
  val second=stats.sample();assertEquals(30L,second.videoBytes);assertEquals(0L,second.audioBytes);assertEquals(0,second.audioActive);assertEquals(1,second.videoActive);assertEquals(0L,second.videoIdleMs)
 }
 @Test fun absentAndInvalidTransfersDoNotInventThroughput(){
  val stats=NativeBufferStats{1000};stats.received(NativeBufferStats.Track.VIDEO,-1);stats.ended(NativeBufferStats.Track.AUDIO)
  val s=stats.sample();assertEquals(0L,s.videoBytes);assertEquals(-1L,s.videoIdleMs);assertEquals(0,s.audioActive)
 }
}
