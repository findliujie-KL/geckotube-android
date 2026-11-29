package com.harmotube.android

/** Bounded, thread-safe counters only. Never holds a lock while the data source reads. */
class MediaReadTrace(private val now:()->Long) {
 private var generation=0L
 private var phase="closed"
 private var since=0L
 private var calls=0L;private var completed=0L;private var bytes=0L
 private var requested=0;private var maxRead=0L;private var maxGap=0L
 @Synchronized fun begin(){generation++;phase="opening";since=now();calls=0;completed=0;bytes=0;requested=0;maxRead=0;maxGap=0}
 @Synchronized fun ready(){if(phase=="opening"){phase="idle";since=now()}}
 @Synchronized fun start(length:Int):Long {
  if(phase=="idle")maxGap=maxOf(maxGap,now()-since)
  calls++;requested=length;phase="reading";since=now();return generation
 }
 @Synchronized fun finish(token:Long,count:Int){
  if(token!=generation || phase!="reading")return
  maxRead=maxOf(maxRead,now()-since);completed++;if(count>0)bytes+=count
  phase=if(count<0)"eof" else "idle";since=now()
 }
 @Synchronized fun failed(){phase="error";since=now()}
 @Synchronized fun closing(){phase="closing";since=now()}
 @Synchronized fun closed(){phase="closed";since=now();generation++}
 @Synchronized fun snapshot():String {
  val age=(now()-since).coerceAtLeast(0)
  return "phase=$phase phase_ms=$age read_calls=$calls completed_reads=$completed read_bytes=$bytes requested_bytes=$requested max_read_ms=$maxRead max_idle_ms=$maxGap"
 }
}
