package com.harmotube.android

import android.app.PictureInPictureParams
import android.app.PictureInPictureUiState
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import mozilla.components.ui.widgets.VerticalSwipeRefreshLayout
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.createTab
import mozilla.components.concept.engine.EngineView
import mozilla.components.feature.session.*
import mozilla.components.lib.state.ext.flow
import mozilla.components.lib.state.ext.flowScoped
import java.io.FileDescriptor
import java.io.PrintWriter

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : AppCompatActivity(),GeckoClonePip.Host {
    private val app get()=application as HarmoApplication
    private lateinit var root:LinearLayout
    private lateinit var signInBar:LinearLayout
    private lateinit var frame:FrameLayout
    private val watchPoster by lazy { WatchStartPoster(frame,engineView.asView(),app.hdr) }
    private lateinit var inlineNative:NativeInlineHost
    private lateinit var swipe:SwipeRefreshLayout
    private var cloneCover:FrameLayout?=null
    private var cloneView:org.mozilla.geckoview.GeckoView?=null
    private var cloneDisplayWatch:CloneDisplayWatch?=null
    private val clonePipeline get()=prefs.getBoolean("gecko_clone_pip",true)
    private lateinit var engineView:EngineView
    private lateinit var mini:LegacyMiniPlayer
    private lateinit var session:SessionFeature
    private lateinit var fullscreen:FullScreenFeature
    private lateinit var refresh:SwipeRefreshFeature
    private val foldOrientation by lazy { FoldOrientation(this) { app.store.state.selectedTab?.content?.fullScreen == true ||
        (::inlineNative.isInitialized && inlineNative.expanded) } }
    private lateinit var orientation:BrowserOrientationFeature
    private var settingsPane:View?=null
    private var observation:CoroutineScope?=null
    private val ui=MainScope()
    private var websiteBackJob:Job?=null
    private var nativeChannelJob:Job?=null
    private data class DragSource(val tab:String,val video:String,val token:String)
    private val pipDrag by lazy {PipDragGesture(dp(16).toFloat(),dp(80).toFloat())}
    private var dragSource:DragSource?=null
    private var pendingDrag:DragSource?=null
    private var dragJob:Job?=null
    private val nativePipDrag by lazy {PipDragGesture(dp(16).toFloat(),dp(80).toFloat())}
    private var nativeDragTracking=false
    private var videoSwipe=false
    private var videoSwipeConsumed=false
    private var videoDownX=0f
    private var videoDownY=0f
    private var enteringPip=false
    private var wasSystemPip=false
    private var nativeLaunching=false
    private var inFullscreen=false
    private val prefs by lazy {getSharedPreferences("settings",MODE_PRIVATE)}
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun tabSurface(selected:Boolean=false)=android.graphics.drawable.GradientDrawable().apply {
        setColor(if(selected)Color.rgb(62,62,70) else Color.rgb(32,32,38))
        cornerRadius=dp(10).toFloat()
        setStroke(dp(1),if(selected)Color.rgb(130,130,145) else Color.rgb(50,50,60))
    }
    private fun button(label:String,hint:String,action:()->Unit)=Button(this).apply {
        text=label;contentDescription=hint;minWidth=0;minimumWidth=0;minHeight=0;minimumHeight=0
        isAllCaps=false;textSize=14f;gravity=Gravity.CENTER;setPadding(dp(8),0,dp(8),0)
        backgroundTintList=null;stateListAnimator=null;elevation=0f
        setTextColor(android.content.res.ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf(Color.rgb(100,100,112),Color.rgb(230,230,236))))
        val ripple=android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(Color.argb(55,210,210,230)),tabSurface(),tabSurface())
        background=android.graphics.drawable.InsetDrawable(ripple,dp(2))
        setOnClickListener {action()}
    }
    private fun toolbarButton(label:String,hint:String,action:()->Unit)=button(label,hint,action).apply {textSize=22f;setPadding(0,0,0,0)}
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState);app.notifications.bindToActivity(this)
        root=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL;setBackgroundColor(Color.rgb(16,16,20))}
        root.setOnApplyWindowInsetsListener {v,i ->val b=i.getInsets(WindowInsets.Type.systemBars());if(enteringPip || isInPictureInPictureMode)v.setPadding(0,0,0,0) else v.setPadding(b.left,b.top,b.right,b.bottom);i}
        signInBar=LinearLayout(this).apply {gravity=Gravity.CENTER_VERTICAL;visibility=View.GONE}
        signInBar.addView(TextView(this).apply {text="accounts.google.com";setTextColor(Color.LTGRAY);textSize=12f;setPadding(dp(12),0,0,0)},LinearLayout.LayoutParams(0,dp(48),1f))
        signInBar.addView(toolbarButton("⟳","Reload sign-in page"){reloadSignIn()}.apply {tooltipText="Reload sign-in page"},LinearLayout.LayoutParams(dp(48),dp(48)))
        root.addView(signInBar,LinearLayout.LayoutParams(-1,-2))
        frame=FrameLayout(this);root.addView(frame,LinearLayout.LayoutParams(-1,0,1f))
        engineView=app.engine.createView(this)
        swipe=VerticalSwipeRefreshLayout(this).apply {setColorSchemeColors(Color.rgb(255,89,94));setDistanceToTriggerSync(dp(128));setSlingshotDistance(dp(128));addView(engineView.asView(),FrameLayout.LayoutParams(-1,-1))}
        frame.addView(swipe,FrameLayout.LayoutParams(-1,-1));setContentView(root)
        session=SessionFeature(app.store,app.sessions.goBack,app.sessions.goForward,engineView)
        mini=app.legacyMini.create(this,frame,session,ui){renderTabs();showBar(true)}
        frame.addOnLayoutChangeListener {_,_,_,_,_,_,_,_,_ ->
            // Outer window includes browser chrome/insets; the keyboard only reduces the viewport.
            if(enteringPip || isInPictureInPictureMode)return@addOnLayoutChangeListener
            val bounds=windowManager.currentWindowMetrics.bounds
            val width=bounds.width();val height=bounds.height()
            if(width>0 && height>0 && (app.browserWindowWidthPx!=width || app.browserWindowHeightPx!=height)){
                app.browserWindowWidthPx=width;app.browserWindowHeightPx=height
                if(app.clonePip.active)app.hdr.settingsChanged()
                app.legacyMini.source?.let {app.hdr.browserPresentationCommand(it,"window-metrics")}
            }
        }
        orientation=BrowserOrientationFeature(this,app.engine,app.store,foldOrientation)
        refresh=SwipeRefreshFeature(app.store,app.sessions.reload,swipe,onRefreshCallback={showBar(true)})
        swipe.setOnChildScrollUpCallback {layout,child -> !pullRefreshAllowed() || refresh.canChildScrollUp(layout,child)}
        swipe.setOnRefreshListener {if(pullRefreshAllowed())refresh.onRefresh() else updatePullRefresh()}
        fullscreen=FullScreenFeature(app.store,app.sessions,fullScreenChanged={on ->
            if(on)watchPoster.clear("fullscreen")
            inFullscreen=on;foldOrientation.refresh();mini.hide(on);updatePullRefresh();showBar(!on,false)
            if(on)restoreBrowserFullscreenBars() else window.insetsController?.show(WindowInsets.Type.systemBars())
        })
        inlineNative=NativeInlineHost(this,foldOrientation,app,frame,engineView.asView(),ui,
            {full,pip ->inlinePresentation(full,pip)},{launchSeparateNative()},{updateBrowserPip()})
        onBackPressedDispatcher.addCallback(this,object:OnBackPressedCallback(true){override fun handleOnBackPressed(){back()}})
        val fixture=BuildConfig.DEBUG && intent?.getBooleanExtra("public_playback_fixture",false)==true
        if(app.store.state.tabs.isEmpty())ui.launch {
            app.firstDocumentReady.await()
            addTab(if(fixture)"https://m.youtube.com/watch?v=tO01J-M3g0U" else "https://m.youtube.com/")
        }
        else if(fixture)handleDebugFixture(intent)
    }
    /** Initial browsing document only; feed/watch/PiP sessions remain internally managed. */
    private fun addTab(url:String="https://m.youtube.com/") {
        if(app.store.state.tabs.isNotEmpty())return
        val tab=createTab(url);app.retainedHome.remember(tab.id,url)
        app.store.dispatch(TabListAction.AddTabAction(tab,select=true));renderTabs()
    }
    /** Retained UI hook: update sign-in recovery without presenting a tab bar. */
    private fun renderTabs(){showBar(true,false)}
    private fun reloadSignIn(){
        val tab=app.store.state.selectedTab ?: return
        if(!BrowserUiPolicy.signInRecovery(tab.content.url,inFullscreen || settingsPane!=null || enteringPip || isInPictureInPictureMode))return
        app.sessions.reload(tab.id,mozilla.components.concept.engine.EngineSession.LoadUrlFlags.select(mozilla.components.concept.engine.EngineSession.LoadUrlFlags.BYPASS_CACHE))
    }
    @Suppress("UNUSED_PARAMETER")
    private fun showBar(show:Boolean,animate:Boolean=true) {
        if(::signInBar.isInitialized)signInBar.visibility=if(BrowserUiPolicy.signInRecovery(app.store.state.selectedTab?.content?.url.orEmpty(),inFullscreen || settingsPane!=null || enteringPip || isInPictureInPictureMode))View.VISIBLE else View.GONE
    }
    private fun handleDebugFixture(intent:Intent?) {
        if(BuildConfig.DEBUG && intent?.getBooleanExtra("public_playback_fixture",false)==true)app.sessions.loadUrl("https://m.youtube.com/watch?v=tO01J-M3g0U")
    }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);handleDebugFixture(intent)}
    private fun settings() {
        if(settingsPane!=null)return
        watchPoster.clear("settings")
        val page=SettingsPage(this){closeSettings()}
        fun heading(text:String){page.section(text)}
        fun toggle(text:String,key:String,default:Boolean=true,summary:String="",changed:()->Unit={}) {
            page.toggle(text,summary,prefs.getBoolean(key,default)){value ->prefs.edit().putBoolean(key,value).apply();changed()}
        }
        val playback=PlaybackSettings(prefs)
        fun rebuild(){frame.removeView(page);settingsPane=null;settings()}
        heading("Playback")
        if (foldOrientation.available) {
            toggle("Keep folded screen in portrait", FoldOrientation.KEY,
                summary="Keep browsing in portrait on the cover screen. Fullscreen video can rotate.") { foldOrientation.start() }
        }
        page.action("Use GeckoTube player for",playback.nativeMode.label){
            val modes=PlaybackSettingsPolicy.Native.entries
            AlertDialog.Builder(this).setTitle("Use GeckoTube player for")
                .setSingleChoiceItems(modes.map {it.label}.toTypedArray(),modes.indexOf(playback.nativeMode)){dialog,index ->
                    playback.native(modes[index]);app.hdr.settingsChanged();dialog.dismiss();rebuild()
                }.setNegativeButton("Cancel",null).show()
        }
        page.note("Other videos use the YouTube web player. Your choice applies when you start or resume a video. SDR playback in the GeckoTube player is experimental.")
        toggle("Return to feed when opening PiP","pip_gesture_home",false,summary="Back or swipe down opens picture-in-picture and returns to the feed you came from, such as Home, Subscriptions or You.")
        page.action("When leaving GeckoTube",playback.leavingMode.label){
            val modes=PlaybackSettingsPolicy.Leaving.entries
            AlertDialog.Builder(this).setTitle("When leaving GeckoTube")
                .setSingleChoiceItems(modes.map {it.label}.toTypedArray(),modes.indexOf(playback.leavingMode)){dialog,index ->
                    playback.leaving(modes[index]);app.hdr.settingsChanged();updateBrowserPip();dialog.dismiss();rebuild()
                }.setNegativeButton("Cancel",null).show()
        }
        page.note("Applies to both the GeckoTube player and the YouTube web player. Browse and Back still offer in-app PiP. An already-open PiP window stays open.")
        if(playback.nativeMode!=PlaybackSettingsPolicy.Native.OFF)page.action("Default GeckoTube player resolution", "${prefs.getInt("native_height",1080)}p"){
            val heights=intArrayOf(720,1080,1440,2160)
            AlertDialog.Builder(this).setTitle("Default GeckoTube player resolution")
                .setSingleChoiceItems(heights.map {"${it}p"}.toTypedArray(),heights.indexOf(prefs.getInt("native_height",1080))) {dialog,index ->
                    prefs.edit().putInt("native_height",heights[index]).apply();dialog.dismiss();rebuild()
                }.setNegativeButton("Cancel",null).show()
        }
        heading("Experiments")
        toggle("Swipe for volume and brightness",PlayerLevelGesture.KEY,true,summary="With video controls visible, swipe up or down on the left for media volume or on the right for app brightness.") {
            if (!prefs.getBoolean(PlayerLevelGesture.KEY,true)) {
                val attrs=window.attributes;attrs.screenBrightness=-1f;window.attributes=attrs
            }
        }
        toggle("Google DNS for the GeckoTube player","native_google_dns",false,summary="Use Google DNS (8.8.8.8) for the next video you open in the GeckoTube player. The YouTube web player uses your device DNS.")
        toggle("GeckoTube player watch history","native_history",false,summary="Report GeckoTube player viewing progress through your signed-in YouTube page. Your account history controls apply. Reporting may be unavailable."){app.hdr.settingsChanged()}
        toggle("GeckoTube player chapters and subtitles","native_extras",false,summary="Show chapter and subtitle selectors beside the playback time in the GeckoTube player when available."){app.hdr.settingsChanged()}
        if(playback.leavingMode.audio){
            toggle("YouTube web player background-play compatibility","signed_out_background",false,summary="Try to keep the YouTube web player playing in the background. Results can vary by account. Reload a stopped video after changing this."){app.hdr.settingsChanged()}
        }else page.note("YouTube web player background-play compatibility is inactive while When leaving GeckoTube is set to Pause. Its saved choice is preserved.")
        heading("Browsing")
        toggle("Hide Shorts","hide_shorts",true,summary="Hide Shorts in feeds and navigation. Opening a Shorts page returns to YouTube Home."){app.hdr.settingsChanged()}
        toggle("Hide community posts on Home","hide_home_posts",true,summary="Hide image, text and poll posts from the Home feed. Channel posts stay available."){app.hdr.settingsChanged()}
        toggle("YouTube Anti Translate","anti_translate",summary="Prefer original titles, descriptions, chapters, thumbnails, channel branding and audio. Reload open YouTube pages after changing this option."){app.hdr.settingsChanged()}
        page.action("Reload YouTube","Apply browsing changes to the current page"){app.sessions.reload();closeSettings()}
        page.note("Pull down at the top of feeds to refresh. Disabled on video pages.")
        page.section("Advanced",collapsed=true)
        toggle("Prefer H.264 in the YouTube web player","browser_h264_compat",false,summary="Use H.264 if video displays incorrectly in the YouTube web player. This may limit video quality or HDR availability. Reload the YouTube page after changing."){app.hdr.settingsChanged()}
        heading("About")
        page.note("GeckoTube ${BuildConfig.VERSION_NAME}\nYouTube with Mozilla GeckoView. Your playback setting controls when the GeckoTube player opens. Restricted videos use the YouTube web player. No PC or download is required.")
        page.action("Licenses","Third-party software and acknowledgements"){closeSettings();app.sessions.loadUrl("about:license")}
        settingsPane=page;inlineNative.obscure(true);frame.addView(page,FrameLayout.LayoutParams(-1,-1));swipe.visibility=View.INVISIBLE;swipe.isEnabled=false;showBar(false,false)
    }
    private fun pullRefreshAllowed()=BrowserUiPolicy.pullRefresh(app.store.state.selectedTab?.content?.url.orEmpty(),
        inFullscreen,settingsPane!=null,dragSource!=null || videoSwipe || videoSwipeConsumed,enteringPip || isInPictureInPictureMode)
    private fun updatePullRefresh(){
        if(!::swipe.isInitialized)return
        val allowed=pullRefreshAllowed();swipe.isEnabled=allowed
        if(!allowed)swipe.isRefreshing=false
    }
    private fun closeSettings(){inlineNative.obscure(false);mini.hide(inFullscreen);settingsPane?.let {frame.removeView(it)};settingsPane=null;swipe.visibility=View.VISIBLE;updatePullRefresh();showBar(true,false)}
    private fun cancelDragHandoff(){
        dragJob?.cancel();dragJob=null
        pendingDrag?.let {app.hdr.browsePipCommand(it.tab,"drag-abort",it.token)};pendingDrag=null
        dragSource?.let {app.hdr.browsePipCommand(it.tab,"drag-abort",it.token)};dragSource=null;pipDrag.invalidate()
    }
    private fun shortLandscape(): Boolean {
        val config = resources.configuration
        return config.orientation == Configuration.ORIENTATION_LANDSCAPE && config.screenHeightDp < 600
    }

    private fun finishPipDrag(source:DragSource){
        val attempt=app.pipDiagnostics.begin(PipDiagnostics.Trigger.Drag)
        app.pipDiagnostics.record(attempt,PipDiagnostics.Stage.GestureReleased);pendingDrag=source
        dragJob=ui.launch {
            try {
                when(app.hdr.finishBrowseDrag(source.tab,source.video,source.token)){
                    HdrBridge.DragResult.Ready -> app.pipDiagnostics.record(attempt,PipDiagnostics.Stage.CancelAcknowledged)
                    HdrBridge.DragResult.Rejected -> {app.pipDiagnostics.record(attempt,PipDiagnostics.Stage.HandoffRejected);app.hdr.browsePipCommand(source.tab,"drag-abort",source.token);Toast.makeText(this@MainActivity,"The YouTube web player could not open picture-in-picture.",Toast.LENGTH_SHORT).show();return@launch}
                    HdrBridge.DragResult.Timeout -> {app.pipDiagnostics.record(attempt,PipDiagnostics.Stage.HandoffTimeout);app.hdr.browsePipCommand(source.tab,"drag-abort",source.token);Toast.makeText(this@MainActivity,"The YouTube web player could not open picture-in-picture.",Toast.LENGTH_SHORT).show();return@launch}
                }
                if(app.store.state.selectedTabId!=source.tab || app.store.state.selectedTab?.content?.url?.let {HdrBridge.videoId(it)}!=source.video ||
                    shortLandscape() || settingsPane!=null || inFullscreen || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) || !requestBrowsePip(PipDiagnostics.Trigger.Drag,attempt))
                    app.pipDiagnostics.record(attempt,PipDiagnostics.Stage.SourceChanged)
            }catch(e:CancellationException){app.pipDiagnostics.record(attempt,PipDiagnostics.Stage.HandoffCancelled);throw e}
            finally{if(pendingDrag==source)pendingDrag=null}
        }
    }
    private val levelGesture by lazy { PlayerLevelGesture(this) }
    private fun levelBounds(): android.graphics.Rect? {
        if (!::mini.isInitialized || settingsPane!=null || enteringPip || mini.source!=null || app.clonePip.browsing) return null
        if (::inlineNative.isInitialized && inlineNative.active) return inlineNative.levelBounds()
        val tab=app.store.state.selectedTab ?: return null
        val region=app.hdr.levelRegion(tab.id) ?: return null
        val view=engineView.asView()
        val xy=IntArray(2);view.getLocationOnScreen(xy)
        val b=region.bounds(xy[0],xy[1],view.width,view.height) ?: return null
        return android.graphics.Rect(b[0],b[1],b[2],b[3])
    }
    override fun dispatchTouchEvent(event:MotionEvent):Boolean {
        if(event.actionMasked==MotionEvent.ACTION_DOWN){app.retainedHome.cancelChannel();nativeChannelJob?.cancel();nativeChannelJob=null;websiteBackJob?.cancel();websiteBackJob=null}
        if(!::mini.isInitialized)return super.dispatchTouchEvent(event)
        levelGesture.dispatch(event, ::levelBounds) { super.dispatchTouchEvent(it) }?.let { return it }
        if(event.actionMasked==MotionEvent.ACTION_DOWN){
            nativeDragTracking=!shortLandscape() && ::inlineNative.isInitialized && settingsPane==null && inlineNative.containsScreenPoint(event.rawX,event.rawY)
            if(nativeDragTracking)nativePipDrag.begin(event.rawX,event.rawY)
        }
        if(nativeDragTracking){
            if(event.pointerCount>1)nativePipDrag.invalidate()
            if(event.actionMasked==MotionEvent.ACTION_MOVE && nativePipDrag.move(event.rawX,event.rawY)){
                val cancel=MotionEvent.obtain(event);cancel.action=MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel);cancel.recycle()
            }
            val claimed=nativePipDrag.claimed
            if(event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL){
                val commit=nativePipDrag.release(event.rawX,event.rawY,event.actionMasked==MotionEvent.ACTION_CANCEL)
                nativeDragTracking=false
                if(commit && !requestGestureNativePip())Toast.makeText(this,"The GeckoTube player is not ready for picture-in-picture.",Toast.LENGTH_SHORT).show()
            }
            if(claimed)return true
            if(nativeDragTracking)return super.dispatchTouchEvent(event)
        }
        if(event.actionMasked==MotionEvent.ACTION_DOWN){
            cancelDragHandoff()
            videoSwipeConsumed=false;videoSwipe=false
            val tab=app.store.state.selectedTab
            val location=IntArray(2);engineView.asView().getLocationOnScreen(location)
            val region=tab?.let {app.hdr.inlinePlayerRegion(it.id)}
            if(!shortLandscape() && !inFullscreen && settingsPane==null && region?.contains(event.rawX,event.rawY,location[0],location[1],engineView.asView().width)==true){
                if(canBrowsePip() && tab!=null){
                    val source=DragSource(tab.id,HdrBridge.videoId(tab.content.url),java.util.UUID.randomUUID().toString())
                    dragSource=source;pipDrag.begin(event.rawX,event.rawY);app.hdr.browsePipCommand(source.tab,"drag-arm",source.token)
                    swipe.isEnabled=false
                }else if(mini.canEnter()){videoSwipe=true;videoDownX=event.rawX;videoDownY=event.rawY;swipe.isEnabled=false}
            }
        }
        dragSource?.let {source ->
            if(event.pointerCount>1 || app.store.state.selectedTabId!=source.tab || app.store.state.selectedTab?.content?.url?.let {HdrBridge.videoId(it)}!=source.video){
                pipDrag.invalidate();app.hdr.browsePipCommand(source.tab,"drag-abort",source.token)
            }
            if(event.actionMasked==MotionEvent.ACTION_MOVE && pipDrag.move(event.rawX,event.rawY)){
                val cancel=MotionEvent.obtain(event);cancel.action=MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel);cancel.recycle()
                app.hdr.browsePipCommand(source.tab,"drag-cancel",source.token)
                swipe.isRefreshing=false
            }
            val claimed=pipDrag.claimed
            if(event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL){
                val commit=pipDrag.release(event.rawX,event.rawY,event.actionMasked==MotionEvent.ACTION_CANCEL)
                dragSource=null;swipe.post {updatePullRefresh()}
                if(commit)finishPipDrag(source) else app.hdr.browsePipCommand(source.tab,"drag-abort",source.token)
            }
            return if(claimed)true else super.dispatchTouchEvent(event)
        }
        // Preserve the legacy floating-browser gesture when the Gecko pipeline is disabled.
        if(videoSwipe && event.pointerCount>1){videoSwipe=false;updatePullRefresh()}
        if(videoSwipe && event.actionMasked==MotionEvent.ACTION_MOVE && VideoSwipePolicy.downward(event.rawX-videoDownX,event.rawY-videoDownY,dp(80).toFloat())){
            val cancel=MotionEvent.obtain(event);cancel.action=MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel);cancel.recycle();videoSwipe=false;videoSwipeConsumed=true;swipe.isEnabled=false;swipe.isRefreshing=false;mini.enter()
        }
        if(event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL){videoSwipe=false;swipe.post {updatePullRefresh()}}
        if(videoSwipeConsumed){if(event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL)videoSwipeConsumed=false;return true}
        return super.dispatchTouchEvent(event)
    }
    private fun launchSeparateNative(){nativeLaunching=true;updateBrowserPip();startActivity(Intent(this,NativeHdrActivity::class.java))}
    private fun inlinePresentation(full:Boolean,pip:Boolean){
        inFullscreen=full;enteringPip=pip
        foldOrientation.refresh()
        swipe.visibility=if(full||pip||settingsPane!=null)View.INVISIBLE else View.VISIBLE
        updatePullRefresh();showBar(!full&&!pip,false);root.requestApplyInsets()
        window.insetsController?.let {it.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;if(full||pip)it.hide(WindowInsets.Type.systemBars()) else it.show(WindowInsets.Type.systemBars())}
        updateBrowserPip()
    }
    private fun openNativeChannel(tab:String,url:String):Boolean {
        if(!inlineNative.active || settingsPane!=null || inFullscreen || nativeChannelJob?.isActive==true)return false
        if(!inlineNative.browsingPip && !inlineNative.canPip()){
            inlineNative.stop(false);return app.retainedHome.openChannel(tab,url){requestBrowsePip()}
        }
        if(!inlineNative.browsingPip && !inlineNative.requestNativeBrowsePip())return false
        nativeChannelJob=ui.launch {
            try {
                check(withTimeoutOrNull(5000){while(inlineNative.browsingPip && !inlineNative.browsingPipShown)delay(25);inlineNative.browsingPipShown}==true)
                check(app.store.state.selectedTabId==tab && app.retainedHome.showHome(forceRoot=false))
                val target=app.retainedHome.homeId ?: error("No browsing session")
                check(withTimeoutOrNull(3000){app.store.flow().first {it.selectedTabId==target}}!=null)
                check(inlineNative.browsingPip && app.store.state.selectedTabId==target)
                app.sessions.loadUrl(url)
            }catch(e:CancellationException){throw e}catch(_:Exception){Toast.makeText(this@MainActivity,"Channel could not open. Please try again.",Toast.LENGTH_SHORT).show()}
            finally{if(nativeChannelJob===currentCoroutineContext()[Job])nativeChannelJob=null}
        }
        return true
    }
    private fun home(){
        nativeChannelJob?.cancel();nativeChannelJob=null
        if(::inlineNative.isInitialized && inlineNative.active){
            if(inlineNative.browsingPip){app.retainedHome.showHome();return}
            if(inlineNative.canPip() && inlineNative.requestNativeBrowsePip(true))return
            stopNativeAndShowHome();return
        }
        app.retainedHome.cancelChannel();nativeChannelJob?.cancel();nativeChannelJob=null
        cancelDragHandoff()
        if(app.retainedHome.enabled){
            if(app.retainedHome.transitioning){app.retainedHome.showHome();return}
            if(app.retainedHome.homeSelected){scrollFeedToTop();return}
            if(app.clonePip.browsing && app.clonePip.active){if(app.retainedHome.showHome()){showBar(true);return}}
            if(canBrowsePip()){
                app.retainedHome.deferHomeForPip()
                if(requestBrowsePip(PipDiagnostics.Trigger.Home))return
                app.retainedHome.pipClosed()
            }
            if(app.retainedHome.showHome()){showBar(true);return}
        }
        app.clonePip.close(false)
        if(!mini.enter("https://m.youtube.com/"))app.sessions.loadUrl("https://m.youtube.com/")
        app.store.state.selectedTabId?.let {app.retainedHome.remember(it,"https://m.youtube.com/")};showBar(true)
    }
    /** A rejected native PiP request must not trap navigation or leave hidden audio. */
    private fun stopNativeAndShowHome(){
        inlineNative.stop(false)
        app.retainedHome.cancelChannel();nativeChannelJob?.cancel();nativeChannelJob=null
        cancelDragHandoff()
        if(!app.retainedHome.showHome()){
            app.sessions.loadUrl("https://m.youtube.com/")
            app.store.state.selectedTabId?.let {app.retainedHome.remember(it,"https://m.youtube.com/")}
        }
        showBar(true)
    }
    private fun scrollFeedToTop(){
        GeckoClonePip.session(engineView.asView())?.panZoomController?.scrollTo(
            org.mozilla.geckoview.ScreenLength.zero(),org.mozilla.geckoview.ScreenLength.top(),
            org.mozilla.geckoview.PanZoomController.SCROLL_BEHAVIOR_AUTO)
        showBar(true)
    }
    private fun back(){
        watchPoster.clear("back")
        app.retainedHome.cancelChannel();nativeChannelJob?.cancel();nativeChannelJob=null
        cancelDragHandoff()
        if(settingsPane!=null){closeSettings();return}
        if(inlineNative.active && inlineNative.expanded){inlineNative.fullscreen(false);return}
        if(websiteBackJob?.isActive==true)return
        val selected=app.store.state.selectedTab ?: return
        websiteBackJob=ui.launch {
            if(app.hdr.consumeWebsiteBack(selected.id,selected.content.url))return@launch
            if(app.store.state.selectedTabId!=selected.id || app.store.state.selectedTab?.content?.url!=selected.content.url ||
                !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))return@launch
            backAfterWebsite()
        }
    }
    private fun backFromPipWatch(pipShown:Boolean):Boolean {
        val url=app.store.state.selectedTab?.content?.url.orEmpty()
        return BrowserUiPolicy.pipWatchHome(url,pipShown) && app.retainedHome.showHome()
    }
    private fun backAfterWebsite(){
        if(inlineNative.active){
            if(inlineNative.expanded)inlineNative.fullscreen(false)
            else if(inlineNative.browsingPip){
                if(backFromPipWatch(inlineNative.browsingPipShown))return
                if(engineView.canScrollVerticallyUp())scrollFeedToTop() else if(!app.retainedHome.backToHome())startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            else if(!inlineNative.canPip() || !requestGestureNativePip())stopNativeAndShowHome()
            return
        }
        if(fullscreen.onBackPressed())return
        val tab=app.store.state.selectedTab
        if(tab!=null)app.youNavigation.observe(tab.id,tab.content.url)
        if(tab!=null && (BrowserUiPolicy.websiteHistory(tab.content.url, app.clonePip.active || app.browserPip!=null || mini.source!=null || app.retainedHome.transitioning, (app.youNavigation.fromYou(tab.id) || app.youNavigation.fromSubscriptionsChannel(tab.id,tab.content.url))) || tab.content.url=="about:license")){
            if(tab.content.canGoBack)app.sessions.goBack(tab.id)
            else {
                val source=app.youNavigation.origin(tab.id)
                if(source!=null && app.store.state.tabs.any {it.id==source})app.store.dispatch(TabListAction.SelectTabAction(source))
                else app.sessions.loadUrl("https://m.youtube.com/")
            }
            return
        }
        if(app.retainedHome.transitioning)return
        val pip=app.clonePip.browsing && app.clonePip.active
        if(backFromPipWatch(pip && app.clonePip.ready))return
        when(BrowserUiPolicy.backAction(pip && !app.clonePip.ready,pip || mini.source!=null,
            canBrowsePip() || mini.canEnter(),!engineView.canScrollVerticallyUp())){
            BrowserUiPolicy.BackAction.WAIT -> Unit
            BrowserUiPolicy.BackAction.ENTER_PIP -> {if(!requestBrowsePip(PipDiagnostics.Trigger.Back))mini.enter();showBar(true)}
            BrowserUiPolicy.BackAction.SCROLL_TOP -> scrollFeedToTop()
            BrowserUiPolicy.BackAction.HOME -> {if(!app.retainedHome.backToHome())startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
        }
    }
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onStart(){
        super.onStart();foldOrientation.start();inlineNative.resumeOwner();session.start();fullscreen.start();orientation.start();refresh.start();mini.start();app.clonePip.bind(this)
        app.hdr.onInlineGeometry={r,covered ->inlineNative.geometry(r,covered)}
        app.hdr.onInlineSeek={seconds ->inlineNative.seek(seconds)}
        app.hdr.onInlineGone={inlineNative.stop(false)}
        app.hdr.onPosterEvent={event,region ->
            if(event=="layout"){if(region!=null)watchPoster.place(region)} else watchPoster.clear(event)
        }
        app.hdr.onPreparePoster={tab,url,region ->
            if(!inFullscreen && settingsPane==null && !app.clonePip.active && !inlineNative.active)
                watchPoster.prepare(tab,url,region)
        }
        app.hdr.onFeedVideo={tab,url,region ->
            if(inFullscreen || settingsPane!=null)false else {
                val ordinaryOpen = !app.clonePip.active && !inlineNative.browsingPip && app.retainedHome.enabled
                if(ordinaryOpen && region!=null)watchPoster.prepare(tab,url,region)
                if(inlineNative.browsingPip)inlineNative.stop(false)
                val opened=if(app.retainedHome.enabled)app.retainedHome.openFromHome(tab,url) else mini.openFromFeed(tab,url)
                if(opened && ordinaryOpen && region!=null)app.retainedHome.watchId?.let {
                    watchPoster.show(tab,url,it)
                }
                opened
            }
        }
        app.hdr.onWebsiteSettings={if(inFullscreen || settingsPane!=null)false else {settings();true}}
        app.hdr.onWebsiteHome={if(inFullscreen || settingsPane!=null)false else {home();true}}
        app.hdr.onChannelNavigate={tab,url ->if(inFullscreen || settingsPane!=null)false else if(inlineNative.active)openNativeChannel(tab,url) else app.retainedHome.openChannel(tab,url){requestBrowsePip()}}
        app.legacyMini.onNavigate={_,url ->if(inFullscreen || settingsPane!=null)false else mini.enter(url)}
        app.hdr.onPresentationState={tab,s ->
            mini.status(tab,s)
            app.browserPip?.takeIf {it.matches(tab,s.optString("id"))}?.let {pip ->
                if(s.optInt("width")>0 && s.optInt("height")>0)pip.aspect=s.optInt("width").toDouble()/s.optInt("height")
            }
            updateBrowserPip()
        }
        app.hdr.settingsChanged()
        app.hdr.onBrowserPlaying={tab ->mini.playing(tab)}
        app.hdr.onNotice={Toast.makeText(this,it,Toast.LENGTH_LONG).show()}
        app.hdr.onRequest={r ->if(settingsPane!=null || isFinishing)false else {app.clonePip.close(false);mini.close();if(!prefs.getBoolean("inline_native",true) || inFullscreen || !inlineNative.start(r))launchSeparateNative();updateBrowserPip();true}}
        observation=app.store.flowScoped(dispatcher=Dispatchers.Main) {flow ->flow.map {it.selectedTabId to it.tabs.map {tab ->listOf(tab.id,tab.content.title,tab.content.url,tab.mediaSessionState?.playbackState)}}.distinctUntilChanged().collect {watchPoster.reconcile(app.store.state.selectedTabId,HdrBridge.videoId(app.store.state.selectedTab?.content?.url.orEmpty()));app.youNavigation.reconcile(app.store.state.tabs.map {it.id to it.content.url},app.store.state.selectedTabId);inlineNative.reconcile();app.retainedHome.reconcile();app.clonePip.reconcile();mini.reconcile();renderTabs();updatePullRefresh();updateBrowserPip()}}
        renderTabs();updatePullRefresh()
        if(isInPictureInPictureMode){wasSystemPip=true;browserPipUi(true);if(app.clonePip.active)app.clonePip.notifyMode(true) else notifyBrowserPip(true)}
    }
    private fun pipTab(state:BrowserPipState)=app.store.state.tabs.firstOrNull {state.matches(it.id,HdrBridge.videoId(it.content.url))}
    private fun browserPipCandidate():BrowserPipState? {
        app.clonePip.state?.let {return it}
        app.browserPip?.takeIf {pipTab(it)!=null}?.let {return it}
        if(mini.source!=null){
            if(!mini.playing)return null
            val tab=app.store.state.tabs.firstOrNull {it.id==mini.source} ?: return null
            return BrowserPipState(tab.id,HdrBridge.videoId(tab.content.url),true,mini.pipAspect)
        }
        val tab=app.store.state.selectedTab ?: return null
        if(!app.hdr.browserPipEligible(tab.id) || tab.mediaSessionState?.playbackState!=mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState.PLAYING)return null
        return BrowserPipState(tab.id,HdrBridge.videoId(tab.content.url),false,app.hdr.browserAspect(tab.id))
    }
    private fun canBrowserPip(forBrowsing:Boolean=false):Boolean {
        if(!::mini.isInitialized || app.clonePip.browsing)return false
        val candidate=browserPipCandidate()
        val playing=candidate?.let {pipTab(it)?.mediaSessionState?.playbackState==mozilla.components.concept.engine.mediasession.MediaSession.PlaybackState.PLAYING}==true
        return BrowserPlaybackPolicy.canSystemPip(candidate!=null,playing,forBrowsing || prefs.getBoolean("browser_pip",true),nativeLaunching || app.hdr.active!=null,settingsPane!=null)
    }
    private fun browserPipParams():PictureInPictureParams {
        val ratio=(browserPipCandidate()?.aspect ?: 16.0/9).coerceIn(1.0/2.38,2.38)
        val b=PictureInPictureParams.Builder().setAspectRatio(Rational((ratio*10000).toInt(),10000))
        val rect=if(mini.source!=null)mini.pipRect() else android.graphics.Rect().also {engineView.asView().getGlobalVisibleRect(it)}
        if(mini.source==null){
            val location=IntArray(2);engineView.asView().getLocationOnScreen(location)
            browserPipCandidate()?.let {candidate ->app.hdr.inlinePlayerRegion(candidate.tabId)?.bounds(location[0],location[1],engineView.asView().width,engineView.asView().height)}?.let {rect.set(it[0],it[1],it[2],it[3])}
        }
        if(!enteringPip && !isInPictureInPictureMode && !rect.isEmpty)b.setSourceRectHint(rect)
        if(Build.VERSION.SDK_INT>=31)b.setAutoEnterEnabled(canBrowserPip()).setSeamlessResizeEnabled(false)
        return b.build()
    }
    private fun updateBrowserPip(){
        if(::inlineNative.isInitialized && inlineNative.active){if(!isFinishing)runCatching {setPictureInPictureParams(inlineNative.pipParams())};return}
        if(::mini.isInitialized && !isFinishing && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
            runCatching {setPictureInPictureParams(browserPipParams())}
    }
    private fun notifyBrowserPip(on:Boolean){app.browserPip?.let {pipTab(it)?.engineState?.engineSession?.onPipModeChanged(on)}}
    private fun browserPipUi(on:Boolean){
        enteringPip=on
        if(app.clonePip.active){
            mini.hide(true);swipe.visibility=View.INVISIBLE;showBar(false,false);root.requestApplyInsets();return
        }
        val pip=app.browserPip
        mini.systemPip(on && pip?.mini==true)
        // Inline/fullscreen keep their current display; only the retained mini overlays a browse page.
        swipe.visibility=if(on && pip?.mini==true || settingsPane!=null)View.INVISIBLE else View.VISIBLE
        showBar(!on,false);root.requestApplyInsets()
        if(on && pip!=null)app.hdr.browserPresentationCommand(pip.tabId,"enter")
    }
    private fun prepareBrowserPip():Boolean {
        if(app.browserPip==null){
            val candidate=browserPipCandidate() ?: return false
            // Queue the video-only CSS before Android shrinks the current display. No view/session transfer.
            if(!app.hdr.browserPresentationCommand(candidate.tabId,"enter"))return false
            app.browserPip=candidate
        }
        browserPipUi(true)
        return true
    }
    private fun restoreBrowserPip(){
        val pip=app.browserPip
        notifyBrowserPip(false)
        browserPipUi(false)
        if(pip!=null && !pip.mini && pipTab(pip)!=null){
            app.hdr.browserPresentationCommand(pip.tabId,"leave")
            frame.post {if(app.browserPip==null && pipTab(pip)!=null && !inFullscreen)app.hdr.browserPresentationCommand(pip.tabId,"expanded")}
        }
        app.browserPip=null
    }
    private fun canBrowsePip():Boolean {
        val candidate=browserPipCandidate()
        return clonePipeline && !app.clonePip.active && canBrowserPip(forBrowsing=true) && candidate?.mini==false && candidate.tabId==app.store.state.selectedTabId
    }
    private fun requestGestureNativePip():Boolean {
        val goHome=prefs.getBoolean("pip_gesture_home",false)
        val accepted=inlineNative.requestNativeBrowsePip(goHome,forceRoot=false)
        return accepted
    }
    private fun requestBrowsePip(trigger:PipDiagnostics.Trigger=PipDiagnostics.Trigger.Menu,attempt:PipDiagnostics.Attempt?=null):Boolean {
        if(!canBrowsePip())return false
        val candidate=browserPipCandidate() ?: return false
        val source=GeckoClonePip.session(engineView.asView()) ?: return false
        val goHome=prefs.getBoolean("pip_gesture_home",false) && trigger in listOf(PipDiagnostics.Trigger.Back,PipDiagnostics.Trigger.Drag)
        if(goHome)app.retainedHome.deferHomeForPip(forceRoot=false)
        val accepted=app.clonePip.request(source,candidate,separate=true,trigger=trigger,attempt=attempt)
        if(goHome && !accepted)app.retainedHome.pipClosed()
        updateBrowserPip();return accepted
    }
    private fun requestClonePip():Boolean {
        if(!clonePipeline || !canBrowserPip())return false
        if(app.clonePip.active)return true
        val candidate=browserPipCandidate() ?: return false
        val source=if(candidate.mini)mini.geckoSession() else GeckoClonePip.session(engineView.asView())
        return source?.let {app.clonePip.request(it,candidate)} ?: false
    }
    private fun coverCloneTransition(){
        enteringPip=true
        if(cloneCover==null){
            cloneCover=CloneVideoFrame(this){app.clonePip.state?.aspect ?: (16.0/9)}.apply {setBackgroundColor(Color.BLACK)}
            frame.addView(cloneCover,FrameLayout.LayoutParams(-1,-1))
        }
        mini.hide(true);swipe.visibility=View.INVISIBLE;showBar(false,false);root.requestApplyInsets()
    }
    private fun beginAutomaticClone(){
        if(!app.clonePip.active && !requestClonePip())return
        coverCloneTransition()
    }
    override fun showClone(session:org.mozilla.geckoview.GeckoSession){
        if(cloneView?.session===session)return
        coverCloneTransition()
        cloneDisplayWatch?.close();cloneDisplayWatch=null
        cloneView?.let {it.releaseSession();cloneCover?.removeView(it)}
        cloneView=org.mozilla.geckoview.GeckoView(this).also {view ->
            // Compose the clone explicitly above the source SurfaceView during PiP resizing.
            view.setViewBackend(org.mozilla.geckoview.GeckoView.BACKEND_TEXTURE_VIEW)
            // This already-open clone may have emitted first paint before a display attached.
            // Do not cover it waiting for a one-shot event that may never fire again.
            view.coverUntilFirstPaint(Color.TRANSPARENT)
            view.setSession(session)
            session.compositorController.setClearColor(Color.BLACK)
            cloneCover?.addView(view,FrameLayout.LayoutParams(-1,-1))
            cloneDisplayWatch=app.clonePip.watchDisplay(view,session){cloneView===view}
        }
    }
    override fun cloneReady(){
        if(isFinishing || isDestroyed){app.clonePip.close(false);return}
        updateBrowserPip()
        // Entry was already requested by Android/Home or the foreground menu action.
        // Never try a late Activity PiP entry after asynchronous setup in the background.
    }
    override fun cloneClosed(){
        cloneDisplayWatch?.close();cloneDisplayWatch=null
        cloneView?.let {it.releaseSession();cloneCover?.removeView(it)};cloneView=null
        cloneCover?.let {frame.removeView(it)};cloneCover=null
        enteringPip=false;mini.hide(inFullscreen);swipe.visibility=if(settingsPane==null)View.VISIBLE else View.INVISIBLE
        showBar(true,false);root.requestApplyInsets()
        if(isInPictureInPictureMode)finish()
    }
    override fun sourceVisible()=lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) && !isInPictureInPictureMode && !isFinishing
    override fun cloneFailed(){Toast.makeText(this,"The YouTube web player could not open picture-in-picture. Please try again.",Toast.LENGTH_LONG).show()}
    override fun onUserLeaveHint(){
        super.onUserLeaveHint()
        if(inlineNative.active){inlineNative.userLeave();return}
        if(app.clonePip.browsing)return
        if(clonePipeline){
            beginAutomaticClone()
            if(Build.VERSION.SDK_INT<31 && app.clonePip.active && !runCatching {enterPictureInPictureMode(browserPipParams())}.getOrDefault(false))app.clonePip.close(false)
            return
        }
        if(canBrowserPip()){
            val params=browserPipParams()
            if(prepareBrowserPip() && Build.VERSION.SDK_INT<31 && !runCatching {enterPictureInPictureMode(params)}.getOrDefault(false))restoreBrowserPip()
        }
    }
    override fun onPictureInPictureUiStateChanged(pipState:PictureInPictureUiState){
        super.onPictureInPictureUiStateChanged(pipState)
        if(inlineNative.active){if(Build.VERSION.SDK_INT>=35 && pipState.isTransitioningToPip)inlineNative.preparePip();return}
        if(Build.VERSION.SDK_INT>=35){
            if(pipState.isTransitioningToPip){if(clonePipeline)beginAutomaticClone() else prepareBrowserPip()}
            else if(clonePipeline && enteringPip && !isInPictureInPictureMode && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))app.clonePip.close(false)
        }
    }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode:Boolean,newConfig:Configuration){
        super.onPictureInPictureModeChanged(isInPictureInPictureMode,newConfig)
        foldOrientation.refresh()
        if(inlineNative.active){inlineNative.pip(isInPictureInPictureMode);return}
        if(isInPictureInPictureMode){wasSystemPip=true;if(clonePipeline){beginAutomaticClone();browserPipUi(true);app.clonePip.notifyMode(true)}else {prepareBrowserPip();notifyBrowserPip(true)}}
        else browserPipUi(false) // retain the source until Resume or Stop distinguishes return from dismissal.
    }
    private fun restoreBrowserFullscreenBars(){
        if(!BrowserUiPolicy.browserImmersive(inFullscreen,window.decorView.hasWindowFocus(),settingsPane!=null,
            enteringPip || isInPictureInPictureMode || app.clonePip.active,
            nativeLaunching || (::inlineNative.isInitialized && inlineNative.active)))return
        window.insetsController?.let {
            it.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsets.Type.systemBars())
        }
    }
    override fun onConfigurationChanged(newConfig:Configuration){
        super.onConfigurationChanged(newConfig)
        if (shortLandscape() && ::mini.isInitialized) {
            cancelDragHandoff()
            nativeDragTracking=false
            nativePipDrag.invalidate()
            videoSwipe=false
            videoSwipeConsumed=false
            updatePullRefresh()
        }
        foldOrientation.refresh()
        if(::inlineNative.isInitialized && inlineNative.active){inlineNative.layout();updateBrowserPip();return}
        if(isInPictureInPictureMode)browserPipUi(true) else restoreBrowserFullscreenBars()
    }
    override fun onResume(){
        super.onResume();nativeLaunching=false
        if(::inlineNative.isInitialized && inlineNative.active){inlineNative.resumed();return}
        if(!isInPictureInPictureMode && ::mini.isInitialized){wasSystemPip=false;if(app.clonePip.active && !app.clonePip.browsing)app.clonePip.close(false);if(!app.clonePip.browsing)restoreBrowserPip();updateBrowserPip()}
        restoreBrowserFullscreenBars()
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus && ::inlineNative.isInitialized && inlineNative.active && inlineNative.expanded && !isInPictureInPictureMode)window.insetsController?.hide(WindowInsets.Type.systemBars())
        else if(hasFocus)restoreBrowserFullscreenBars()
    }
    override fun onStop(){
        watchPoster.clear("stop");app.hdr.onPosterEvent=null;app.hdr.onPreparePoster=null
        levelGesture.reset()
        inlineNative.stopped(isChangingConfigurations,isInPictureInPictureMode)
        websiteBackJob?.cancel();websiteBackJob=null
        cancelDragHandoff()
        if(!isChangingConfigurations && (wasSystemPip || isInPictureInPictureMode) && !PipStopPolicy.preserve(this)){
            if(app.clonePip.active)app.clonePip.dismiss()
            notifyBrowserPip(false)
            app.browserPip?.let {pipTab(it)?.mediaSessionState?.controller?.pause()}
            wasSystemPip=false
        }
        if(!isChangingConfigurations && !isInPictureInPictureMode && app.browserPip!=null && !PipStopPolicy.preserve(this))restoreBrowserPip()
        app.hdr.onInlineGeometry=null;app.hdr.onInlineSeek=null;app.hdr.onInlineGone=null;app.hdr.onRequest=null;app.hdr.onNotice=null;app.hdr.onChannelNavigate=null;app.hdr.onWebsiteHome=null;app.hdr.onWebsiteSettings=null;app.legacyMini.onNavigate=null;app.hdr.onFeedVideo=null;app.hdr.settingsChanged();app.hdr.onPresentationState=null;app.hdr.onBrowserPlaying=null;mini.stop()
        if(!prefs.getBoolean("background_audio",true) && !isChangingConfigurations && !app.clonePip.active)app.store.state.tabs.forEach {it.mediaSessionState?.controller?.pause()}
        observation?.cancel();refresh.stop();orientation.stop();foldOrientation.stop();fullscreen.stop();session.stop();super.onStop()
    }
    override fun onDestroy(){if(::inlineNative.isInitialized)inlineNative.destroy(isChangingConfigurations);cloneDisplayWatch?.close();cloneDisplayWatch=null;app.clonePip.unbind(this);cloneView?.releaseSession();cloneView=null;if(!isChangingConfigurations && isFinishing && !app.clonePip.browsing)app.clonePip.close(true);ui.cancel();session.release();app.notifications.unBindActivity(this);super.onDestroy()}
    override fun dump(prefix:String,fd:FileDescriptor?,writer:PrintWriter,args:Array<out String>?){super.dump(prefix,fd,writer,args);if(BuildConfig.DEBUG){val tab=app.store.state.selectedTab;writer.println("HarmoGecko tabs=${app.store.state.tabs.size} fullscreen=${tab?.content?.fullScreen} playback=${tab?.mediaSessionState?.playbackState} pip=$isInPictureInPictureMode entering=$enteringPip pipSource=${app.browserPip?.let {if(it.mini)"mini" else "page"}} native=${app.hdr.active!=null}")}}
}
