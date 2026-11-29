package com.harmotube.android

import java.net.URI

/** Ephemeral per-session context: no page URLs or account details are persisted. */
class YouNavigation {
    private enum class Page { YOU, SUBSCRIPTIONS, MAIN, VIDEO, OTHER, OUTSIDE }
    private data class State(val page:Page,val fromYou:Boolean,val fromSubscriptions:Boolean,val origin:String?)
    private val sessions=mutableMapOf<String,State>()
    private val pendingOrigins=mutableMapOf<String,String>()
    private var selected:String?=null

    private fun page(url:String):Page=runCatching {
        val uri=URI(url)
        if(uri.scheme!="https" || uri.host.isNullOrEmpty() || uri.rawUserInfo!=null || uri.port !in listOf(-1,443))return@runCatching Page.OUTSIDE
        val path=uri.path.orEmpty().trimEnd('/').ifEmpty {"/"}
        when {
            BrowserUiPolicy.videoPage(url) || Regex("^/(clip|v|videoseries)(/|$)").containsMatchIn(path) -> Page.VIDEO
            uri.host !in listOf("m.youtube.com","www.youtube.com") -> Page.OTHER
            path in listOf("/feed/you","/feed/library") -> Page.YOU
            path == "/feed/subscriptions" -> Page.SUBSCRIPTIONS
            path in listOf("/","/feed/trending","/feed/explore") -> Page.MAIN
            else -> Page.OTHER
        }
    }.getOrDefault(Page.OUTSIDE)

    fun observe(id:String,url:String) {
        val next=page(url);val old=sessions[id];val pending=pendingOrigins[id]
        val fromYou=when(next) {
            Page.YOU,Page.SUBSCRIPTIONS,Page.MAIN,Page.OUTSIDE -> false
            Page.VIDEO,Page.OTHER -> old?.fromYou==true || old?.page==Page.YOU || (pending!=null && sessions[pending]?.let {it.page==Page.YOU || it.fromYou}==true)
        }
        val fromSubscriptions=when(next) {
            Page.YOU,Page.SUBSCRIPTIONS,Page.MAIN,Page.OUTSIDE -> false
            Page.VIDEO,Page.OTHER -> old?.fromSubscriptions==true || old?.page==Page.SUBSCRIPTIONS || (pending!=null && sessions[pending]?.let {it.page==Page.SUBSCRIPTIONS || it.fromSubscriptions}==true)
        }
        val origin=if(fromYou || fromSubscriptions)old?.origin ?: pending else null
        if(next!=Page.OUTSIDE || (url.isNotEmpty() && url!="about:blank"))pendingOrigins.remove(id)
        sessions[id]=State(next,fromYou,fromSubscriptions,origin)
    }
    fun reconcile(pages:List<Pair<String,String>>,selectedId:String?) {
        val ids=pages.map {it.first}.toSet();val previous=selected?.let {sessions[it]}
        if(previous?.page==Page.YOU || previous?.fromYou==true || previous?.page==Page.SUBSCRIPTIONS || previous?.fromSubscriptions==true){
            val origin=selected
            if(origin!=null)ids.filter {it !in sessions}.forEach {pendingOrigins[it]=origin}
        }
        sessions.keys.retainAll(ids);pendingOrigins.keys.retainAll(ids)
        pages.forEach {(id,url)->observe(id,url)}
        selected=selectedId
    }
    fun fromYou(id:String):Boolean=sessions[id]?.let {it.fromYou && it.page==Page.OTHER}==true
    fun fromSubscriptionsChannel(id:String,url:String):Boolean {
        val state=sessions[id] ?: return false
        if(!state.fromSubscriptions || state.page!=Page.OTHER)return false
        return runCatching {
            val uri=URI(url)
            uri.scheme=="https" && uri.host in listOf("m.youtube.com","www.youtube.com") && uri.rawUserInfo==null && uri.port in listOf(-1,443) &&
                Regex("^/(channel|c|user)/[^/]+(/|$)|^/@[^/]+(/|$)").containsMatchIn(uri.path.orEmpty())
        }.getOrDefault(false)
    }
    fun origin(id:String):String?=sessions[id]?.takeIf {it.fromYou || it.fromSubscriptions}?.origin
}
