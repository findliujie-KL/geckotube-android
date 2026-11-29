package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class MediaReadTraceTest {
 @Test fun distinguishesWaitingReadFromMissingConsumerDemand(){
  var time=0L;val trace=MediaReadTrace {time};trace.begin();time=50;trace.ready()
  time=100;val token=trace.start(8192);time=5100
  assertTrue(trace.snapshot().contains("phase=reading phase_ms=5000"))
  trace.finish(token,1024);time=10100
  assertTrue(trace.snapshot().contains("phase=idle phase_ms=5000"))
  assertTrue(trace.snapshot().contains("read_calls=1 completed_reads=1 read_bytes=1024"))
  assertTrue(trace.snapshot().contains("max_read_ms=5000"))
 }
 @Test fun reopeningResetsCountersAndIgnoresOldCompletion(){
  var time=0L;val trace=MediaReadTrace {time};trace.begin();trace.ready();val old=trace.start(100)
  trace.closing();trace.closed();trace.begin();trace.ready();val current=trace.start(200)
  trace.finish(old,100);assertTrue(trace.snapshot().contains("phase=reading"))
  time=20;trace.finish(current,200);assertTrue(trace.snapshot().contains("read_bytes=200"))
 }
 @Test fun openingEofErrorsAndCloseAreNotReportedAsDemandGaps(){
  val trace=MediaReadTrace {0};trace.begin();assertTrue(trace.snapshot().contains("phase=opening"))
  trace.ready();val token=trace.start(1);trace.finish(token,-1);assertTrue(trace.snapshot().contains("phase=eof"))
  trace.failed();assertTrue(trace.snapshot().contains("phase=error"));trace.closing();assertTrue(trace.snapshot().contains("phase=closing"))
  trace.closed();assertTrue(trace.snapshot().contains("phase=closed"))
 }
}
