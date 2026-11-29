package com.harmotube.android

import java.net.URI

/** One retained Home and one watch session occupy a single visible tab slot. */
class RetainedHomeTabs {
    var home:String?=null;private set
    var watch:String?=null;private set
    private var shown:String?=null
    fun remember(id:String){if(home==null){home=id;shown=id}}
    fun watch(id:String){check(home!=null);watch=id;shown=id}
    fun showing(id:String?){if(id==home || id==watch)shown=id}
    fun clear(){home=null;watch=null;shown=null}
    fun clearWatch(){watch=null;shown=home}
    fun reconcile(ids:Set<String>){if(home !in ids)clear() else if(watch !in ids)clearWatch()}
    fun visible(ids:List<String>,selected:String?):List<String> {
        showing(selected)
        return BrowserPlaybackPolicy.visibleIds(ids,watch,home,shown==home)
    }
    companion object {
        fun channelDestination(from:String,to:String)=runCatching {
            val source=URI(from);val target=URI(to)
            source.scheme=="https" && source.host=="m.youtube.com" && source.userInfo==null && (source.port==-1 || source.port==443) &&
                source.path=="/watch" && Regex("[A-Za-z0-9_-]{11}").matches(HdrBridge.videoId(from)) &&
                target.scheme==source.scheme && target.host==source.host && target.userInfo==null && (target.port==-1 || target.port==443) && target.rawFragment==null &&
                Regex("^/(?:@[^/]+|channel/[^/]+)(?:/(?:featured|videos|shorts|streams|playlists|community|about))?/?$").matches(target.path) &&
                target.rawQuery.orEmpty().split('&').none {it.substringBefore('=')=="v"}
        }.getOrDefault(false)
        fun browseBackHome(enabled:Boolean,url:String)=enabled && browsingFeed(url) && !homepage(url)
        fun homepage(url:String)=runCatching {val u=URI(url);u.scheme=="https" && u.host=="m.youtube.com" && u.userInfo==null && (u.port==-1 || u.port==443) && u.path in listOf("","/") && HdrBridge.videoId(url).isEmpty() && u.rawQuery.orEmpty().split('&').none {it.substringBefore('=')=="v"}}.getOrDefault(false)
        fun browsingFeed(url:String)=runCatching {
            val u=URI(url)
            u.host=="m.youtube.com" && BrowserPlaybackPolicy.browsingPage(url) && u.rawQuery.orEmpty().split('&').none {it.substringBefore('=')=="v"}
        }.getOrDefault(false)
        fun accepts(from:String,to:String)=browsingFeed(from) && BrowserPlaybackPolicy.retainFeed(true,from,to)
    }
}
