package com.harmotube.android

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView

/** Separate video-only task presenting the existing service-owned Media3 player. */
@UnstableApi
class NativeBrowsePipActivity:AppCompatActivity() {
 private val app get()=application as HarmoApplication
 private var host:NativeInlineHost?=null
 private var view:PlayerView?=null
 private var attempted=false
 private var shown=false
 private var closing=false
 override fun onCreate(state:Bundle?){
  super.onCreate(state)
  val h=app.nativePipHost
  if(h==null || !h.browsingPip){finish();return}
  host=h;app.nativePipActivity=this
  val v=PlayerView(this).apply {setBackgroundColor(Color.BLACK);useController=false;resizeMode=androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT}
  NativeExtras.attach(v,app)
  view=v;setContentView(FrameLayout(this).apply {setBackgroundColor(Color.BLACK);addView(v,FrameLayout.LayoutParams(-1,-1))})
  if(!h.attachBrowsePip(v)){failed();return}
  android.util.Log.i("HarmoNativePip","player_attached")
 }
 private fun params():PictureInPictureParams {
  val p=app.nativePlaybackService?.player;val size=p?.videoSize
  val ratio=NativePlaybackPolicy.pipRatio(size?.width?:0,size?.height?:0,size?.pixelWidthHeightRatio?:1f).coerceIn(1f/2.38f,2.38f)
  return PictureInPictureParams.Builder().setAspectRatio(Rational((ratio*10000).toInt(),10000)).apply {if(Build.VERSION.SDK_INT>=31)setAutoEnterEnabled(false).setSeamlessResizeEnabled(false)}.build()
 }
 override fun onResume(){
  super.onResume()
  if(closing)return
  if(shown && !isInPictureInPictureMode){restore();return}
  if(!attempted){attempted=true;view?.post {
   if(!closing && !isFinishing && !runCatching {enterPictureInPictureMode(params())}.getOrDefault(false))failed()
  }}
 }
 override fun onPictureInPictureModeChanged(on:Boolean,config:Configuration){
  super.onPictureInPictureModeChanged(on,config)
  if(on && !closing){android.util.Log.i("HarmoNativePip","window_shown");shown=true;host?.browsePipShown();startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))}
 }
 private fun restore(){
  if(closing)return;closing=true
  android.util.Log.i("HarmoNativePip","restoring_inline");host?.returnFromBrowsePip(view);view?.player=null
  startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));finish()
 }
 private fun failed(){
  if(closing)return;Toast.makeText(this,"The GeckoTube player could not open picture-in-picture.",Toast.LENGTH_SHORT).show();restore()
 }
 fun failFromHost(){failed()}
 fun finishFromHost(){closing=true;view?.player=null;finish()}
 override fun onStop(){
  if(!closing && shown && !isChangingConfigurations && !PipStopPolicy.preserve(this)){android.util.Log.i("HarmoNativePip","window_closed");closing=true;view?.player=null;host?.browsePipClosed();finish()}
  super.onStop()
 }
 override fun onDestroy(){
  view?.player=null
  if(app.nativePipActivity===this)app.nativePipActivity=null
  if(!closing && !isChangingConfigurations)host?.browsePipClosed()
  host=null;view=null;super.onDestroy()
 }
}
