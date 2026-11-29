package com.harmotube.android

import android.graphics.Rect
import org.json.JSONObject
import org.mozilla.geckoview.GeckoSession

/** Optional legacy feature only. Current Gecko and native PiP do not implement this contract. */
interface LegacyMiniPlayer {
    val source:String? get()=null
    val playing:Boolean get()=false
    val pipAspect:Double get()=16.0/9
    fun canEnter():Boolean=false
    fun settingsChanged() {}
    fun openFromFeed(feedId:String,url:String):Boolean=false
    fun geckoSession():GeckoSession?=null
    fun systemPip(on:Boolean) {}
    fun notifySystemPip(on:Boolean) {}
    fun pipRect():Rect=Rect()
    fun enter(destination:String?=null):Boolean=false
    fun returnToFeed():Boolean=false
    fun status(tab:String,s:JSONObject) {}
    fun playing(tab:String) {}
    fun reconcile() {}
    fun expand() {}
    fun close() {}
    fun closeLinkedTab(id:String) {}
    fun start() {}
    fun stop() {}
    fun hide(hide:Boolean) {}
    object Disabled:LegacyMiniPlayer
}
