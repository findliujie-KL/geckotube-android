package com.harmotube.android

/** Cancel the site hold at a small downward slop; commit a deliberate drag only on release. */
class PipDragGesture(private val cancelDistance:Float,private val commitDistance:Float) {
 private var x=0f;private var y=0f;private var valid=false
 var claimed=false;private set
 fun begin(px:Float,py:Float){x=px;y=py;valid=true;claimed=false}
 fun move(px:Float,py:Float):Boolean {
  if(!valid || claimed || !VideoSwipePolicy.downward(px-x,py-y,cancelDistance))return false
  claimed=true;return true
 }
 fun invalidate(){valid=false}
 fun release(px:Float,py:Float,cancelled:Boolean):Boolean {
  val commit=valid && claimed && !cancelled && VideoSwipePolicy.downward(px-x,py-y,commitDistance)
  valid=false;claimed=false;return commit
 }
}
