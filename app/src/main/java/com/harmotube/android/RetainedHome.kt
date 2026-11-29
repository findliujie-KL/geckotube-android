package com.harmotube.android

import android.widget.Toast
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.createTab
import mozilla.components.lib.state.ext.flow
import mozilla.components.browser.state.selector.selectedTab

/** Session ownership for Gecko video-only PiP; independent of the legacy floating browser. */
class RetainedHome(private val app:HarmoApplication) {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val tabs=RetainedHomeTabs()
    private var busy=false
    private var returnAfterOpen=false
    private var channelJob:Job?=null
    private var presentedSource:String?=null
    val transitioning get()=busy || channelJob?.isActive==true
    private var homeAfterPip:String?=null
    private var homeAfterPipForceRoot=true
    val enabled get()=app.getSharedPreferences("settings",0).getBoolean("gecko_clone_pip",true)
    val homeId get()=tabs.home
    val watchId get()=tabs.watch
    val watchSelected get()=enabled && app.store.state.selectedTab?.let {HdrBridge.videoId(it.content.url).isNotEmpty()}==true
    val homeSelected get()=homeId!=null && app.store.state.selectedTab?.let {it.id==homeId && RetainedHomeTabs.homepage(it.content.url)}==true
    fun remember(id:String,url:String){if(enabled && RetainedHomeTabs.homepage(url))tabs.remember(id)}
    fun visible(ids:List<String>,selected:String?)=tabs.visible(ids,selected)
    fun canCapture(tab:String)=enabled && !busy && app.store.state.tabs.any {it.id==tab && RetainedHomeTabs.browsingFeed(it.content.url)} && (homeId==null || homeId==tab)
    fun suppressPreviews(tab:String)=enabled && homeId==tab && ((app.clonePip.active && app.clonePip.state?.tabId!=tab) || app.nativePipHost?.browsingPip==true) && app.store.state.tabs.any {it.id==tab && RetainedHomeTabs.browsingFeed(it.content.url)}
    fun reconcile(){
        if(busy)return
        val state=app.store.state
        tabs.reconcile(state.tabs.map {it.id}.toSet());tabs.showing(state.selectedTabId)
        if(enabled && homeId==null)state.tabs.firstOrNull {it.id==state.selectedTabId && RetainedHomeTabs.homepage(it.content.url)}?.let {remember(it.id,it.content.url)}
    }
    fun openFromHome(id:String,url:String):Boolean {
        val home=app.store.state.tabs.firstOrNull {it.id==id} ?: return false
        if(!canCapture(id) || app.store.state.selectedTabId!=id || app.hdr.active!=null || !RetainedHomeTabs.accepts(home.content.url,url))return false
        val pip=app.clonePip.state
        if(app.clonePip.active && pip!=null && pip.videoId==HdrBridge.videoId(url) && focusPipSource()){
            app.clonePip.close(false,restoringSource=true)
            return true
        }
        tabs.remember(id);busy=true;homeAfterPip=null;returnAfterOpen=false
        // Close the previous presentation directly on this trusted feed selection, not on new playback.
        app.clonePip.close(false)
        watchId?.let {old ->
            app.hdr.cancelFeedStart(old)
            app.store.state.tabs.firstOrNull {it.id==old}?.mediaSessionState?.controller?.pause()
            app.discardBrowserTab(old)
        }
        val watch=createTab(url);tabs.watch(watch.id);app.hdr.armFeedStart(watch.id,url)
        scope.launch {
            try {
                home.mediaSessionState?.controller?.pause()
                app.store.dispatch(TabListAction.AddTabAction(watch,select=true))
                check(withTimeoutOrNull(3000){app.store.flow().first {it.selectedTabId==watch.id && it.tabs.any {t->t.id==watch.id}}}!=null)
                if(!enabled)settingsChanged()
            }catch(e:CancellationException){throw e}catch(_:Exception){
                app.hdr.cancelFeedStart(watch.id);tabs.clearWatch()
                app.store.dispatch(TabListAction.SelectTabAction(id));app.discardBrowserTab(watch.id)
                Toast.makeText(app,"Video could not open. Please try again.",Toast.LENGTH_SHORT).show()
            }finally{busy=false;if(returnAfterOpen){returnAfterOpen=false;showHome()};app.hdr.settingsChanged()}
        }
        app.hdr.settingsChanged();return true
    }
    /** Return the existing document at its current scroll position; do not reload a retained homepage. */
    fun showHome(forceRoot:Boolean=true):Boolean {
        if(!enabled)return false
        if(busy){returnAfterOpen=true;return true}
        val home=app.store.state.tabs.firstOrNull {it.id==homeId}
        if(home==null || HdrBridge.videoId(home.content.url).isNotEmpty()){
            // Direct links/fallbacks may have no retained feed. An explicit Home request may
            // create one now, keeping the existing video session rather than navigating it.
            val source=app.clonePip.state?.tabId?.let {id->app.store.state.tabs.firstOrNull {it.id==id}}
                ?: app.store.state.selectedTab?.takeIf {HdrBridge.videoId(it.content.url).isNotEmpty()} ?: return false
            val fresh=createTab("https://m.youtube.com/")
            tabs.clear();tabs.remember(fresh.id);tabs.watch(source.id);tabs.showing(fresh.id)
            if(!app.clonePip.active)source.mediaSessionState?.controller?.pause()
            busy=true
            app.store.dispatch(TabListAction.AddTabAction(fresh,select=true))
            scope.launch {
                try {withTimeoutOrNull(3000){app.store.flow().first {it.tabs.any {t->t.id==fresh.id}}}}
                finally{busy=false;if(returnAfterOpen){returnAfterOpen=false;showHome()};app.hdr.settingsChanged()}
            }
            app.hdr.settingsChanged();return true
        }
        homeAfterPip=null
        if(!app.clonePip.active)app.store.state.selectedTab?.takeIf {it.id!=home.id}?.let {
            app.hdr.cancelFeedStart(it.id);it.mediaSessionState?.controller?.pause()
        }
        tabs.showing(home.id);app.store.dispatch(TabListAction.SelectTabAction(home.id))
        // If the user explicitly navigated Home to another site route, Home means the root again.
        if(forceRoot && !RetainedHomeTabs.homepage(home.content.url))scope.launch {
            withTimeoutOrNull(2000){app.store.flow().first {it.selectedTabId==home.id}}
            if(app.store.state.selectedTabId==home.id)app.sessions.loadUrl("https://m.youtube.com/")
        }
        app.hdr.settingsChanged();return true
    }
    fun cancelChannel(){channelJob?.cancel();channelJob=null}
    /** Navigate the browsing session only after the existing clone has actually been presented. */
    fun openChannel(id:String,url:String,startPip:()->Boolean):Boolean {
        val source=app.store.state.tabs.firstOrNull {it.id==id} ?: return false
        val from=source.content.url;val video=HdrBridge.videoId(from)
        if(!enabled || transitioning || app.hdr.active!=null || app.store.state.selectedTabId!=id || !RetainedHomeTabs.channelDestination(from,url))return false
        homeAfterPip=null
        val existing=app.clonePip.active
        if(existing && (!app.clonePip.browsing || app.clonePip.state?.matches(id,video)!=true))return false
        val needsPip=existing || source.mediaSessionState?.playbackState==mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState.PLAYING
        if(needsPip && !existing && !startPip())return false
        channelJob=scope.launch {
            fun sourceMatches()=enabled && app.hdr.active==null && app.store.state.tabs.any {it.id==id && it.content.url==from}
            fun ownsPip()=app.clonePip.active && app.clonePip.browsing && app.clonePip.state?.matches(id,video)==true
            try {
                if(needsPip)check(withTimeoutOrNull(6500){
                    while(true){
                        check(sourceMatches() && app.store.state.selectedTabId==id && ownsPip())
                        if(app.clonePip.ready && presentedSource==id)break
                        delay(25)
                    };true
                }==true)
                check(sourceMatches() && app.store.state.selectedTabId==id)
                check(showHome(forceRoot=false))
                val destination=homeId ?: error("Missing browsing session")
                check(withTimeoutOrNull(3000){app.store.flow().first {it.selectedTabId==destination}}!=null)
                check(sourceMatches() && app.store.state.selectedTabId==destination && (!needsPip || ownsPip()))
                // Selection has completed; load only the browsing session, never the video source.
                app.sessions.loadUrl(url)
            }catch(e:CancellationException){throw e}catch(_:Exception){
                Toast.makeText(app,"Channel could not open. Please try again.",Toast.LENGTH_SHORT).show()
            }finally{if(channelJob===currentCoroutineContext()[Job])channelJob=null}
        }
        return true
    }
    fun backToHome():Boolean {
        if(watchSelected)return showHome(forceRoot=false)
        val selected=app.store.state.selectedTab ?: return false
        if(!RetainedHomeTabs.browseBackHome(enabled,selected.content.url))return false
        if(selected.id==homeId || homeId==null)app.sessions.loadUrl("https://m.youtube.com/")
        else if(!showHome())return false
        return true
    }
    /** Dismiss playback; retain the paused page only when the user is still viewing it. */
    fun terminatePlaybackTab(id:String){
        val source=app.store.state.tabs.firstOrNull {it.id==id} ?: return
        app.hdr.cancelFeedStart(id)
        source.mediaSessionState?.controller?.pause()
        if(BrowserPipClosePolicy.keepSelectedPage(
                app.getSharedPreferences("settings",0).getBoolean("pip_gesture_home",false),
                app.store.state.selectedTabId==id)){
            // close(true) already restored inline layout and stopped clone playback.
            // Keep this accessible source; hidden sources still take the disposal path below.
            app.hdr.settingsChanged()
            return
        }
        if(app.store.state.selectedTabId==id && !showHome(forceRoot=false))return
        if(id==watchId)tabs.clearWatch()
        app.discardBrowserTab(id)
        app.hdr.settingsChanged()
    }
    fun deferHomeForPip(forceRoot:Boolean=true){homeAfterPipForceRoot=forceRoot;homeAfterPip=app.store.state.selectedTabId}
    /** The clone owns playback now; reveal the retained feed before the window animation ends. */
    fun pipReadyForHome(){
        if(app.clonePip.ready && homeAfterPip!=null && app.clonePip.state?.tabId==homeAfterPip){homeAfterPip=null;showHome(forceRoot=homeAfterPipForceRoot)}
    }
    fun pipShown(){presentedSource=app.clonePip.state?.tabId;pipReadyForHome()}
    fun pipClosed(){cancelChannel();presentedSource=null;homeAfterPip=null;app.hdr.settingsChanged()}
    fun focusPipSource():Boolean {
        val id=app.clonePip.state?.tabId ?: return false
        if(app.store.state.tabs.none {it.id==id})return false
        tabs.showing(id);app.store.dispatch(TabListAction.SelectTabAction(id));return true
    }
    fun closeLinked(id:String,only:Boolean):Boolean {
        if(watchId==null || id !in listOf(homeId,watchId))return false
        if(app.clonePip.state?.tabId in listOf(homeId,watchId))app.clonePip.close(true)
        homeAfterPip=null;returnAfterOpen=false
        val home=homeId;val watch=watchId
        watch?.let {app.hdr.cancelFeedStart(it);app.store.state.tabs.firstOrNull {t->t.id==it}?.mediaSessionState?.controller?.pause();app.discardBrowserTab(it)}
        if(only && home!=null){tabs.clearWatch();tabs.showing(home);app.store.dispatch(TabListAction.SelectTabAction(home))}
        else {tabs.clear();home?.let {app.discardBrowserTab(it)}}
        app.hdr.settingsChanged();return true
    }
    fun settingsChanged(){
        cancelChannel()
        homeAfterPip=null;returnAfterOpen=false
        if(!enabled && watchId!=null){
            val selected=app.store.state.selectedTabId
            val keep=if(homeId in tabs.visible(app.store.state.tabs.map {it.id},selected))homeId else watchId
            val drop=if(keep==homeId)watchId else homeId
            drop?.let {app.hdr.cancelFeedStart(it);app.store.state.tabs.firstOrNull {t->t.id==it}?.mediaSessionState?.controller?.pause();app.discardBrowserTab(it)}
            tabs.clear()
        }
        app.hdr.settingsChanged()
    }
}
