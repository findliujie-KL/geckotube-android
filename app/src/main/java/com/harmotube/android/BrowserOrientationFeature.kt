package com.harmotube.android

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.WindowManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.Engine
import mozilla.components.concept.engine.activity.OrientationDelegate
import mozilla.components.concept.engine.mediasession.MediaSession
import mozilla.components.lib.state.ext.flowScoped

/** One owner for media orientation and page orientation requests; DOM fullscreen is authoritative. */
class BrowserOrientationFeature(private val activity:Activity,private val engine:Engine,private val store:BrowserStore,private val foldOrientation:FoldOrientation):OrientationDelegate {
    private var scope:CoroutineScope?=null
    private var saved:Int?=null
    private var pageLock:Int?=null
    private var currentTab:String?=null
    private fun supported()= !activity.isInMultiWindowMode && !(Build.VERSION.SDK_INT>=36 && activity.resources.configuration.smallestScreenWidthDp>=600)
    fun start(){
        engine.registerScreenOrientationDelegate(this)
        scope=store.flowScoped(dispatcher=Dispatchers.Main){flow ->
            flow.map {it.selectedTab?.let {t ->Info(t.id,t.content.fullScreen,t.mediaSessionState?.elementMetadata?.portrait,t.mediaSessionState?.playbackState==MediaSession.PlaybackState.PLAYING)}}
                .distinctUntilChanged().collect {info ->
                    if(info?.id!=currentTab){restore();currentTab=info?.id}
                    reconcile(info)
                }
        }
    }
    private data class Info(val id:String,val fullscreen:Boolean,val portrait:Boolean?,val playing:Boolean)
    private fun reconcile(info:Info?=store.state.selectedTab?.let {Info(it.id,it.content.fullScreen,it.mediaSessionState?.elementMetadata?.portrait,it.mediaSessionState?.playbackState==MediaSession.PlaybackState.PLAYING)}){
        if(info?.fullscreen!=true || !supported()){restore();return}
        if(saved==null)saved=foldOrientation.playerRequest
        val target=pageLock ?: BrowserOrientationPolicy.orientation(info.portrait)
        if(target!=null && foldOrientation.playerRequest!=target)foldOrientation.playerRequest=target
        if(info.playing)activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    override fun onOrientationLock(requestedOrientation:Int):OrientationDelegate.LockResult {
        if(store.state.selectedTab?.content?.fullScreen!=true || !supported())return OrientationDelegate.LockResult.NOT_SUPPORTED
        if(saved==null)saved=foldOrientation.playerRequest
        pageLock=requestedOrientation;reconcile();return OrientationDelegate.LockResult.SUCCESS
    }
    override fun onOrientationUnlock(){pageLock=null;reconcile()}
    private fun restore(){
        saved?.let {foldOrientation.playerRequest=it};saved=null;pageLock=null
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    fun stop(){scope?.cancel();scope=null;engine.unregisterScreenOrientationDelegate();restore();currentTab=null}
}
object BrowserOrientationPolicy {
    fun orientation(portrait:Boolean?):Int?=when(portrait){
        true -> ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        false -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        null -> null
    }
}
