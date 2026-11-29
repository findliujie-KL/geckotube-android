package com.harmotube.android

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.os.*
import android.util.Rational
import android.view.*
import android.widget.*
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView

/** The Activity only presents video; NativePlaybackService owns playback. */
@UnstableApi
class NativeHdrActivity:Activity() {
    private val app get()=application as HarmoApplication
    private var service:NativePlaybackService?=null
    private lateinit var view:PlayerView
    private lateinit var bar:LinearLayout
    private lateinit var status:TextView
    private var bound=false
    private var returned=false
    private var foreground=false
    private var enteringPip=false
    private var controlsVisible=true
    private var qualityDialog:AlertDialog?=null
    private val prefs get()=getSharedPreferences("settings",MODE_PRIVATE)
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private val connection=object:ServiceConnection {
        override fun onServiceConnected(name:ComponentName?,binder:IBinder?) {
            service=(binder as NativePlaybackService.LocalBinder).service
            view.player=service?.player;service?.onChanged={update()};update()
        }
        override fun onServiceDisconnected(name:ComponentName?){view.player=null;service=null;finish()}
    }
    private val levelGesture by lazy { PlayerLevelGesture(this) }
    override fun dispatchTouchEvent(event:MotionEvent):Boolean {
        if (::view.isInitialized && !enteringPip) {
            levelGesture.dispatch(event, { PlayerLevelGesture.nativeBounds(view) }) { super.dispatchTouchEvent(it) }?.let { return it }
        }
        return super.dispatchTouchEvent(event)
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val request=app.hdr.active
        if(request==null || !app.hdr.valid(request)){finish();return}
        val root=FrameLayout(this).apply {setBackgroundColor(Color.BLACK)}
        bar=LinearLayout(this).apply {setBackgroundColor(Color.argb(180,0,0,0))}
        bar.addView(Button(this).apply {text="‹";contentDescription="Return to the YouTube web player";setOnClickListener {returnToBrowser(false)}},LinearLayout.LayoutParams(dp(48),dp(48)))
        status=TextView(this).apply {text="Opening video…";setTextColor(Color.WHITE);gravity=Gravity.CENTER_VERTICAL}
        bar.addView(status,LinearLayout.LayoutParams(0,dp(48),1f))
        view=InlineGesturePlayerView(this) { direction ->
            val s = service
            if (s == null || enteringPip || isInPictureInPictureMode || s.player.mediaItemCount == 0) false
            else {
                s.seekTo(InlineNativePolicy.relativeSeekMs(s.player.currentPosition, s.player.duration, direction))
                true
            }
        }.apply {setBackgroundColor(Color.BLACK);controllerShowTimeoutMs=4000;resizeMode=androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT}
        NativeExtras.attach(view,app,::chooseQuality,::chooseSpeed)
        root.addView(view,FrameLayout.LayoutParams(-1,-1))
        root.addView(bar,FrameLayout.LayoutParams(-1,dp(48),Gravity.TOP))
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener {visibility ->
            controlsVisible=visibility==View.VISIBLE;syncPipControls()
        })
        setContentView(root)
        view.addOnLayoutChangeListener {_,_,_,_,_,_,_,_,_ ->updatePip()}
        val intent=Intent(this,NativePlaybackService::class.java)
        startForegroundService(intent);bound=bindService(intent,connection,Context.BIND_AUTO_CREATE)
    }
    private fun update(){
        val s=service ?: return
        if(app.hdr.active==null){returned=true;finish();return}
        if(s.failed){Toast.makeText(this,"GeckoTube player unavailable. Continuing in the YouTube web player.",Toast.LENGTH_LONG).show();returnToBrowser(true);return}
        status.text=s.status
        view.keepScreenOn=s.player.isPlaying;syncPipControls();updatePip()
    }
    private fun chooseSpeed(){
        val s=service ?: return
        val speeds=floatArrayOf(0.25f,0.5f,0.75f,1f,1.25f,1.5f,1.75f,2f)
        qualityDialog?.dismiss();qualityDialog=AlertDialog.Builder(this).setTitle("Playback speed")
            .setSingleChoiceItems(speeds.map {if(it==1f)"Normal" else "${it}×"}.toTypedArray(),speeds.indexOfFirst {it==s.player.playbackParameters.speed}){d,i->s.player.setPlaybackSpeed(speeds[i]);d.dismiss()}
            .setNegativeButton("Close",null).show()
    }
    private fun chooseQuality(){
        if(enteringPip || isInPictureInPictureMode)return
        val s=service ?: return
        val options=s.streams
        qualityDialog?.dismiss()
        qualityDialog=AlertDialog.Builder(this).setTitle("Video resolution")
            .setSingleChoiceItems(options.map {"${it.height}p ${if(it.hdr)"HDR" else "SDR"}"}.toTypedArray(),options.indexOfFirst {it.height==s.selectedHeight}) {dialog,index ->
                s.switchQuality(options[index].height);dialog.dismiss()
            }.setNegativeButton("Cancel",null).show()
    }
    private fun pipParams():PictureInPictureParams {
        val p=service?.player
        val size=p?.videoSize
        val ratio=NativePlaybackPolicy.pipRatio(size?.width ?: 0,size?.height ?: 0,size?.pixelWidthHeightRatio ?: 1f)
        // Keep rounded ratios strictly inside Android's limits for very tall/wide sources.
        val safeRatio=ratio.coerceIn(1f/2.38f,2.38f)
        val b=PictureInPictureParams.Builder().setAspectRatio(Rational((safeRatio*10000).toInt(),10000))
        val rect=Rect();if(view.getGlobalVisibleRect(rect))b.setSourceRectHint(rect)
        if(Build.VERSION.SDK_INT>=31)b.setAutoEnterEnabled(!returned && prefs.getBoolean("native_pip",true) && p?.playWhenReady==true && p.playbackState!=Player.STATE_ENDED)
        return b.build()
    }
    private fun updatePip(){
        if(!isFinishing && ::view.isInitialized && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))runCatching {setPictureInPictureParams(pipParams())}
    }
    private fun syncPipControls(){
        if(!::view.isInitialized)return
        val hide=enteringPip || isInPictureInPictureMode
        bar.visibility=if(hide || !controlsVisible)View.GONE else View.VISIBLE
        if(view.useController==hide)view.useController=!hide
        if(hide){(view as? InlineGesturePlayerView)?.clearSeekHint();view.hideController();qualityDialog?.dismiss();qualityDialog=null}
    }
    override fun onUserLeaveHint(){
        super.onUserLeaveHint()
        if(prefs.getBoolean("native_pip",true) && service?.player?.playWhenReady==true && !returned){
            enteringPip=true;syncPipControls()
            if(Build.VERSION.SDK_INT<31){
                val entered=runCatching {enterPictureInPictureMode(pipParams())}.getOrDefault(false)
                if(!entered){enteringPip=false;syncPipControls()}
            }
        }
    }
    override fun onPictureInPictureUiStateChanged(state:PictureInPictureUiState){
        super.onPictureInPictureUiStateChanged(state)
        if(Build.VERSION.SDK_INT>=35 && state.isTransitioningToPip){enteringPip=true;syncPipControls()}
    }
    override fun onPictureInPictureModeChanged(on:Boolean,config:Configuration){
        super.onPictureInPictureModeChanged(on,config)
        enteringPip=on;syncPipControls()
    }
    override fun onResume(){
        super.onResume()
        if(!isInPictureInPictureMode){enteringPip=false;syncPipControls()}
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus && !isInPictureInPictureMode){enteringPip=false;syncPipControls()}
        if(hasFocus && !isFinishing && !isInPictureInPictureMode)window.decorView.windowInsetsController?.let {
            it.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;it.hide(WindowInsets.Type.systemBars())
        }
    }
    private fun returnToBrowser(failure:Boolean){
        if(returned)return
        returned=true;updatePip()
        service?.finishPlayback(failure && foreground,failure)
        if(service==null)app.hdr.active?.let {app.hdr.release(it,it.position,false,false)}
        finish()
    }
    @Deprecated("Native player back") override fun onBackPressed(){returnToBrowser(false)}
    override fun onStart(){super.onStart();foreground=true}
    override fun onStop(){
        levelGesture.reset()
        foreground=false
        if(!isInPictureInPictureMode && !prefs.getBoolean("native_background",true))service?.player?.pause()
        super.onStop()
    }
    override fun onDestroy(){
        qualityDialog?.dismiss();qualityDialog=null
        if(::view.isInitialized)view.player=null
        service?.onChanged=null
        if(isFinishing && !returned)service?.finishPlayback(false,false)
        if(bound)unbindService(connection)
        service=null;super.onDestroy()
    }
}
