package com.harmotube.android

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/** A separate task owns only the cloned presentation; MainActivity remains the browser. */
class BrowserPipActivity:AppCompatActivity(),GeckoClonePip.Host {
    private val app get()=application as HarmoApplication
    private lateinit var frame:FrameLayout
    private var view:GeckoView?=null
    private var displayWatch:CloneDisplayWatch?=null
    private var entered=false
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        frame=CloneVideoFrame(this){app.clonePip.state?.aspect ?: (16.0/9)}.apply {setBackgroundColor(Color.BLACK)};setContentView(frame)
        if(!app.clonePip.browsing || app.clonePip.player==null){finish();return}
        app.clonePip.bind(this,separate=true)
    }
    override fun showClone(session:GeckoSession){
        if(view?.session===session)return
        displayWatch?.close();displayWatch=null
        view?.let {it.releaseSession();frame.removeView(it)}
        view=GeckoView(this).also {v ->
            v.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW);v.coverUntilFirstPaint(Color.TRANSPARENT)
            v.setSession(session);session.compositorController.setClearColor(Color.BLACK)
            frame.addView(v,FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT))
            displayWatch=app.clonePip.watchDisplay(v,session){view===v}
        }
    }
    private fun params():PictureInPictureParams {
        val ratio=(app.clonePip.state?.aspect ?: 16.0/9).coerceIn(1.0/2.38,2.38)
        return PictureInPictureParams.Builder().setAspectRatio(Rational((ratio*10000).toInt(),10000)).apply {
            if(Build.VERSION.SDK_INT>=31)setAutoEnterEnabled(true).setSeamlessResizeEnabled(false)
        }.build()
    }
    override fun onResume(){
        super.onResume()
        if(entered && !isInPictureInPictureMode){returnToBrowser();return}
        if(!entered){entered=true;if(!runCatching {enterPictureInPictureMode(params())}.getOrDefault(false)){app.clonePip.androidEntryRejected();app.clonePip.close(false);finish()}}
    }
    override fun onPictureInPictureModeChanged(on:Boolean,config:Configuration){
        super.onPictureInPictureModeChanged(on,config)
        displayWatch?.checkSoon()
        app.clonePip.notifyMode(on)
        if(on){
            app.retainedHome.pipShown()
            // Bring the existing browser task back; do not navigate its page or minimize it.
            startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }
    private fun returnToBrowser(){
        val restoring=app.retainedHome.focusPipSource()
        app.clonePip.close(false,restoringSource=restoring)
        startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));finish()
    }
    override fun cloneReady(){runCatching {setPictureInPictureParams(params())}}
    override fun cloneClosed(){displayWatch?.close();displayWatch=null;view?.releaseSession();view=null;finish()}
    override fun cloneFailed(){Toast.makeText(this,"The YouTube web player could not open picture-in-picture.",Toast.LENGTH_LONG).show()}
    override fun sourceVisible()=false
    override fun onStop(){
        if(!isChangingConfigurations && entered && app.clonePip.ownsWindow(this)){
            if(PipStopPolicy.preserve(this))android.util.Log.i("HarmoPip","screen_hidden_keep_playback host=browse")
            else app.clonePip.dismiss()
        }
        super.onStop()
    }
    override fun onDestroy(){
        val owns=app.clonePip.ownsWindow(this)
        displayWatch?.close();displayWatch=null
        view?.releaseSession();view=null;app.clonePip.unbind(this)
        if(!isChangingConfigurations && owns && app.clonePip.browsing)app.clonePip.dismiss()
        super.onDestroy()
    }
}
