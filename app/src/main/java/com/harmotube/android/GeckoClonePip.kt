package com.harmotube.android

import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import org.mozilla.geckoview.*

/** Engine-owned video clone. Source playback, cookies and decoder stay in Gecko. */
@androidx.annotation.OptIn(ExperimentalGeckoViewApi::class)
class GeckoClonePip(private val app:HarmoApplication) {
    interface Host {
        fun showClone(session:GeckoSession)
        fun cloneReady()
        fun cloneClosed()
        fun cloneFailed()
        fun sourceVisible():Boolean
    }
    private val gate=ClonePipGate()
    private var trace:PipDiagnostics.Attempt?=null
    private fun note(stage:PipDiagnostics.Stage){trace?.let {app.pipDiagnostics.record(it,stage)}}
    private val handler=Handler(Looper.getMainLooper())
    private var mainHost:Host?=null
    private var windowHost:Host?=null
    var browsing=false;private set
    private val host get()=if(browsing)windowHost else mainHost
    private var drawCallback:Runnable?=null
    private var source:GeckoSession?=null
    private var requestId:Long?=null
    var player:GeckoSession?=null;private set
    var state:BrowserPipState?=null;private set
    val active get()=gate.pending
    val ready get()=gate.ready
    fun bind(value:Host,separate:Boolean=false){
        if(separate)windowHost=value else mainHost=value
        if((separate && browsing) || (!separate && !browsing))player?.let(value::showClone)
    }
    fun ownsWindow(value:Host)=windowHost===value
    fun unbind(value:Host){if(mainHost===value)mainHost=null;if(windowHost===value)windowHost=null}
    fun request(session:GeckoSession,info:BrowserPipState,separate:Boolean=false,trigger:PipDiagnostics.Trigger=PipDiagnostics.Trigger.AutoHome,attempt:PipDiagnostics.Attempt?=null):Boolean {
        val request=gate.begin() ?: return false
        trace=attempt ?: app.pipDiagnostics.begin(trigger);note(PipDiagnostics.Stage.RequestSent)
        requestId=request;source=session;state=info;browsing=separate
        app.hdr.settingsChanged()
        session.sessionPictureInPicture.setKeepActive(true)
        session.pictureInPictureDelegate=object:PictureInPictureController.SessionPictureInPicture.Delegate {
            override fun onEnterPictureInPicture(session:GeckoSession,placementToken:String){
                if(!gate.place(request,placementToken.isNotBlank())){if(gate.current(request))fail(PipDiagnostics.Stage.InvalidPlacement);return}
                note(PipDiagnostics.Stage.PlacementReceived)
                try {
                    val settings=GeckoSessionSettings.Builder(session.settings).pictureInPictureToken(placementToken).build()
                    // The token places this blank session in the video's existing content process.
                    // Initialize its one about:blank presentation document, as Gecko's example host does.
                    // Attach and size the Android display before opening the placed session.
                    // Opening first can initialize a clone document without a layout viewport.
                    player=GeckoSession(settings)
                    if(browsing && windowHost==null){
                        app.startActivity(android.content.Intent(app,BrowserPipActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }else host?.showClone(player!!)
                    note(PipDiagnostics.Stage.WindowLaunched)
                }catch(_:Exception){fail(PipDiagnostics.Stage.WindowFailed)}
            }
            override fun onExitPictureInPicture(session:GeckoSession){if(gate.current(request))close(false)}
        }
        try {
            session.sessionPictureInPicture.request().then<Void>({
                if(gate.current(request)){
                    if(gate.complete(request)){note(PipDiagnostics.Stage.EngineReady);if(browsing){app.retainedHome.pipReadyForHome();app.hdr.browsePipCommand(info.tabId,"enter")};host?.cloneReady();android.util.Log.i("HarmoGecko","Clone PiP ready")}
                    else fail(when { !gate.placed->PipDiagnostics.Stage.MissingPlacement;!gate.displayReady->PipDiagnostics.Stage.DisplayMissing;else->PipDiagnostics.Stage.DocumentMissing }) // No playing video: request can complete without opening a clone.
                }
                null
            },{
                if(gate.current(request))fail(PipDiagnostics.Stage.RequestRejected)
                null
            })
        }catch(_:Exception){fail(PipDiagnostics.Stage.RequestRejected)}
        handler.postDelayed({if(gate.current(request) && !gate.ready)fail(when{!gate.placed->PipDiagnostics.Stage.TimeoutPlacement;!gate.displayReady || !gate.documentRequested->PipDiagnostics.Stage.TimeoutDisplay;else->PipDiagnostics.Stage.TimeoutEngine})},6000)
        return true
    }
    fun watchDisplay(view:GeckoView,session:GeckoSession,ownsView:()->Boolean):CloneDisplayWatch {
        val request=requestId;val attempt=trace
        return CloneDisplayWatch(view,
            currentRequest={request!=null && gate.current(request) && player===session},
            currentView=ownsView,currentSession={view.session===session},
            initialize={w,h->displayAttached(session,w,h)},
            report={stage->attempt?.let {app.pipDiagnostics.record(it,stage)}})
    }
    fun displayAttached(session:GeckoSession,width:Int,height:Int):Boolean {
        val id=requestId ?: return false
        if(player!==session || !gate.attach(id,width,height))return false
        note(PipDiagnostics.Stage.DisplayAttached)
        try {
            if(!session.isOpen)session.open(GeckoRuntime.getDefault(app))
            session.setActive(true)
            if(!gate.compositorReady && drawCallback==null){
                val callback=object:Runnable {
                    private var posted=false
                    override fun run(){
                        if(posted)return
                        posted=true
                        // Gecko iterates its callback list: remove only after that iteration finishes.
                        handler.post {
                            session.compositorController.removeDrawCallback(this)
                            if(drawCallback===this)drawCallback=null
                            if(player===session && gate.compositorDrawn(id))deliverMode()
                        }
                    }
                }
                drawCallback=callback;session.compositorController.addDrawCallback(callback)
            }
            if(gate.initializeDocument(id)){session.loadUri("about:blank");note(PipDiagnostics.Stage.DocumentInitialized)}
            return true
        }catch(_:Exception){fail(PipDiagnostics.Stage.DisplayFailed);return false}
    }
    fun notifyMode(on:Boolean){note(if(on)PipDiagnostics.Stage.AndroidEntered else PipDiagnostics.Stage.AndroidExited);gate.modeChanged(on);deliverMode()}
    fun androidEntryRejected(){note(PipDiagnostics.Stage.AndroidRejected)}
    private fun deliverMode(){
        val session=player?.takeIf {it.isOpen} ?: return
        // This native entry point has no readiness guard; calling before a draw can SIGSEGV.
        gate.takeMode()?.let {session.compositorController.onPipModeChanged(it)}
    }
    fun reconcile(){
        val info=state ?: return
        if(app.hdr.active!=null || app.store.state.tabs.none {info.matches(it.id,HdrBridge.videoId(it.content.url))})close(false)
    }
    private fun fail(reason:PipDiagnostics.Stage){note(reason);val target=host;val pause=target?.sourceVisible()!=true && !app.getSharedPreferences("settings",0).getBoolean("background_audio",true);close(pause);target?.cloneFailed()}
    fun dismiss(){
        val id=state?.tabId ?: return
        close(true)
        app.retainedHome.terminatePlaybackTab(id)
    }
    fun close(pause:Boolean,restoringSource:Boolean=false){
        if(!active)return
        val info=state;val original=source;val target=host;val wasBrowsing=browsing
        // Tab selection is asynchronous during expansion; that caller explicitly restores access.
        val shouldPause=BrowserPipClosePolicy.pause(pause,app.visibleTabs().any {it.id==info?.tabId},restoringSource)
        note(if(shouldPause)PipDiagnostics.Stage.ClosedPaused else PipDiagnostics.Stage.Closed)
        drawCallback?.let {callback ->player?.compositorController?.removeDrawCallback(callback)};drawCallback=null
        gate.close();trace=null;requestId=null;state=null;source=null
        if(shouldPause && info!=null){
            app.hdr.cancelFeedStart(info.tabId)
            app.store.state.tabs.firstOrNull {it.id==info.tabId}?.mediaSessionState?.controller?.pause()
        }
        // Pause is media intent, not page visibility: a visible source must keep rendering.
        // Restore/exit the source before destroying the clone, matching Gecko's host lifecycle.
        original?.takeIf {it.isOpen}?.let {
            it.pictureInPictureDelegate=null
            it.setActive(mainHost?.sourceVisible()==true && (app.store.state.selectedTabId==info?.tabId || app.legacyMini.source==info?.tabId))
            it.sessionPictureInPicture.exit()
            it.sessionPictureInPicture.setKeepActive(false)
        }
        if(wasBrowsing && info!=null)app.hdr.browsePipCommand(info.tabId,"leave")
        if(wasBrowsing)windowHost=null
        target?.cloneClosed()
        player?.let {runCatching {if(it.isOpen)it.close()}};player=null
        browsing=false;app.retainedHome.pipClosed();app.hdr.settingsChanged()
    }
    companion object {
        fun session(view:View?):GeckoSession? {
            if(view is GeckoView)return view.session
            if(view is ViewGroup)for(i in 0 until view.childCount)session(view.getChildAt(i))?.let {return it}
            return null
        }
    }
}
