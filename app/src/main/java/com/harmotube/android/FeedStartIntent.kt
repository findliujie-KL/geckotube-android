package com.harmotube.android

/** A feed tap authorizes initial playback only for its new watch tab, briefly and in foreground. */
data class FeedStartIntent(val tabId:String,val url:String,val token:String,val createdAt:Long) {
    fun allows(tab:String,currentUrl:String,selected:Boolean,enabled:Boolean,nativeActive:Boolean,now:Long):Boolean =
        tab==tabId && selected && enabled && !nativeActive && now-createdAt in 0..30000 &&
        HdrBridge.trusted(currentUrl) && HdrBridge.videoId(currentUrl)==HdrBridge.videoId(url) &&
        runCatching {val current=java.net.URI(currentUrl);current.path=="/watch" && current.host==java.net.URI(url).host}.getOrDefault(false)
    companion object {
        fun autoplayOnly(permissions:List<mozilla.components.concept.engine.permission.Permission>)=permissions.isNotEmpty() &&
            permissions.all {it is mozilla.components.concept.engine.permission.Permission.ContentAutoPlayAudible || it is mozilla.components.concept.engine.permission.Permission.ContentAutoPlayInaudible}
    }
}
