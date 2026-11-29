package com.harmotube.android

import java.net.URI

/** Keep actual browser sessions; never resolve or transfer media into another player. */
object BrowserPlaybackPolicy {
    fun retainFeed(enabled:Boolean,feedUrl:String,watchUrl:String):Boolean = enabled && browsingPage(feedUrl) &&
        HdrBridge.trusted(watchUrl) && Regex("[A-Za-z0-9_-]{11}").matches(HdrBridge.videoId(watchUrl)) &&
        runCatching {val feed=URI(feedUrl);val watch=URI(watchUrl);feed.host==watch.host && watch.path=="/watch" && watch.rawFragment==null}.getOrDefault(false)
    fun canSystemPip(source:Boolean,playing:Boolean,enabled:Boolean,nativeActive:Boolean,settingsOpen:Boolean)=
        source && playing && enabled && !nativeActive && !settingsOpen
    fun eligible(url:String,madeForKids:Boolean?,nativeActive:Boolean):Boolean =
        !nativeActive && madeForKids==false && HdrBridge.trusted(url) &&
        Regex("[A-Za-z0-9_-]{11}").matches(HdrBridge.videoId(url)) &&
        runCatching {URI(url).path=="/watch" || URI(url).path.startsWith("/live/")}.getOrDefault(false)
    /** A watch session and its retained browsing session occupy one user-visible slot. */
    fun visibleIds(ids:List<String>,watch:String?,browse:String?,mini:Boolean):List<String> {
        if(watch !in ids || browse !in ids)return ids
        var paired=false
        return ids.mapNotNull {id ->
            if(id!=watch && id!=browse)id
            else if(paired)null else {paired=true;if(mini)browse!! else watch!!}
        }
    }
    fun browsingPage(url:String):Boolean = HdrBridge.trusted(url) && HdrBridge.videoId(url).isEmpty() && runCatching {
        val path=URI(url).path
        path=="/" || path=="/results" || path=="/playlist" || path.startsWith("/feed/") || path.startsWith("/@") || path.startsWith("/channel/")
    }.getOrDefault(false)
}

/** Retain the source/presentation across PiP configuration recreation, without moving sessions. */
data class BrowserPipState(val tabId:String,val videoId:String,val mini:Boolean,var aspect:Double=16.0/9){
    fun matches(tab:String,id:String)=tabId==tab && videoId==id
}

/** Closing a presentation must not strand media in an inaccessible internal tab. */
object BrowserPipClosePolicy {
    fun keepSelectedPage(returnToFeed:Boolean,sourceSelected:Boolean)=!returnToFeed && sourceSelected
    fun pause(requested:Boolean,sourceHasVisibleTab:Boolean,restoringSource:Boolean)=
        requested || (!sourceHasVisibleTab && !restoringSource)
}
