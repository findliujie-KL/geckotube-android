package com.harmotube.android

import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.action.ContentAction
import java.net.URI
import java.net.URLDecoder
import java.util.UUID
import mozilla.components.concept.engine.permission.PermissionRequest
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.webextension.*
import mozilla.components.lib.state.ext.flowScoped
import org.json.JSONObject

/** Strictly metadata/control messages; browser cookies and stream addresses never cross this bridge. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class HdrBridge(private val app:HarmoApplication) {
    data class Request(val token:String,val tabId:String,val id:String,val position:Double,val audioId:String,val port:Port,val hdrOnly:Boolean=true)
    var onInlineGeometry:((PlayerRegion,Boolean)->Unit)?=null
    var onInlineSeek:((Double)->Unit)?=null
    var onInlineGone:(()->Unit)?=null
    var onWebsiteSettings:(()->Boolean)?=null
    var onWebsiteHome:(()->Boolean)?=null
    var onChannelNavigate:((String,String)->Boolean)?=null
    var onFeedVideo:((String,String,JSONObject?)->Boolean)?=null
    var onPreparePoster:((String,String,JSONObject)->Unit)?=null
    var posterTarget:Pair<String,String>?=null
    var onPosterEvent:((String,PlayerRegion?)->Unit)?=null
    var onPresentationState:((String,JSONObject)->Unit)?=null
    var onBrowserPlaying:((String)->Unit)?=null
    var onNotice:((String)->Unit)?=null
    private val fullscreenSync=BrowserFullscreenSync()
    private var feedStart:FeedStartIntent?=null
    private val feedStartTabs=mutableSetOf<String>()
    private val resolvedAutoplay=mutableSetOf<PermissionRequest>()
    fun armFeedStart(tabId:String,url:String){feedStartTabs+=tabId;feedStart=FeedStartIntent(tabId,url,UUID.randomUUID().toString(),android.os.SystemClock.elapsedRealtime())}
    fun cancelFeedStart(tabId:String){if(feedStart?.tabId==tabId)feedStart=null}
    private fun startFor(tabId:String,url:String)=feedStart?.takeIf {it.allows(tabId,url,tabId==app.store.state.selectedTabId,
        (inAppMiniEnabled || app.retainedHome.enabled) && onFeedVideo!=null,active!=null,android.os.SystemClock.elapsedRealtime())}
    private val manual=mutableMapOf<String,String>()
    private val metadata=mutableMapOf<String,JSONObject>()
    var onRequest:((Request)->Boolean)?=null
    var active:Request?=null
        private set
    enum class DragResult {Ready,Rejected,Timeout}
    private data class DragWait(val tabId:String,val videoId:String,val result:kotlinx.coroutines.CompletableDeferred<DragResult>)
    private val dragReady=mutableMapOf<String,DragWait>()
    private val presentationReady=mutableMapOf<String,Pair<String,kotlinx.coroutines.CompletableDeferred<Boolean>>>()
    private val ports=mutableMapOf<EngineSession,Port>()
    private val inAppMiniEnabled get()=app.legacyMini.enabled
    private val sdrEnabled get()=BuildConfig.ENABLE_NATIVE_PLAYBACK && app.getSharedPreferences("settings",0).getBoolean("native_sdr_test",true)
    private val enabled get()=BuildConfig.ENABLE_NATIVE_PLAYBACK && app.getSharedPreferences("settings",0).getBoolean("native_hdr",true)
    companion object {
        fun trusted(url:String):Boolean = try {val u=URI(url);u.scheme=="https" && u.host in setOf("m.youtube.com","www.youtube.com") && u.userInfo==null && (u.port==-1 || u.port==443)}catch(_:Exception){false}
        fun videoId(url:String):String = try {
            val u=URI(url)
            if(!trusted(url)) ""
            else (u.rawQuery.orEmpty().split('&').firstOrNull {it.startsWith("v=")}?.substringAfter('=')?.let {URLDecoder.decode(it,"UTF-8")}
                ?: Regex("^/(?:shorts|live)/([A-Za-z0-9_-]{11})").find(u.path.orEmpty())?.groupValues?.get(1).orEmpty())
        }catch(_:Exception){""}
        fun title(s:JSONObject,url:String):String? {
            if(s.optString("type")!="title" || !Regex("[A-Za-z0-9_-]{11}").matches(s.optString("id")) || videoId(url)!=s.optString("id"))return null
            return s.optString("title").trim().take(300).takeIf {it.isNotBlank()}
        }
        fun valid(s:JSONObject,url:String,manualAllowed:Boolean=false,sdrAllowed:Boolean=false):Boolean =
            ((s.optString("type")=="hdr" && s.optBoolean("hdr")) || (s.optString("type")=="native" && manualAllowed) ||
                (s.optString("type")=="sdr" && sdrAllowed && !s.optBoolean("hdr") && runCatching {URI(url).path=="/watch"}.getOrDefault(false))) && !s.optBoolean("restricted") &&
            Regex("[A-Za-z0-9_-]{11}").matches(s.optString("id")) && videoId(url)==s.optString("id") &&
            s.optDouble("position",Double.NaN).let {it.isFinite() && it in 0.0..604800.0}
    }
    fun install(ext:WebExtension) {
        var configuredRoute:Pair<String?,String?>?=null
        app.store.flowScoped(dispatcher=kotlinx.coroutines.Dispatchers.Main) { flow -> flow.collect { state ->
            val engines=state.tabs.mapNotNull {it.engineState.engineSession}.toSet()
            ports.keys.retainAll(engines)
            val route=state.selectedTabId to state.tabs.firstOrNull {it.id==state.selectedTabId}?.content?.url
            if(route!=configuredRoute){configuredRoute=route;ports.values.forEach(::sendSettings)}
            feedStartTabs.removeAll {id ->id!=feedStart?.tabId && state.tabs.none {it.id==id}}
            resolvedAutoplay.retainAll(state.tabs.flatMap {it.content.permissionRequestsList}.toSet())
            feedStart?.let {start ->state.tabs.firstOrNull {it.id==start.tabId}?.let {tab ->if(startFor(tab.id,tab.content.url)==null)feedStart=null}}
            manual.entries.removeAll {entry -> state.tabs.none {it.id==entry.key && videoId(it.content.url)==entry.value}}
            metadata.entries.removeAll {entry -> state.tabs.none {it.id==entry.key && videoId(it.content.url)==entry.value.optString("id")}}
            state.tabs.filter {it.id in feedStartTabs}.forEach {tab ->
                tab.content.permissionRequestsList.forEach {request ->
                    val permissions=request.permissions
                    if(FeedStartIntent.autoplayOnly(permissions) && resolvedAutoplay.add(request)){
                        val uri=request.uri.orEmpty()
                        val allowed=startFor(tab.id,tab.content.url)!=null && trusted(uri) &&
                            runCatching {URI(uri).host==URI(tab.content.url).host}.getOrDefault(false)
                        if(allowed)request.grant() else request.reject()
                        app.store.dispatch(ContentAction.ConsumePermissionsRequest(tab.id,request))
                    }
                }
            }
            engines.forEach { engine ->
                if(!ext.hasContentMessageHandler(engine,"harmotube_hdr")) ext.registerContentMessageHandler(engine,"harmotube_hdr",object:MessageHandler {
                    override fun onPortConnected(port:Port) {
                        ports[engine]=port;sendSettings(port)
                        app.clonePip.state?.takeIf {app.clonePip.browsing && app.clonePip.ready}?.let {pip ->
                            app.store.state.tabs.firstOrNull {pip.matches(it.id,videoId(it.content.url)) && it.engineState.engineSession===engine}?.let {browsePipCommand(it.id,"enter")}
                        }
                        app.browserPip?.let {pip ->
                            app.store.state.tabs.firstOrNull {pip.matches(it.id,videoId(it.content.url)) && it.engineState.engineSession===engine}?.let {browserPresentationCommand(it.id,"enter")}
                        }
                        app.legacyMini.source?.let {id ->app.store.state.tabs.firstOrNull {it.id==id && it.engineState.engineSession===engine && videoId(it.content.url)==app.legacyMini.video}?.let {browserPresentationCommand(id,"enter")}}
                    }
                    override fun onPortDisconnected(port:Port) {if(ports[engine]===port){ports.remove(engine);app.store.state.tabs.firstOrNull {it.engineState.engineSession===engine}?.let {cancelFeedStart(it.id)}}}
                    override fun onPortMessage(message:Any,port:Port) {
                        val s=message as? JSONObject ?: return
                        val tab=app.store.state.tabs.firstOrNull {it.engineState.engineSession===engine} ?: return
                        if(!trusted(port.senderUrl()))return
                        if(s.optString("type")=="request-settings"){
                            ports[engine]?.let(::sendSettings)
                            return
                        }
                        if(s.optString("type")=="watch-poster"){
                            val id=videoId(tab.content.url)
                            if(tab.id==app.store.state.selectedTabId && s.optString("id")==id && posterTarget==(tab.id to id)){
                                val event=s.optString("event")
                                if(event=="layout" || (active==null && (event=="frame" || event=="cancel")))
                                    onPosterEvent?.invoke(event,PlayerRegion.parse(s.optJSONObject("region")))
                            }
                            return
                        }
                        if(s.optString("type")=="browser-fullscreen-state"){
                            if(ports[engine]!==port || tab.id!=app.store.state.selectedTabId ||
                                s.optString("from")!=tab.content.url || s.opt("fullscreen") !is Boolean)return
                            val eligible=s.optBoolean("visible") && active==null && !app.clonePip.active &&
                                app.browserPip==null && app.legacyMini.source==null
                            fullscreenSync.reconcile(Pair(port,tab.content.url),s.getBoolean("fullscreen"),
                                tab.content.fullScreen,eligible,android.os.SystemClock.elapsedRealtime())?.let {on ->
                                app.store.dispatch(ContentAction.FullScreenChangedAction(tab.id,on))
                                if(BuildConfig.DEBUG)android.util.Log.i("HarmoFullscreen","reconciled fullscreen=$on")
                            }
                            return
                        }
                        if(s.optString("type").startsWith("native-extra-") || s.optString("type")=="native-history-status"){
                            val r=active ?: return
                            if(r.tabId==tab.id && r.id==s.optString("id") && r.token==s.optString("token") && valid(r))app.nativePlaybackService?.takeIf {it.request?.token==r.token}?.extras?.receive(s)
                            return
                        }
                        if(s.optString("type").startsWith("native-inline-")){
                            val r=active ?: return
                            if(r.tabId!=tab.id || r.id!=s.optString("id") || app.nativeInlineToken!=r.token)return
                            when(s.optString("type")){
                                "native-inline-gone" -> onInlineGone?.invoke()
                                "native-inline-geometry" -> if(valid(r)&&tab.id==app.store.state.selectedTabId)PlayerRegion.parse(s.optJSONObject("rect"))?.let {onInlineGeometry?.invoke(it,s.optBoolean("occluded"))}
                                "native-inline-seek" -> if(valid(r)&&tab.id==app.store.state.selectedTabId)onInlineSeek?.invoke(s.optDouble("seconds",Double.NaN))
                            };return
                        }
                        if(s.optString("type")=="ui-back-result"){
                            websiteBack[s.optString("token")]?.takeIf {it.tab==tab.id && it.url==tab.content.url && it.url==s.optString("from") && tab.id==app.store.state.selectedTabId}?.result?.complete(s.optBoolean("handled",true))
                            return
                        }
                        if(s.optString("type")=="browse-pip-drag-ready"){
                            dragReady[s.optString("token")]?.takeIf {it.tabId==tab.id && it.videoId==s.optString("id") && videoId(tab.content.url)==it.videoId}
                                ?.result?.complete(if(s.optBoolean("ready"))DragResult.Ready else DragResult.Rejected)
                            return
                        }
                        if(s.optString("type")=="browse-pip-selection"){
                            val pip=app.clonePip.state
                            if(app.clonePip.browsing && pip?.matches(tab.id,s.optString("id"))==true &&
                                Regex("[A-Za-z0-9_-]{11}").matches(s.optString("selectedId")) && s.optString("selectedId")!=pip.videoId)app.clonePip.close(false)
                            return
                        }
                        if(s.optString("type")=="feed-start-done"){
                            if(feedStart?.let {it.tabId==tab.id && it.token==s.optString("token") && videoId(tab.content.url)==s.optString("id")}==true)feedStart=null
                            return
                        }
                        if(s.optString("type")=="mini-ready"){
                            presentationReady[s.optString("token")]?.takeIf {it.first==tab.id && videoId(tab.content.url)==s.optString("id")}?.second?.complete(s.optBoolean("ready"))
                            return
                        }
                        if(s.optString("type")=="feed-open-failed"){
                            if(app.retainedHome.enabled && tab.id==app.store.state.selectedTabId && s.optString("from")==tab.content.url && RetainedHomeTabs.browsingFeed(tab.content.url))onNotice?.invoke("Video could not open. Please try again.")
                            return
                        }
                        if(s.optString("type")=="menu-settings"){
                            if(tab.id==app.store.state.selectedTabId && tab.content.url==s.optString("from") && trusted(tab.content.url) &&
                                runCatching {URI(tab.content.url).host=="m.youtube.com"}.getOrDefault(false))onWebsiteSettings?.invoke()
                            return
                        }
                        if(s.optString("type")=="website-settings"){
                            if(tab.id==app.store.state.selectedTabId && tab.content.url==s.optString("from") && RetainedHomeTabs.homepage(tab.content.url))onWebsiteSettings?.invoke()
                            return
                        }
                        if(s.optString("type")=="content-filter-home"){
                            val target=s.optString("target")
                            if(app.getSharedPreferences("settings",0).getBoolean("hide_shorts",true) &&
                                tab.id==app.store.state.selectedTabId && tab.content.url==s.optString("from") && trusted(tab.content.url) &&
                                trusted(target) && runCatching {Regex("^/shorts(/|$)").containsMatchIn(URI(target).path.orEmpty())}.getOrDefault(false))onWebsiteHome?.invoke()
                            return
                        }
                        if(s.optString("type")=="website-home"){
                            if(tab.id==app.store.state.selectedTabId && tab.content.url==s.optString("from") && trusted(tab.content.url))onWebsiteHome?.invoke()
                            return
                        }
                        if(s.optString("type")=="channel-open"){
                            val destination=s.optString("url")
                            val accepted=tab.id==app.store.state.selectedTabId && tab.content.url==s.optString("from") &&
                                videoId(tab.content.url)==s.optString("id") && app.retainedHome.enabled &&
                                RetainedHomeTabs.channelDestination(tab.content.url,destination) && onChannelNavigate?.invoke(tab.id,destination)==true
                            runCatching {port.postMessage(JSONObject().put("type","channel-result").put("token",s.optString("token").take(100)).put("accepted",accepted))}
                            return
                        }
                        if(s.optString("type")=="channel-open-failed"){
                            if(tab.id==app.store.state.selectedTabId && tab.content.url==s.optString("from"))onNotice?.invoke("Channel could not open. Please try again.")
                            return
                        }
                        if(s.optString("type")=="prepare-poster"){
                            val url=s.optString("url")
                            if(tab.id==app.store.state.selectedTabId && tab.content.url==s.optString("from") &&
                                app.retainedHome.canCapture(tab.id) && RetainedHomeTabs.accepts(tab.content.url,url)){
                                s.optJSONObject("region")?.let { onPreparePoster?.invoke(tab.id,url,it) }
                            }
                            return
                        }
                        if(s.optString("type")=="feed-video"){
                            val destination=s.optString("url")
                            val accepted=tab.id==app.store.state.selectedTabId && (active==null || app.nativePipHost?.browsingPip==true) &&
                                s.optString("from")==tab.content.url &&
                                (if(app.retainedHome.enabled)app.retainedHome.canCapture(tab.id) && RetainedHomeTabs.accepts(tab.content.url,destination) else BrowserPlaybackPolicy.retainFeed(inAppMiniEnabled,tab.content.url,destination)) &&
                                onFeedVideo?.invoke(tab.id,destination,s.optJSONObject("region"))==true
                            runCatching {port.postMessage(JSONObject().put("type","feed-result").put("token",s.optString("token").take(100)).put("accepted",accepted))}
                            return
                        }
                        if(app.legacyMini.handleNavigation(tab.id,tab.content.url,s){port.postMessage(it)})return
                        if(s.optString("type")=="mini-state" && videoId(tab.content.url)==s.optString("id")){onPresentationState?.invoke(tab.id,s);return}
                        if(s.optString("type")=="browser-playing" && videoId(tab.content.url)==s.optString("id")){if(tab.id==app.store.state.selectedTabId)onBrowserPlaying?.invoke(tab.id);return}
                        if(s.optString("type")=="title") {
                            val id=videoId(tab.content.url)
                            if(posterTarget==(tab.id to id) && tab.id==app.store.state.selectedTabId && s.optString("id")==id && active==null && s.optBoolean("presented"))
                                onPosterEvent?.invoke("web-frame",null)
                            if(videoId(tab.content.url)==s.optString("id"))metadata[tab.id]=s.put("levelSeen",android.os.SystemClock.elapsedRealtime())
                            val title=title(s,tab.content.url) ?: return
                            if(tab.content.title!=title)app.store.dispatch(ContentAction.UpdateTitleAction(tab.id,title))
                            return
                        }
                        if(s.optString("type")=="manual-unavailable" && manual[tab.id]==s.optString("id") && videoId(tab.content.url)==s.optString("id")) {
                            manual.remove(tab.id)
                            onNotice?.invoke(if(s.optBoolean("restricted"))"This video requires the YouTube web player." else "Try the GeckoTube player after the video starts.")
                            return
                        }
                        if(s.optString("type")=="manual-cancel" && manual[tab.id]==s.optString("id") && active?.tabId!=tab.id){manual.remove(tab.id);return}
                        active?.takeIf {!valid(it)}?.let {app.nativePlaybackService?.finishPlayback(false,false)}
                        val allowed=manual[tab.id]==s.optString("id")
                        if(!valid(s,tab.content.url,allowed,sdrEnabled))return
                        metadata[tab.id]=s
                        val r=Request(UUID.randomUUID().toString(),tab.id,s.getString("id"),s.getDouble("position"),s.optString("audioId").take(100),port,s.optBoolean("hdr"))
                        if((!enabled && !allowed && !(sdrEnabled && s.optString("type")=="sdr")) || active!=null || tab.id!=app.store.state.selectedTabId || onRequest==null) {manual.remove(tab.id);releaseMessage(r,r.position,true);return}
                        cancelFeedStart(tab.id);active=r
                        if(runCatching {port.postMessage(JSONObject().put("type","claim").put("id",r.id))}.isFailure){active=null;return}
                        app.store.state.tabs.forEach {it.mediaSessionState?.controller?.pause()}
                        if(runCatching {onRequest?.invoke(r)}.getOrNull()!=true)release(r,r.position,true)
                    }
                })
            }
        } }
    }
    private data class WebsiteBackWait(val tab:String,val url:String,val result:kotlinx.coroutines.CompletableDeferred<Boolean>)
    private val websiteBack=mutableMapOf<String,WebsiteBackWait>()
    suspend fun consumeWebsiteBack(tabId:String,url:String):Boolean {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId && it.content.url==url} ?: return true
        if(!trusted(url))return false
        val port=ports[tab.engineState.engineSession] ?: return false
        val token=UUID.randomUUID().toString();val result=kotlinx.coroutines.CompletableDeferred<Boolean>()
        websiteBack[token]=WebsiteBackWait(tabId,url,result)
        return try {
            port.postMessage(JSONObject().put("type","ui-back").put("token",token).put("from",url))
            // A missing reply must not turn a cancellation gesture into PiP or app exit.
            kotlinx.coroutines.withTimeoutOrNull(500){result.await()} ?: true
        }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){true}finally{websiteBack.remove(token)}
    }
    private var navigationResizeToken=0L
    private var navigationResizing=false
    private var navigationAtTop=false
    fun beginNavigationResize(atTop:Boolean):Long {
        navigationResizeToken++;navigationResizing=true;navigationAtTop=atTop
        sendNavigationResize();return navigationResizeToken
    }
    fun endNavigationResize(token:Long){
        if(token!=navigationResizeToken || !navigationResizing)return
        navigationResizing=false;sendNavigationResize()
    }
    private fun sendNavigationResize(){
        val selected=app.store.state.selectedTab?.engineState?.engineSession
        ports.forEach {(engine,port) ->runCatching {port.postMessage(JSONObject().put("type","navigation-resize").put("token",navigationResizeToken).put("active",navigationResizing && engine===selected).put("atTop",navigationAtTop && engine===selected))}}
    }
    private fun sendSettings(port:Port) {
        val tab=app.store.state.tabs.firstOrNull {ports[it.engineState.engineSession]===port}
        val start=tab?.let {startFor(it.id,it.content.url)}
        val network=app.getSystemService(android.net.ConnectivityManager::class.java)
        val readAheadNetwork=when {
            network.restrictBackgroundStatus==android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "save"
            network.isActiveNetworkMetered -> "metered"
            else -> "normal"
        }
        runCatching {port.postMessage(JSONObject().put("feedStartToken",start?.token.orEmpty()).put("feedStartId",start?.let {videoId(it.url)}.orEmpty()).put("type","settings").put("enabled",enabled).put("manualId",manual[tab?.id].orEmpty())
            .put("readAheadNetwork",readAheadNetwork)
            .put("selectedForReadAhead",tab!=null && tab.id==app.store.state.selectedTabId)
            .put("watchPosterId",posterTarget?.takeIf {it.first==tab?.id}?.second.orEmpty())
            .put("nativeSdrTest",sdrEnabled)
            .put("nativeHistory",app.getSharedPreferences("settings",0).getBoolean("native_history",false))
            .put("nativeExtras",app.getSharedPreferences("settings",0).getBoolean("native_extras",false))
            .put("preferH264",app.getSharedPreferences("settings",0).getBoolean("browser_h264_compat",false))
            .put("retainFeed",onFeedVideo!=null && (if(app.retainedHome.enabled)tab?.let {app.retainedHome.canCapture(it.id)}==true else inAppMiniEnabled && !app.clonePip.browsing))
            .put("retainMobileFeed",app.retainedHome.enabled)
            .put("channelBrowse",app.retainedHome.enabled && onChannelNavigate!=null)
            .put("inlineNativeId",active?.takeIf {it.token==app.nativeInlineToken && it.tabId==tab?.id && valid(it)}?.id.orEmpty())
            .put("websiteHome",onWebsiteHome!=null).put("websiteSettings",onWebsiteSettings!=null)
            .put("navigationResizeToken",navigationResizeToken).put("navigationResizing",navigationResizing && tab?.id==app.store.state.selectedTabId).put("navigationAtTop",navigationAtTop && tab?.id==app.store.state.selectedTabId)
            .put("suppressFeedMedia",tab?.let {app.retainedHome.suppressPreviews(it.id)}==true)
            .put("miniAvailable",app.legacyMini.onNavigate!=null && inAppMiniEnabled && !app.clonePip.browsing)
            .put("hideShorts",app.getSharedPreferences("settings",0).getBoolean("hide_shorts",true))
            .put("hideHomePosts",app.getSharedPreferences("settings",0).getBoolean("hide_home_posts",true))
            .put("antiTranslate",app.getSharedPreferences("settings",0).getBoolean("anti_translate",true))
            .put("clonePipVideoId",app.clonePip.state?.takeIf {pip ->app.clonePip.active && tab?.let {pip.matches(it.id,videoId(it.content.url))}==true}?.videoId ?: "")
            .put("windowWidthPx",app.browserWindowWidthPx).put("windowHeightPx",app.browserWindowHeightPx)
            .put("backgroundAudio",app.getSharedPreferences("settings",0).getBoolean("background_audio",true))
            .put("signedOutBackground",app.getSharedPreferences("settings",0).getBoolean("signed_out_background",false)))}
    }
    fun nativeInlineCommand(r:Request,action:String){
        val tab=app.store.state.tabs.firstOrNull {it.id==r.tabId} ?: return
        ports[tab.engineState.engineSession]?.let {port ->runCatching {port.postMessage(JSONObject().put("type","native-inline").put("id",r.id).put("action",action))}}
    }
    fun browsePipCommand(tabId:String,action:String,token:String=""):Boolean {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId} ?: return false
        val port=ports[tab.engineState.engineSession] ?: return false
        return runCatching {port.postMessage(JSONObject().put("type","browse-pip").put("id",videoId(tab.content.url)).put("action",action).put("token",token));true}.getOrDefault(false)
    }
    suspend fun finishBrowseDrag(tabId:String,id:String,token:String):DragResult {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId && videoId(it.content.url)==id} ?: return DragResult.Rejected
        if(tab.id!=app.store.state.selectedTabId)return DragResult.Rejected
        val deferred=kotlinx.coroutines.CompletableDeferred<DragResult>();dragReady[token]=DragWait(tabId,id,deferred)
        return try {
            if(!browsePipCommand(tabId,"drag-finish",token))DragResult.Rejected
            else kotlinx.coroutines.withTimeoutOrNull(1000){deferred.await()} ?: DragResult.Timeout
        }finally{dragReady.remove(token)}
    }
    fun inlinePlayerRegion(tabId:String):PlayerRegion? {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId} ?: return null
        val m=metadata[tabId]?.takeIf {it.optString("id")==videoId(tab.content.url)} ?: return null
        return PlayerRegion.parse(m.optJSONObject("playerRect"))
    }
    fun levelRegion(tabId:String):PlayerRegion? {
        val m=metadata[tabId] ?: return null
        if (!m.optBoolean("levelOverlay") || android.os.SystemClock.elapsedRealtime()-m.optLong("levelSeen",-2000L)>1000L) return null
        return inlinePlayerRegion(tabId)
    }
    fun browserAspect(tabId:String):Double {
        val m=metadata[tabId] ?: return 16.0/9
        val w=m.optDouble("videoWidth",0.0);val h=m.optDouble("videoHeight",0.0)
        return if(w.isFinite() && h.isFinite() && w>0 && h>0)w/h else 16.0/9
    }
    fun browserPipEligible(tabId:String):Boolean {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId} ?: return false
        return BrowserPlaybackPolicy.eligible(tab.content.url,metadata[tabId]?.optBoolean("kids",true),active!=null)
    }
    suspend fun prepareBrowserPresentation(tabId:String,action:String,resume:Boolean=false):Boolean {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId} ?: return false
        val port=ports[tab.engineState.engineSession] ?: return false
        val token=UUID.randomUUID().toString()
        val ready=kotlinx.coroutines.CompletableDeferred<Boolean>();presentationReady[token]=tabId to ready
        return try {
            port.postMessage(JSONObject().put("type","mini").put("id",videoId(tab.content.url)).put("action",action).put("token",token).put("resume",resume).put("windowWidthPx",app.browserWindowWidthPx).put("windowHeightPx",app.browserWindowHeightPx))
            kotlinx.coroutines.withTimeoutOrNull(1500){ready.await()}==true
        }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){false}finally{presentationReady.remove(token)}
    }
    fun browserPresentationCommand(tabId:String,action:String,position:Double=0.0):Boolean {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId} ?: return false
        val port=ports[tab.engineState.engineSession] ?: return false
        return runCatching {port.postMessage(JSONObject().put("type","mini").put("id",videoId(tab.content.url)).put("action",action).put("position",position).put("windowWidthPx",app.browserWindowWidthPx).put("windowHeightPx",app.browserWindowHeightPx));true}.getOrDefault(false)
    }
    fun manuallySelected(tabId:String,id:String)=manual[tabId]==id
    fun automaticHdr(tabId:String,id:String)=enabled && metadata[tabId]?.let {it.optString("id")==id && it.optBoolean("hdr")}==true
    fun chooseNative(tabId:String,id:String) {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId && videoId(it.content.url)==id} ?: return
        if(tabId!=app.store.state.selectedTabId || active!=null)return
        if(metadata[tabId]?.let {it.optString("id")==id && it.optBoolean("restricted")}==true){onNotice?.invoke("This video requires the YouTube web player.");return}
        val port=ports[tab.engineState.engineSession]
        if(port==null){onNotice?.invoke("Video not ready. Try again after the page loads.");return}
        manual[tabId]=id
        if(runCatching {port.postMessage(JSONObject().put("type","play-native").put("id",id))}.isFailure){manual.remove(tabId);onNotice?.invoke("Video not ready. Try again.")}
    }
    fun chooseBrowser(tabId:String,id:String) {
        val tab=app.store.state.tabs.firstOrNull {it.id==tabId && videoId(it.content.url)==id} ?: return
        if(tabId!=app.store.state.selectedTabId)return
        if(automaticHdr(tabId,id)){onNotice?.invoke("To watch HDR videos in the YouTube web player, choose Never under Use GeckoTube player for in Settings.");return}
        manual.remove(tabId)
        ports[tab.engineState.engineSession]?.let {port ->runCatching {port.postMessage(JSONObject().put("type","use-browser").put("id",id))}}
    }
    fun nativeExtrasCommand(r:Request,action:String,data:JSONObject=JSONObject()):Boolean {
        if(!valid(r))return false
        return runCatching {r.port.postMessage(data.put("type","native-extras").put("id",r.id).put("token",r.token).put("action",action));true}.getOrDefault(false)
    }
    fun settingsChanged() {if((!inAppMiniEnabled && !app.retainedHome.enabled) || onFeedVideo==null)feedStart=null;ports.values.forEach(::sendSettings)}
    fun valid(r:Request)=active?.token==r.token && app.store.state.tabs.any {it.id==r.tabId && videoId(it.content.url)==r.id}
    private fun releaseMessage(r:Request,position:Double,resume:Boolean,bypass:Boolean=true) {
        runCatching {r.port.postMessage(JSONObject().put("type","release").put("id",r.id).put("position",position).put("resume",resume).put("bypass",bypass))}
    }
    fun release(r:Request,position:Double,resume:Boolean,bypass:Boolean=true) {
        if(active?.token!=r.token)return
        val same=valid(r);active=null
        if(bypass)manual.remove(r.tabId)
        releaseMessage(r,position,same && resume,bypass)
    }
}
