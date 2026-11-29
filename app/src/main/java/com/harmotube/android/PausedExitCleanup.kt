package com.harmotube.android

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.action.MediaSessionAction
import mozilla.components.concept.engine.mediasession.MediaSession

/** Release paused media only after all app windows have been out of view for five seconds. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PausedExitCleanup(private val app:HarmoApplication):Application.ActivityLifecycleCallbacks {
    private val visible=mutableSetOf<Activity>()
    private val handler=Handler(Looper.getMainLooper())
    private var pending:Runnable?=null
    private fun cancel(){pending?.let(handler::removeCallbacks);pending=null}
    override fun onActivityStarted(activity:Activity){visible.add(activity);cancel()}
    override fun onActivityStopped(activity:Activity){
        visible.remove(activity)
        if(visible.isNotEmpty() || activity.isChangingConfigurations)return
        cancel()
        val candidates=app.store.state.tabs.filter {it.mediaSessionState?.playbackState==MediaSession.PlaybackState.PAUSED}
            .associate {it.id to it.mediaSessionState?.controller}
        val native=app.nativePlaybackService?.takeIf {!it.isClosing && !it.player.playWhenReady}
        val task=Runnable {
            pending=null
            if(visible.isNotEmpty() || app.clonePip.active || app.browserPip!=null || app.nativePipActivity!=null)return@Runnable
            val releaseIds=mutableSetOf<String>()
            for((id,controller) in candidates){
                val tab=app.store.state.tabs.firstOrNull {it.id==id} ?: continue
                val media=tab.mediaSessionState ?: continue
                if(!PausedExitPolicy.release(false,false,media.playbackState==MediaSession.PlaybackState.PAUSED,media.controller===controller))continue
                // Native playback owns its browser source independently; do not close it underneath a live player.
                if(app.hdr.active?.tabId==id)continue
                releaseIds.add(id)
            }
            if(native!=null && app.nativePlaybackService===native && !native.isClosing && !native.player.playWhenReady){
                val id=native.request?.tabId
                native.finishPlayback(false,false)
                if(id!=null)releaseIds.add(id)
            }
            for(id in releaseIds){
                app.hdr.cancelFeedStart(id)
                app.store.dispatch(EngineAction.SuspendEngineSessionAction(id))
                // The live engine is being disposed; remove its notification/controller state too.
                app.store.dispatch(MediaSessionAction.DeactivatedMediaSessionAction(id))
            }
            if(BuildConfig.DEBUG)android.util.Log.i("HarmoExit","paused_cleanup released=${releaseIds.size}")
        }
        pending=task;handler.postDelayed(task,PausedExitPolicy.DELAY_MS)
    }
    override fun onActivityCreated(activity:Activity,state:Bundle?){}
    override fun onActivityResumed(activity:Activity){}
    override fun onActivityPaused(activity:Activity){}
    override fun onActivitySaveInstanceState(activity:Activity,state:Bundle){}
    override fun onActivityDestroyed(activity:Activity){visible.remove(activity)}
}

object PausedExitPolicy {
    const val DELAY_MS=5000L
    fun release(visible:Boolean,pip:Boolean,paused:Boolean,sameSession:Boolean)=!visible && !pip && paused && sameSession
}
