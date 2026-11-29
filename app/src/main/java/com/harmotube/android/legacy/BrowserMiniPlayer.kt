package com.harmotube.android.legacy

import com.harmotube.android.*

import android.view.*
import android.widget.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import mozilla.components.lib.state.ext.flow
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.createTab
import mozilla.components.concept.engine.EngineView
import mozilla.components.feature.session.SessionFeature
import org.json.JSONObject
import org.mozilla.geckoview.GeckoView

/** A retained browser player and browse session share one visible tab slot. */
class BrowserMiniPlayer(
    private val activity:MainActivity,private val app:HarmoApplication,private val frame:FrameLayout,
    private val mainSession:SessionFeature,private val scope:CoroutineScope,
    private val changed:()->Unit,
) : LegacyMiniPlayer {
    private var panel:BrowserMiniWindow?=null
    private var view:EngineView?=null
    private var feature:SessionFeature?=null
    private var resumeAfterDock=false
    private var lastPaused=false
    private var busy=false
    private var started=false
    private val enabled get()=app.legacyMini.enabled
    override val source get()=app.legacyMini.source
    private fun sourceTab()=app.store.state.tabs.firstOrNull {it.id==source}
    override fun canEnter():Boolean {
        if(app.clonePip.active)return false
        val tab=app.store.state.tabs.firstOrNull {it.id==app.store.state.selectedTabId} ?: return false
        return app.legacyMini.watch==tab.id && app.store.state.tabs.any {it.id==app.legacyMini.browse} &&
            LegacyMiniPolicy.canEnterInApp(enabled,source!=null,busy,app.hdr.browserPipEligible(tab.id),
            tab.mediaSessionState?.playbackState==mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState.PLAYING)
    }
    private fun discardCompanion(){
        val id=app.legacyMini.browse ?: return
        // Never discard the selected page or a view currently owning playback/PiP.
        if(id==app.store.state.selectedTabId || id==source || id==app.browserPip?.tabId)return
        app.legacyMini.watch=null;app.legacyMini.browse=null
        app.discardBrowserTab(id)
    }
    override fun settingsChanged(){
        if(!enabled){if(source!=null)expand() else discardCompanion()}
        changed()
    }
    /** Route a trusted feed click before the original document changes route. */
    override fun openFromFeed(feedId:String,url:String):Boolean {
        val feed=app.store.state.tabs.firstOrNull {it.id==feedId} ?: return false
        if(!started || busy || app.clonePip.active || app.hdr.active!=null || feedId!=app.store.state.selectedTabId ||
            !BrowserPlaybackPolicy.retainFeed(enabled,feed.content.url,url))return false
        // One paired player only. Stop the old mini before selecting a new watch session.
        if(source!=null)close()
        if(app.legacyMini.watch!=null)return false
        busy=true
        val watch=createTab(url)
        app.hdr.armFeedStart(watch.id,url)
        app.legacyMini.browse=feedId;app.legacyMini.watch=watch.id
        scope.launch {
            try {
                feed.mediaSessionState?.controller?.pause()
                app.store.dispatch(TabListAction.AddTabAction(watch,select=true))
                check(withTimeoutOrNull(3000){app.store.flow().first {it.selectedTabId==watch.id}}!=null)
                if(started){mainSession.stop();mainSession.start()}
            }catch(e:CancellationException){throw e}catch(_:Exception){
                app.legacyMini.browse=null;app.legacyMini.watch=null
                app.store.dispatch(TabListAction.SelectTabAction(feedId))
                app.hdr.cancelFeedStart(watch.id);app.discardBrowserTab(watch.id)
                Toast.makeText(activity,"Video could not open. Please try again.",Toast.LENGTH_SHORT).show()
            }finally{busy=false;if(!enabled)discardCompanion();changed()}
        }
        return true
    }
    override val playing get()=panel?.allowsPip==true && !lastPaused && sourceTab()?.mediaSessionState?.playbackState==mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState.PLAYING
    private var systemPip=false
    private var aspect=16.0/9
    override fun geckoSession()=GeckoClonePip.session(view?.asView())
    override val pipAspect get()=aspect.coerceIn(1.0/2.38,2.38)
    override fun systemPip(on:Boolean){systemPip=on;panel?.systemPip(on)}
    override fun notifySystemPip(on:Boolean){sourceTab()?.engineState?.engineSession?.onPipModeChanged(on)}
    override fun pipRect()=android.graphics.Rect().also {panel?.getGlobalVisibleRect(it)}
    override fun enter(destination:String?):Boolean {
        if(!canEnter())return false
        val tab=sourceTab() ?: app.store.state.tabs.first {it.id==app.store.state.selectedTabId}
        busy=true
        scope.launch {
            try {
                check(app.hdr.prepareBrowserPresentation(tab.id,"enter",resume=true))
                check(app.store.state.selectedTabId==tab.id && app.store.state.tabs.any {it.id==tab.id && HdrBridge.videoId(it.content.url)==HdrBridge.videoId(tab.content.url)} && app.hdr.active==null)
                if(!started || !enabled){app.hdr.browserPresentationCommand(tab.id,"leave");return@launch}
                app.legacyMini.source=tab.id;app.legacyMini.video=HdrBridge.videoId(tab.content.url)
                // The page acknowledges its visibility guard before either display is released.
                mainSession.stop();attach()
                app.store.state.tabs.filter {it.id!=tab.id}.forEach {it.mediaSessionState?.controller?.pause()}
                val existing=app.legacyMini.browse?.takeIf {id ->app.store.state.tabs.any {it.id==id}}
                check(app.legacyMini.watch==tab.id && existing!=null)
                app.store.dispatch(TabListAction.SelectTabAction(existing))
                check(withTimeoutOrNull(3000){app.store.flow().first {it.selectedTabId==existing}}!=null)
                // Return to this exact live document. Only explicit destinations may navigate it.
                if(destination!=null && destination!=app.store.state.tabs.first {it.id==existing}.content.url)app.sessions.loadUrl(destination)
                if(started){mainSession.stop();mainSession.start();if(source==tab.id){attach();app.hdr.browserPresentationCommand(tab.id,"attached")}}
            }catch(e:CancellationException){if(source==null)app.hdr.browserPresentationCommand(tab.id,"leave");throw e}catch(_:Exception){
                if(source==tab.id)close() else app.hdr.browserPresentationCommand(tab.id,"leave")
                if(started){mainSession.stop();mainSession.start()}
                Toast.makeText(activity,"Miniplayer could not open. Please try again.",Toast.LENGTH_SHORT).show()
            }finally{
                busy=false
                if(!enabled){if(source!=null)expand() else discardCompanion()}
                changed()
            }
        }
        return true
    }
    /** Paused/ineligible watch pages return without creating a miniplayer or reloading the feed. */
    override fun returnToFeed():Boolean {
        val watch=app.legacyMini.watch ?: return false
        val feed=app.legacyMini.browse ?: return false
        if(busy || source!=null || app.store.state.selectedTabId!=watch || app.store.state.tabs.none {it.id==feed})return false
        app.store.state.tabs.firstOrNull {it.id==watch}?.mediaSessionState?.controller?.pause()
        app.legacyMini.watch=null;app.legacyMini.browse=null
        app.store.dispatch(TabListAction.SelectTabAction(feed))
        app.discardBrowserTab(watch)
        changed()
        return true
    }
    private fun attach(){
        if(panel!=null || source==null || sourceTab()==null)return
        val engine=app.engine.createView(activity)
        // Texture composition allows this browser view to overlay another Gecko SurfaceView.
        fun texture(v:View){if(v is GeckoView)v.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW) else if(v is ViewGroup)for(i in 0 until v.childCount)texture(v.getChildAt(i))}
        texture(engine.asView())
        view=engine
        panel=BrowserMiniWindow(activity,frame,engine.asView(),
            onExpand={expand()},onToggle={toggle()},onClose={close()},
            onDock={
                resumeAfterDock=sourceTab()?.mediaSessionState?.playbackState==mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState.PLAYING
                source?.let {app.hdr.browserPresentationCommand(it,"cancel-resume")};sourceTab()?.mediaSessionState?.controller?.pause()
            },
            onRestore={if(resumeAfterDock){resumeAfterDock=false;sourceTab()?.mediaSessionState?.controller?.play()}},
        )
        feature=SessionFeature(app.store,app.sessions.goBack,app.sessions.goForward,engine,source).also {it.start()}
        panel?.systemPip(systemPip)
        app.hdr.browserPresentationCommand(source!!,"enter")
    }
    override fun status(tab:String,s:JSONObject){
        if(tab!=source)return
        val paused=s.optBoolean("paused") || s.optBoolean("ended")
        lastPaused=paused
        if(s.optInt("width")>0 && s.optInt("height")>0)aspect=s.optInt("width").toDouble()/s.optInt("height")
        val duration=s.optDouble("duration").takeIf {it.isFinite() && it>0} ?: 0.0
        val fraction=if(duration>0)(s.optDouble("position")/duration*1000).toInt().coerceIn(0,1000) else 0
        panel?.update(paused,fraction,s.optInt("width"),s.optInt("height"))
    }
    private fun toggle(){
        val controller=sourceTab()?.mediaSessionState?.controller
        if(controller!=null){source?.let {app.hdr.browserPresentationCommand(it,"cancel-resume")};if(lastPaused)controller.play() else controller.pause();lastPaused=!lastPaused}
        else source?.let {app.hdr.browserPresentationCommand(it,"toggle")}
    }
    override fun playing(tab:String){if(source!=null && tab!=source)close()}
    override fun reconcile(){
        if(busy)return
        if(source!=null && (sourceTab()==null || HdrBridge.videoId(sourceTab()!!.content.url)!=app.legacyMini.video)){close();return}
        if(source!=null && source==app.store.state.selectedTabId)expand()
    }
    override fun expand(){
        val id=source ?: return
        if(busy)return
        busy=true
        scope.launch {
            try {
                app.hdr.prepareBrowserPresentation(id,"leave")
                mainSession.stop();detach();app.legacyMini.source=null;app.legacyMini.video=null
                app.store.dispatch(TabListAction.SelectTabAction(id))
                withTimeoutOrNull(3000){app.store.flow().first {it.selectedTabId==id}}
                if(started){
                    mainSession.stop();mainSession.start()
                    // Wait until the full-size view has a display before asking the site to fit it.
                    frame.post {if(source==null && app.store.state.selectedTabId==id)app.hdr.browserPresentationCommand(id,"expanded")}
                }
            }finally{busy=false;if(!enabled && source==null)discardCompanion();changed()}
        }
    }
    override fun close(){
        val id=source
        id?.let {app.hdr.browserPresentationCommand(it,"close");sourceTab()?.mediaSessionState?.controller?.pause()}
        detach();app.legacyMini.source=null;app.legacyMini.video=null
        if(id!=null){
            app.legacyMini.watch=null;app.legacyMini.browse=null
            // The browsing session becomes the ordinary tab; dispose the hidden stopped watch page.
            if(app.store.state.selectedTabId!=id)app.discardBrowserTab(id)
        }
        changed()
    }
    override fun closeLinkedTab(id:String){
        if(id!=app.legacyMini.watch && id!=app.legacyMini.browse)return
        val other=if(id==app.legacyMini.watch)app.legacyMini.browse else app.legacyMini.watch
        source?.let {app.hdr.browserPresentationCommand(it,"close");sourceTab()?.mediaSessionState?.controller?.pause()}
        detach();app.legacyMini.source=null;app.legacyMini.video=null;app.legacyMini.watch=null;app.legacyMini.browse=null
        if(other!=null)app.discardBrowserTab(other)
    }
    private fun detach(){feature?.stop();feature=null;view?.release();view=null;panel?.dispose();panel=null;resumeAfterDock=false}
    override fun start(){started=true;settingsChanged();reconcile();if(source!=null)attach()}
    override fun stop(){started=false;detach()}
    override fun hide(hide:Boolean){panel?.hideWindow(hide)}
}
