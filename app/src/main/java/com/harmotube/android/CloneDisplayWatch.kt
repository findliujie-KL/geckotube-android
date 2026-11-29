package com.harmotube.android

import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import org.mozilla.geckoview.GeckoView

/** Attachment/layout/pre-draw retries; no polling timer, frame gate or source-page load. */
class CloneDisplayWatch(
 private val view:GeckoView,
 private val currentRequest:()->Boolean,
 private val currentView:()->Boolean,
 private val currentSession:()->Boolean,
 private val initialize:(Int,Int)->Boolean,
 private val report:(PipDiagnostics.Stage)->Unit,
):View.OnAttachStateChangeListener,View.OnLayoutChangeListener,ViewTreeObserver.OnPreDrawListener {
 private val state=CloneDisplayWatchState()
 private val handler=Handler(Looper.getMainLooper())
 private var stopped=false
 private var queued=false
 private var tree:ViewTreeObserver?=null
 private val reported=mutableSetOf<PipDiagnostics.Stage>()
 private fun note(stage:PipDiagnostics.Stage){if(reported.add(stage))report(stage)}
 private val check=Runnable {queued=false;inspect()}
 init {
  view.addOnAttachStateChangeListener(this);view.addOnLayoutChangeListener(this)
  if(view.isAttachedToWindow)bindTree()
  note(PipDiagnostics.Stage.DisplayWatchStarted);checkSoon()
 }
 fun checkSoon(){if(!stopped && !queued){queued=true;handler.post(check)}}
 private fun inspect(){
  if(stopped)return
  when(state.poll(currentRequest(),currentView(),currentSession(),view.isAttachedToWindow,view.width,view.height)){
   CloneDisplayWatchState.Decision.Stopped -> Unit
   CloneDisplayWatchState.Decision.StaleRequest -> {note(PipDiagnostics.Stage.DisplayStaleRequest);close()}
   CloneDisplayWatchState.Decision.StaleView -> {note(PipDiagnostics.Stage.DisplayStaleView);close()}
   CloneDisplayWatchState.Decision.StaleSession -> {note(PipDiagnostics.Stage.DisplayStaleSession);close()}
   CloneDisplayWatchState.Decision.WaitAttach -> note(PipDiagnostics.Stage.DisplayAwaitingAttach)
   CloneDisplayWatchState.Decision.WaitSize -> note(PipDiagnostics.Stage.DisplayZeroSize)
   CloneDisplayWatchState.Decision.Initialize -> {
    val accepted=initialize(view.width,view.height)
    state.finish(accepted)
    if(accepted)close()
   }
  }
 }
 private fun bindTree(){
  val next=view.viewTreeObserver
  if(tree===next)return
  unbindTree()
  if(next.isAlive){tree=next;next.addOnPreDrawListener(this)}
 }
 private fun unbindTree(){tree?.takeIf {it.isAlive}?.removeOnPreDrawListener(this);tree=null}
 override fun onViewAttachedToWindow(v:View){if(!stopped){bindTree();checkSoon()}}
 override fun onViewDetachedFromWindow(v:View){unbindTree();checkSoon()}
 override fun onLayoutChange(v:View,l:Int,t:Int,r:Int,b:Int,ol:Int,ot:Int,or:Int,ob:Int){checkSoon()}
 override fun onPreDraw():Boolean {checkSoon();return true}
 fun close(){
  if(stopped)return
  stopped=true;state.stop();handler.removeCallbacks(check);queued=false
  view.removeOnAttachStateChangeListener(this);view.removeOnLayoutChangeListener(this);unbindTree()
  note(PipDiagnostics.Stage.DisplayWatchStopped)
 }
}
