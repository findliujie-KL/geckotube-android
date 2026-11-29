package com.harmotube.android

import android.app.Application
import androidx.core.app.NotificationManagerCompat
import mozilla.components.browser.engine.gecko.GeckoEngine
import mozilla.components.browser.state.engine.EngineMiddleware
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.DefaultSettings
import mozilla.components.feature.media.MediaSessionFeature
import mozilla.components.feature.session.SessionUseCases
import mozilla.components.support.base.android.NotificationsDelegate

/** Application-owned sessions survive Activity visibility changes; Gecko owns browser media; the native service owns HDR media. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class HarmoApplication : Application() {
    val engine by lazy { GeckoEngine(this, DefaultSettings(
        remoteDebuggingEnabled = BuildConfig.DEBUG,
        suspendMediaWhenInactive = false,
        mediaPlaybackRequiresUserGesture = true,
    )) }
    val store by lazy { BrowserStore(middleware = EngineMiddleware.create(engine)) }
    val youNavigation by lazy { YouNavigation() }
    // Browser companion is internal to one visible tab; never account/profile migration.
    val legacyMini by lazy { LegacyMiniIntegration(this) }
    var browserPip:BrowserPipState?=null
    var browserWindowWidthPx=0
    var browserWindowHeightPx=0
    private val discardingBrowserTabs=mutableSetOf<String>()
    fun discardBrowserTab(id:String){discardingBrowserTabs+=id;store.dispatch(mozilla.components.browser.state.action.TabListAction.RemoveTabAction(id))}
    fun visibleTabs():List<mozilla.components.browser.state.state.TabSessionState> {
        discardingBrowserTabs.retainAll(store.state.tabs.map {it.id}.toSet())
        val tabs=store.state.tabs.filter {it.id !in discardingBrowserTabs}.associateBy {it.id}
        val legacy=legacyMini.visible(tabs.keys.toList())
        return retainedHome.visible(legacy,store.state.selectedTabId).mapNotNull {tabs[it]}
    }
    // One short-lived, memory-only stream response for same-video resume; never persisted.
    var nativePlaybackService:NativePlaybackService?=null
    var nativeInlineToken:String?=null
    var nativePipHost:NativeInlineHost?=null
    var nativePipActivity:NativeBrowsePipActivity?=null
    var nativeCache:NativeStreamCache?=null
    data class NativeStreamCache(val id:String,val audioId:String,val hdrOnly:Boolean,val at:Long,val streams:List<StreamResolver.Stream>)
    val pipDiagnostics by lazy { PipDiagnostics({android.os.SystemClock.elapsedRealtime()}) {if(BuildConfig.DEBUG)android.util.Log.i("HarmoPip",it)} }
    val retainedHome by lazy { RetainedHome(this) }
    val clonePip by lazy { GeckoClonePip(this) }
    val hdr by lazy { HdrBridge(this) }
    val sessions by lazy { SessionUseCases(store) }
    val notifications by lazy { NotificationsDelegate(NotificationManagerCompat.from(this)) }
    private val media by lazy { MediaSessionFeature(this, GeckoMediaService::class.java, store) }
    val firstDocumentReady = kotlinx.coroutines.CompletableDeferred<Unit>()
    override fun onCreate() {
        super.onCreate()
        // Gecko starts child processes with the same Application class.
        if (getProcessName() != packageName) return
        PlaybackSettings(getSharedPreferences("settings",0)).initialize()
        media.start()
        registerActivityLifecycleCallbacks(PausedExitCleanup(this))
        // On APK replacement Gecko disables the previous extension. Open the first feed only
        // after its replacement is registered, so the initial page gets document_start listeners.
        val prefs=getSharedPreferences("settings",MODE_PRIVATE)
        val update=packageManager.getPackageInfo(packageName,0).lastUpdateTime
        if(prefs.getLong("registered_youtube_ui_update",0)==update)firstDocumentReady.complete(Unit)
        engine.installBuiltInWebExtension("youtube-ui@harmotube.local", "resource://android/assets/extensions/youtube/",
            onSuccess={hdr.install(it);prefs.edit().putLong("registered_youtube_ui_update",update).apply();firstDocumentReady.complete(Unit);android.util.Log.i("HarmoGecko", "YouTube UI extension ready")},
            onError={firstDocumentReady.complete(Unit);android.util.Log.w("HarmoGecko", "YouTube UI extension unavailable")})
    }
}
