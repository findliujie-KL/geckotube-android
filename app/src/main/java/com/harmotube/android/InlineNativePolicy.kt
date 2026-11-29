package com.harmotube.android
import java.net.URI
object InlineNativePolicy {
 fun eligible(url:String)=runCatching {val u=URI(url);u.scheme=="https" && u.host=="m.youtube.com" && u.userInfo==null && (u.port==-1 || u.port==443) && u.path=="/watch" && Regex("[A-Za-z0-9_-]{11}").matches(HdrBridge.videoId(url))}.getOrDefault(false)
 fun relativeSeekMs(positionMs:Long,durationMs:Long,direction:Int):Long {
  val base=positionMs.coerceAtLeast(0);val step=NativePlaybackPolicy.SEEK_INCREMENT_MS
  val target=if(direction<0)(base-step).coerceAtLeast(0) else if(base>Long.MAX_VALUE-step)Long.MAX_VALUE else base+step
  return if(durationMs>=0)target.coerceAtMost(durationMs) else target
 }
 fun seekMs(seconds:Double,durationMs:Long):Long? {
  if(!seconds.isFinite() || seconds<0 || seconds>604800)return null
  val target=(seconds*1000).toLong();return if(durationMs>=0)target.coerceAtMost(durationMs) else target
 }
}
