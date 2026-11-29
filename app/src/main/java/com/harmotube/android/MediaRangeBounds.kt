package com.harmotube.android

/** Inclusive HTTP range arithmetic; no addresses, accounts or Android runtime needed. */
object MediaRangeBounds {
 fun length(total:Long,position:Long,requested:Long):Long {
  require(position>=0 && (requested==-1L || requested>0))
  if(total<=0)return requested
  require(position<=total)
  val remaining=total-position
  return if(requested==-1L)remaining else minOf(requested,remaining)
 }
 fun matches(header:String?,position:Long,length:Long,total:Long):Boolean {
  if(length<=0 || position<0 || position>Long.MAX_VALUE-length)return false
  val m=Regex("bytes ([0-9]+)-([0-9]+)/([*]|[0-9]+)",RegexOption.IGNORE_CASE).matchEntire(header?.trim().orEmpty()) ?: return false
  val start=m.groupValues[1].toLongOrNull() ?: return false
  val end=m.groupValues[2].toLongOrNull() ?: return false
  val size=m.groupValues[3].takeUnless {it=="*"}?.toLongOrNull()
  return start==position && end==position+length-1 &&
   (m.groupValues[3]=="*" || (size!=null && size>end && (total<=0 || total==size)))
 }
}
