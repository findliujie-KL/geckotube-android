package com.harmotube.android

/** Wait for a current attached/sized view; never reopen a completed or stopped binding. */
class CloneDisplayWatchState {
 enum class Decision {Stopped,StaleRequest,StaleView,StaleSession,WaitAttach,WaitSize,Initialize}
 private var stopped=false
 private var initializing=false
 fun poll(request:Boolean,view:Boolean,session:Boolean,attached:Boolean,width:Int,height:Int):Decision {
  if(stopped || initializing)return Decision.Stopped
  if(!request)return Decision.StaleRequest
  if(!view)return Decision.StaleView
  if(!session)return Decision.StaleSession
  if(!attached)return Decision.WaitAttach
  if(width<=0 || height<=0)return Decision.WaitSize
  initializing=true;return Decision.Initialize
 }
 fun finish(success:Boolean){if(stopped)return;initializing=false;if(success)stopped=true}
 fun stop(){stopped=true;initializing=false}
}
