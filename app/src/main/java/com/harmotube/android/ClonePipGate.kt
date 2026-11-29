package com.harmotube.android

/** Reject duplicate/late engine callbacks and consume placement once per request. */
class ClonePipGate {
    private var serial=0L
    var compositorReady=false;private set
    private var mode:Boolean?=null
    private var deliveredMode:Boolean?=null
    var pending=false;private set
    var placed=false;private set
    var ready=false;private set
    var displayReady=false;private set
    var documentRequested=false;private set
    fun begin():Long? {if(pending)return null;serial++;compositorReady=false;mode=null;deliveredMode=null;pending=true;placed=false;ready=false;displayReady=false;documentRequested=false;return serial}
    fun current(token:Long)=pending && token==serial
    fun place(token:Long,validToken:Boolean):Boolean {if(!current(token) || placed || !validToken)return false;placed=true;return true}
    fun attach(token:Long,width:Int,height:Int):Boolean {if(!current(token) || !placed || width<=0 || height<=0)return false;displayReady=true;return true}
    fun initializeDocument(token:Long):Boolean {if(!current(token) || !displayReady || documentRequested)return false;documentRequested=true;return true}
    fun complete(token:Long):Boolean {if(!current(token) || !placed || !displayReady || !documentRequested)return false;ready=true;return true}
    fun modeChanged(on:Boolean){if(pending)mode=on}
    fun compositorDrawn(token:Long):Boolean {if(!current(token) || !documentRequested)return false;compositorReady=true;return true}
    fun takeMode():Boolean? {if(!pending || !compositorReady || mode==deliveredMode)return null;return mode.also {deliveredMode=it}}
    fun close(){serial++;compositorReady=false;mode=null;deliveredMode=null;pending=false;placed=false;ready=false;displayReady=false;documentRequested=false}
}
