package com.harmotube.android
import androidx.media3.datasource.HttpUtil
import org.junit.Assert.*
import org.junit.Test
class MediaRangeBoundsTest {
 @Test fun initialRequestHasExplicitInclusiveEnd(){
  val n=MediaRangeBounds.length(1916173,0,-1)
  assertEquals(1916173L,n);assertEquals("bytes=0-1916172",HttpUtil.buildRangeRequestHeader(0,n))
 }
 @Test fun seeksKeepExactBytePositionAndEnd(){
  for(position in listOf(1L,500L,1999L)){
   val n=MediaRangeBounds.length(2000,position,-1)
   assertEquals(2000-position,n);assertEquals("bytes=$position-1999",HttpUtil.buildRangeRequestHeader(position,n))
  }
  assertEquals(100L,MediaRangeBounds.length(2000,500,100));assertEquals(500L,MediaRangeBounds.length(2000,1500,1000))
 }
 @Test fun eofAndInvalidPositionsDoNotInventARequest(){
  assertEquals(0L,MediaRangeBounds.length(2000,2000,-1))
  for(position in listOf(-1L,2001L))try{MediaRangeBounds.length(2000,position,-1);fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun missingSizePreservesOriginalSemantics(){
  assertEquals(-1L,MediaRangeBounds.length(0,0,-1));assertNull(HttpUtil.buildRangeRequestHeader(0,-1))
  assertEquals(100L,MediaRangeBounds.length(0,500,100))
 }
 @Test fun largeFilesCannotOverflowRangeEnd(){
  val n=MediaRangeBounds.length(Long.MAX_VALUE,Long.MAX_VALUE-5,-1)
  assertEquals(5L,n);assertTrue(MediaRangeBounds.matches("bytes ${Long.MAX_VALUE-5}-${Long.MAX_VALUE-1}/${Long.MAX_VALUE}",Long.MAX_VALUE-5,n,Long.MAX_VALUE))
  assertFalse(MediaRangeBounds.matches("bytes 0-1/2",Long.MAX_VALUE,2,0))
 }
 @Test fun partialResponseMustMatchRequestedOffsetsAndKnownSize(){
  assertTrue(MediaRangeBounds.matches("bytes 100-199/1000",100,100,1000))
  assertTrue(MediaRangeBounds.matches("bytes 100-199/*",100,100,1000))
  for(header in listOf(null,"bytes 0-99/1000","bytes 100-198/1000","bytes 100-199/2000","bytes 100-199/199","garbage","bytes 0-9999999999999999999999/*"))assertFalse(header,MediaRangeBounds.matches(header,100,100,1000))
 }
}
