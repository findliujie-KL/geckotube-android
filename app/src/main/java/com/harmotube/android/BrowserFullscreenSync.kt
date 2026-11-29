package com.harmotube.android

/** Require a stable discrepancy, so normal engine fullscreen transitions win first. */
class BrowserFullscreenSync {
    private var owner:Any?=null
    private var value=false
    private var since=0L
    fun clear(){owner=null}
    fun reconcile(key:Any,actual:Boolean,cached:Boolean,eligible:Boolean,now:Long):Boolean? {
        if(!eligible || actual==cached){clear();return null}
        if(owner!=key || value!=actual){owner=key;value=actual;since=now;return null}
        if(now-since<750)return null
        clear();return actual
    }
}
