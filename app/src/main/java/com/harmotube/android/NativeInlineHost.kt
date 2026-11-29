package com.harmotube.android

import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.*
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.IBinder
import android.util.Rational
import android.view.*
import android.widget.*
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.*
import mozilla.components.browser.state.selector.selectedTab

/** One SurfaceView presentation for the existing service-owned player; no second decoder/resolver. */
@UnstableApi
class NativeInlineHost(private val activity:Activity,private val foldOrientation:FoldOrientation,private val app:HarmoApplication,
 private val frame:FrameLayout,private val browser:View,private val scope:CoroutineScope,
 private val presentation:(Boolean,Boolean)->Unit,private val fallback:()->Unit,private val changed:()->Unit) {
 private var request:HdrBridge.Request?=null
 private var service:NativePlaybackService?=null
 private var root:FrameLayout?=null
 private var playerView:PlayerView?=null
 private var dialog:AlertDialog?=null
 private var region:PlayerRegion?=null
 private var webOccluded=false
 private var obscured=false
 private var bound=false
 private var startJob:Job?=null
 private var geometryJob:Job?=null
 private var browseJob:Job?=null
 private var savedOrientation=ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
 private var pipSeen=false
 var expanded=false;private set
 var inPip=false;private set
 var browsingPip=false;private set
 var browsingPipShown=false;private set
 private var homeAfterPip=false
 private var homeAfterPipForceRoot=true
 val active get()=request!=null
 private val prefs get()=activity.getSharedPreferences("settings",0)
 private val listener:()->Unit={update()}
 private fun dp(n:Int)=(n*activity.resources.displayMetrics.density).toInt()
 private val connection=object:ServiceConnection {
  override fun onServiceConnected(name:ComponentName?,binder:IBinder?){
   if(!bound || !active)return
   val next=(binder as NativePlaybackService.LocalBinder).service
   if(next.request?.token!=request?.token || next.isClosing){handoff();return}
   service=next;playerView?.player=next.player;next.onChanged=listener;update()
  }
  override fun onServiceDisconnected(name:ComponentName?){service=null;if(active)stop(false)}
 }
 init {frame.addOnLayoutChangeListener {_,_,_,_,_,_,_,_,_->if(active)layout()}}
 fun start(r:HdrBridge.Request):Boolean {
  if(active)return request?.token==r.token
  val tab=app.store.state.selectedTab
  if(tab?.id!=r.tabId || !InlineNativePolicy.eligible(tab.content.url))return false
  try {
   request=r;app.nativeInlineToken=r.token;region=null;webOccluded=false
   root=FrameLayout(activity).apply {setBackgroundColor(Color.BLACK);visibility=View.INVISIBLE}
   playerView=InlineGesturePlayerView(activity) { direction -> seekRelative(direction) }.apply {setBackgroundColor(Color.BLACK);controllerShowTimeoutMs=3500;resizeMode=androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT}
   val surface=playerView?.videoSurfaceView as? SurfaceView ?: error("HDR surface unavailable")
   surface.setZOrderMediaOverlay(true)
   NativeExtras.attach(playerView!!,app,::chooseQuality,::chooseSpeed)
   root!!.addView(playerView,FrameLayout.LayoutParams(-1,-1))
   playerView!!.apply {
    setShowPreviousButton(false);setShowNextButton(false)
    setShowRewindButton(true);setShowFastForwardButton(true)
    setFullscreenButtonClickListener { on -> fullscreen(on) }
   }
   frame.addView(root,FrameLayout.LayoutParams(-1,dp(240)))
   app.hdr.nativeInlineCommand(r,"enter")
   startJob=scope.launch {
    try {
     check(withTimeoutOrNull(3000){while(app.nativePlaybackService?.isClosing==true)delay(25);true}==true)
     if(request?.token!=r.token || !app.hdr.valid(r))return@launch
     val intent=Intent(activity,NativePlaybackService::class.java)
     activity.startForegroundService(intent);bound=activity.bindService(intent,connection,Context.BIND_AUTO_CREATE)
     if(!bound)handoff()
    }catch(e:CancellationException){throw e}catch(_:Exception){if(request?.token==r.token)handoff()}
   }
   geometryJob=scope.launch {delay(2500);if(request?.token==r.token && region==null)handoff()}
   android.util.Log.i("HarmoInline","surface=SurfaceView mode=inline")
   changed();return true
  }catch(_:Exception){cleanup(false);return false}
 }
 fun resumeOwner(){val r=app.hdr.active ?: return;if(!active&&app.nativeInlineToken==r.token)start(r)}
 fun geometry(r:PlayerRegion,occluded:Boolean){if(!active)return;region=r;webOccluded=occluded;layout()}
 fun obscure(value:Boolean){obscured=value;layout()}
 fun reconcile(){val r=request ?: return;if(!app.hdr.valid(r) || (!browsingPip && app.store.state.selectedTabId!=r.tabId))stop(false)}
 private fun update(){
  val r=request ?: return;val s=service ?: return
  if(!app.hdr.valid(r)){stop(false);return}
  if(s.failed){val old=s;cleanup(false);old.finishPlayback(true,true);return}
  playerView?.keepScreenOn=s.player.isPlaying;layout();changed()
 }
 fun layout(){
  val host=root ?: return
  if(browsingPip){host.visibility=View.INVISIBLE;return}
  fun bounds(w:Int,h:Int,l:Int=0,t:Int=0){val old=host.layoutParams as? FrameLayout.LayoutParams;if(old?.width!=w||old.height!=h||old.leftMargin!=l||old.topMargin!=t)host.layoutParams=FrameLayout.LayoutParams(w,h).apply {leftMargin=l;topMargin=t}}
  if(expanded||inPip){bounds(-1,-1);host.visibility=if(obscured&&!inPip)View.INVISIBLE else View.VISIBLE;return}
  val b=IntArray(2);val f=IntArray(2);browser.getLocationInWindow(b);frame.getLocationInWindow(f)
  val rect=region?.bounds(b[0]-f[0],b[1]-f[1],browser.width,browser.height)
  if(rect==null || webOccluded || obscured){host.visibility=View.INVISIBLE;return}
  bounds(rect[2]-rect[0],rect[3]-rect[1],rect[0],rect[1])
  host.visibility=View.VISIBLE
 }
 fun fullscreen(on:Boolean){
  if(!active || inPip || expanded==on)return
  if(on){savedOrientation=foldOrientation.playerRequest;foldOrientation.playerRequest=ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE}
  else foldOrientation.playerRequest=savedOrientation
  expanded=on;playerView?.setFullscreenButtonState(on);presentation(expanded,inPip);layout()
 }
 private fun chooseSpeed(){
  val s=service ?: return;if(inPip)return
  val speeds=floatArrayOf(0.25f,0.5f,0.75f,1f,1.25f,1.5f,1.75f,2f)
  dialog?.dismiss();dialog=AlertDialog.Builder(activity).setTitle("Playback speed")
   .setSingleChoiceItems(speeds.map {if(it==1f)"Normal" else "${it}×"}.toTypedArray(),speeds.indexOfFirst {it==s.player.playbackParameters.speed}){d,i->s.player.setPlaybackSpeed(speeds[i]);d.dismiss()}
   .setNegativeButton("Cancel",null).show()
 }
 private fun seekRelative(direction:Int):Boolean {
  val s=service ?: return false;if(inPip || s.player.mediaItemCount==0)return false
  s.seekTo(InlineNativePolicy.relativeSeekMs(s.player.currentPosition,s.player.duration,direction));return true
 }
 private fun chooseQuality(){
  val s=service ?: return;if(inPip || s.streams.isEmpty())return
  dialog?.dismiss();dialog=AlertDialog.Builder(activity).setTitle("Video resolution")
   .setSingleChoiceItems(s.streams.map {"${it.height}p ${if(it.hdr)"HDR" else "SDR"}"}.toTypedArray(),s.streams.indexOfFirst {it.height==s.selectedHeight}){d,i->s.switchQuality(s.streams[i].height);d.dismiss()}.setNegativeButton("Cancel",null).show()
 }
 fun seek(seconds:Double){val s=service ?: return;InlineNativePolicy.seekMs(seconds,s.player.duration)?.let {s.seekTo(it)}}
 fun pipParams():PictureInPictureParams {
  val p=service?.player;val size=p?.videoSize;val ratio=NativePlaybackPolicy.pipRatio(size?.width?:0,size?.height?:0,size?.pixelWidthHeightRatio?:1f).coerceIn(1f/2.38f,2.38f)
  return PictureInPictureParams.Builder().setAspectRatio(Rational((ratio*10000).toInt(),10000)).apply {
   val rect=Rect();if(!inPip&&root?.getGlobalVisibleRect(rect)==true)setSourceRectHint(rect)
   if(Build.VERSION.SDK_INT>=31)setAutoEnterEnabled(!browsingPip && prefs.getBoolean("native_pip",true) && canPip()).setSeamlessResizeEnabled(false)
  }.build()
 }
 fun canPip()=active && service?.player?.let {it.playWhenReady && it.playbackState!=Player.STATE_ENDED}==true
 fun preparePip(){if(!canPip())return;inPip=true;dialog?.dismiss();(playerView as? InlineGesturePlayerView)?.clearSeekHint();playerView?.useController=false;presentation(expanded,true);layout()}
 fun pip(on:Boolean){
  if(!active)return
  if(on)pipSeen=true
  inPip=on;if(on)(playerView as? InlineGesturePlayerView)?.clearSeekHint();playerView?.useController=!on
  if(!on)playerView?.showController()
  presentation(expanded,on);layout()
 }
 fun resumed(){if(active&&!activity.isInPictureInPictureMode){pip(false);pipSeen=false}}
 fun userLeave(){if(browsingPip || !prefs.getBoolean("native_pip",true))return;if(canPip()){preparePip();if(Build.VERSION.SDK_INT<31&&!activity.enterPictureInPictureMode(pipParams()))pip(false)}}
 fun stopped(changing:Boolean,systemPip:Boolean){
  if(!active||changing||browsingPip)return
  if((pipSeen || systemPip) && PipStopPolicy.preserve(activity))return
  if(pipSeen&&!systemPip){stop(false);return}
  if(!systemPip&&!prefs.getBoolean("native_background",true))service?.player?.pause()
 }
 fun levelBounds() = if (obscured || webOccluded && !expanded || inPip || browsingPip) null else PlayerLevelGesture.nativeBounds(playerView)
 fun containsScreenPoint(x:Float,y:Float):Boolean {
  val r=Rect();return active && !expanded && !browsingPip && root?.getGlobalVisibleRect(r)==true && r.contains(x.toInt(),y.toInt())
 }
 fun requestNativeBrowsePip(goHome:Boolean=false,forceRoot:Boolean=true):Boolean {
  val p=service?.player ?: return false
  if(!NativePlaybackPolicy.browsePipReady(active,expanded,browsingPip,canPip(),p.playbackState==Player.STATE_READY,p.videoSize.width,playerView!=null))return false
  browsingPip=true;browsingPipShown=false;homeAfterPip=goHome;homeAfterPipForceRoot=forceRoot;app.nativePipHost=this;android.util.Log.i("HarmoNativePip","requested");changed()
  return try {
   activity.startActivity(Intent(activity,NativeBrowsePipActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
   browseJob=scope.launch {delay(5000);if(browsingPip && !browsingPipShown){
    val window=app.nativePipActivity
    if(window!=null)window.failFromHost() else {returnFromBrowsePip(null);Toast.makeText(activity,"The GeckoTube player could not open picture-in-picture.",Toast.LENGTH_SHORT).show()}
   }}
   true
  }
  catch(_:Exception){browsingPip=false;homeAfterPip=false;app.nativePipHost=null;changed();false}
 }
 fun attachBrowsePip(target:PlayerView):Boolean {
  val p=service?.player ?: return false;val source=playerView ?: return false
  if(!browsingPip || !active || !app.hdr.valid(request ?: return false))return false
  PlayerView.switchTargetView(p,source,target)
  // Playback is attached to the PiP view; reveal Home beneath the window transition.
  if(homeAfterPip){homeAfterPip=false;app.retainedHome.showHome(forceRoot=homeAfterPipForceRoot)}
  return true
 }
 fun browsePipShown(){
  if(!browsingPip)return
  browseJob?.cancel();browseJob=null;browsingPipShown=true;request?.let {app.hdr.nativeInlineCommand(it,"browse")};layout()
  if(homeAfterPip){homeAfterPip=false;app.retainedHome.showHome(forceRoot=homeAfterPipForceRoot)}
  app.hdr.settingsChanged();changed()
 }
 fun returnFromBrowsePip(target:PlayerView?){
  if(!browsingPip)return
  val r=request;val p=service?.player
  if(p!=null && target!=null)PlayerView.switchTargetView(p,target,playerView)
  browseJob?.cancel();browseJob=null;browsingPip=false;browsingPipShown=false;homeAfterPip=false;if(app.nativePipHost===this)app.nativePipHost=null
  if(r==null || !app.hdr.valid(r)){stop(false);return}
  app.store.dispatch(mozilla.components.browser.state.action.TabListAction.SelectTabAction(r.tabId))
  app.hdr.nativeInlineCommand(r,"enter");app.hdr.settingsChanged();layout();changed()
 }
 fun browsePipClosed(){if(browsingPip)stop(false)}
 fun handoff(){if(!active)return;cleanup(false);fallback()}
 fun stop(resumeBrowser:Boolean){
  val r=request ?: return;val s=service ?: app.nativePlaybackService?.takeIf {it.request?.token==r.token}
  cleanup(false)
  if(s!=null)s.finishPlayback(resumeBrowser,false) else app.hdr.release(r,r.position,resumeBrowser,false)
 }
 private fun cleanup(keepOwner:Boolean){
  val r=request;request=null
  if(app.nativePipHost===this){app.nativePipHost=null;app.nativePipActivity?.finishFromHost();app.nativePipActivity=null}
  browseJob?.cancel();browseJob=null;browsingPip=false;browsingPipShown=false;homeAfterPip=false;startJob?.cancel();startJob=null;geometryJob?.cancel();geometryJob=null
  if(r!=null)app.hdr.nativeInlineCommand(r,"leave")
  if(!keepOwner&&app.nativeInlineToken==r?.token)app.nativeInlineToken=null
  dialog?.dismiss();dialog=null;playerView?.player=null
  if(service?.onChanged===listener)service?.onChanged=null
  if(bound){runCatching {activity.unbindService(connection)};bound=false};service=null
  root?.let {frame.removeView(it)};root=null;playerView=null;region=null
  if(expanded)foldOrientation.playerRequest=savedOrientation
  expanded=false;inPip=false;pipSeen=false;app.hdr.settingsChanged();presentation(false,false);changed()
 }
 fun destroy(changing:Boolean){if(!active)return;if(browsingPip)stop(false) else if(changing || !activity.isFinishing)cleanup(true) else stop(false)}
}
