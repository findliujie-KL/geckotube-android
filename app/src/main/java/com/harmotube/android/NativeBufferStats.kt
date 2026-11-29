package com.harmotube.android

/** Aggregate transfer counters only: never accepts a URL, video ID, title or account data. */
class NativeBufferStats(private val now:()->Long) {
 enum class Track {VIDEO,AUDIO}
 data class Sample(val intervalMs:Long,val videoBytes:Long,val audioBytes:Long,val videoActive:Int,val audioActive:Int,val videoIdleMs:Long,val audioIdleMs:Long)
 private var sampledAt=now()
 private val bytes=LongArray(2);private val active=IntArray(2);private val last=LongArray(2){-1}
 @Synchronized fun started(track:Track){active[track.ordinal]++}
 @Synchronized fun received(track:Track,count:Int){if(count>0){bytes[track.ordinal]+=count;last[track.ordinal]=now()}}
 @Synchronized fun ended(track:Track){val i=track.ordinal;active[i]=(active[i]-1).coerceAtLeast(0)}
 @Synchronized fun sample():Sample {
  val time=now();fun idle(i:Int)=if(last[i]<0)-1 else (time-last[i]).coerceAtLeast(0)
  val result=Sample((time-sampledAt).coerceAtLeast(0),bytes[0],bytes[1],active[0],active[1],idle(0),idle(1));sampledAt=time;bytes.fill(0);return result
 }
}
