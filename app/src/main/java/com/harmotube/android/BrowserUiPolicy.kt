package com.harmotube.android

/** Small UI policy shared with tests; physical thresholds are supplied by the view. */
class BrowserUiPolicy(private val threshold:Float) {
    private var accumulated=0f
    fun reset(){accumulated=0f}
    fun scroll(delta:Float,atTop:Boolean):Boolean? {
        if(atTop){reset();return true}
        if(delta==0f || !delta.isFinite())return null
        // Reversing toward the top never reveals browser chrome mid-page.
        if(delta<0){reset();return null}
        accumulated+=delta
        if(kotlin.math.abs(accumulated)<threshold)return null
        reset();return false
    }
    enum class BackAction {WAIT,ENTER_PIP,SCROLL_TOP,HOME}
    companion object {
        /** Browser immersive recovery must never take control of PiP or native presentation. */
        fun browserImmersive(fullscreen:Boolean,focused:Boolean,settings:Boolean,pip:Boolean,native:Boolean)=
            fullscreen && focused && !settings && !pip && !native
        const val MAX_TABS=3
        fun canAdd(count:Int,pending:Boolean)=count<MAX_TABS && !pending
        fun videoPage(url:String):Boolean=runCatching {
            val path=java.net.URI(url).path.orEmpty()
            HdrBridge.videoId(url).isNotEmpty() || Regex("^/(watch|shorts|live|embed)(/|$)").containsMatchIn(path)
        }.getOrDefault(false)
        fun signInRecovery(url:String,blocked:Boolean):Boolean= !blocked && runCatching {
            val uri=java.net.URI(url)
            uri.scheme=="https" && uri.host.equals("accounts.google.com",ignoreCase=true) && uri.rawUserInfo==null && uri.port in listOf(-1,443)
        }.getOrDefault(false)
        /** Auxiliary pages and You-origin browsing use history; primary browsing/media stays app-owned. */
        fun websiteHistory(url:String,appBackContext:Boolean=false,fromYou:Boolean=false):Boolean= !appBackContext && runCatching {
            val uri=java.net.URI(url)
            val secure=uri.scheme=="https" && !uri.host.isNullOrEmpty() && uri.rawUserInfo==null && uri.port in listOf(-1,443)
            val youtube=uri.host in listOf("m.youtube.com","www.youtube.com")
            val path=uri.path.orEmpty()
            val videoAlias=Regex("^/(clip|v|videoseries)(/|$)").containsMatchIn(path)
            val primaryAlias=Regex("^/(c|user|feed|results|playlist|channel)(/|$)").containsMatchIn(path)
            val youRoot=path.trimEnd('/') in listOf("/feed/you","/feed/library")
            secure && !videoPage(url) && !videoAlias &&
                if(!youtube)fromYou else path.isNotEmpty() && path!="/" && !youRoot &&
                    (fromYou || (!BrowserPlaybackPolicy.browsingPage(url) && !primaryAlias))
        }.getOrDefault(false)
        fun toolbar(url:String,requested:Boolean,atTop:Boolean,collapse:Boolean,blocked:Boolean)=
            requested && videoPage(url) && (!collapse || atTop) && !blocked
        fun pullRefresh(url:String,fullscreen:Boolean,settings:Boolean,gesture:Boolean,pip:Boolean)=
            !videoPage(url) && !fullscreen && !settings && !gesture && !pip
        /** Only an already-presented PiP over a normal watch feed skips scrolling. */
        fun pipWatchHome(url:String,pipShown:Boolean):Boolean=pipShown && runCatching {
            java.net.URI(url).path=="/watch" && Regex("[A-Za-z0-9_-]{11}").matches(HdrBridge.videoId(url))
        }.getOrDefault(false)
        fun backAction(pipPending:Boolean,pipActive:Boolean,canEnterPip:Boolean,atTop:Boolean):BackAction=when {
            pipPending -> BackAction.WAIT
            !pipActive && canEnterPip -> BackAction.ENTER_PIP
            !atTop -> BackAction.SCROLL_TOP
            else -> BackAction.HOME
        }
    }
}
